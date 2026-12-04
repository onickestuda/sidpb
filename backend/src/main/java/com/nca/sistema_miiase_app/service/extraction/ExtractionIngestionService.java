package com.nca.sistema_miiase_app.service.extraction;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nca.sistema_miiase_app.dto.submission.ArticleDataDto;
import com.nca.sistema_miiase_app.service.extraction.LocationResolver.Precision;

/**
 * Entry point of the extraction pipeline: every payload is inserted right away as a pending
 * submission whose occurrences appear on the map as NAO_CURADA until a human curator decides.
 */
@Service
public class ExtractionIngestionService {

    /**
     * Same shape as a JSONL line. "sumarization" may be the JSON text (as the pipeline writes it) or an
     * already-parsed object; it is typed as Object because Spring MVC binds request bodies with Jackson 3.
     */
    public record Payload(String id, String model, Object sumarization) { }

    public record Outcome(String externalId, Integer submissionId, boolean created, String quality,
                          int occurrences, Map<Precision, Integer> byPrecision, String note) { }

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Pattern DOI = Pattern.compile("10\\.\\d{4,9}/\\S+");
    private static final Pattern YEAR =Pattern.compile("(1[5-9]\\d{2}|20\\d{2}|2100)");
    // Fields the map/curation already show; everything else in an occurrence goes to "outros".
    private static final Set<String> MAPPED = Set.of("host", "disease", "parasite", "vector", "location", "event_year");

    private final JdbcTemplate jdbc;
    private final LocationIndex locations;

    public ExtractionIngestionService(JdbcTemplate jdbc, LocationIndex locations) {
        this.jdbc = jdbc;
        this.locations = locations;
    }

    @Transactional
    public Outcome ingest(Payload payload) {
        String externalId = ExtractionText.clean(payload.id());
        if (externalId == null || externalId.length() > 500) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe um id de extração com até 500 caracteres.");
        }
        List<Map<String, Object>> existing = jdbc.queryForList("""
                SELECT e.id_submissao, e.qualidade, e.ocorrencias_lidas FROM extracao e WHERE e.id_externo = ?""", externalId);
        if (!existing.isEmpty()) {
            Map<String, Object> row = existing.get(0);
            return new Outcome(externalId, (Integer) row.get("id_submissao"), false, (String) row.get("qualidade"),
                    ((Number) row.get("ocorrencias_lidas")).intValue(), Map.of(), "Extração já recebida antes; nada foi duplicado.");
        }

        String raw = rawText(payload.sumarization());
        ExtractionReader.Result read = ExtractionReader.read(raw);
        JsonNode source = read.source();
        String title = firstText(source, "title", "title_raw", "file");
        if (title == null) title = externalId.replaceFirst(":fulltext:\\d+$", "");
        List<String> authors = new ArrayList<>();
        if (source != null) source.path("authors").forEach(author -> {
            String name = ExtractionText.clean(author.asText(null));
            if (name != null && authors.size() < 50) authors.add(truncate(name, 200));
        });
        Integer year = year(firstText(source, "publication_date", "year"));
        String sourceType = firstText(source, "source_type");
        String firstDisease = read.occurrences().stream()
                .map(occurrence -> ExtractionText.normalizeDisease(diseaseText(occurrence)))
                .filter(java.util.Objects::nonNull).findFirst().orElse(null);

        ArticleDataDto article = new ArticleDataDto(truncate(title, 500), authors, year, truncate(doi(firstText(source, "doi")), 200), truncate(firstDisease, 200),
                null, null, null, null, null, null, null, truncate(sourceType, 200),
                "Recebido automaticamente do pipeline de extração (" + (payload.model() == null ? "modelo não informado" : payload.model()) + ").");
        Integer submissionId = insertSubmission(article, title, year, firstDisease,
                read.quality() == ExtractionReader.Quality.ILEGIVEL ? "FAILED" : "COMPLETED", payload.model());
        return store(submissionId, externalId, payload.model(), raw, read);
    }

    /**
     * One line of the normalized delivery (pipeline v2: "id_artigo", "fonte", "ocorrencias"). Like
     * {@link #ingest}, it becomes a pending submission whose occurrences show on the map as NAO_CURADA:
     * one row per parasite of each occurrence with status OK or REVISAR. The line is kept whole as the
     * raw content, so occurrences not loaded (COBERTO, NAO_E_OCORRENCIA...) are only counted, never lost.
     */
    @Transactional
    public Outcome ingestNormalized(String line) {
        JsonNode root;
        try { root = JSON.readTree(line); }
        catch (Exception invalid) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Linha não é um JSON válido."); }
        if (!NormalizedExtractionReader.isNormalized(root)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Linha sem \"id_artigo\" e \"ocorrencias\".");
        }
        NormalizedExtractionReader.Result read = NormalizedExtractionReader.read(root);
        var source = read.article();
        String externalId = source.externalId();
        if (externalId == null || externalId.length() > 500) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe um id_artigo com até 500 caracteres.");
        }
        List<Map<String, Object>> existing = jdbc.queryForList(
                "SELECT id_submissao, qualidade, ocorrencias_lidas FROM extracao WHERE id_externo = ?", externalId);
        if (!existing.isEmpty()) {
            Map<String, Object> row = existing.get(0);
            return new Outcome(externalId, (Integer) row.get("id_submissao"), false, (String) row.get("qualidade"),
                    ((Number) row.get("ocorrencias_lidas")).intValue(), Map.of(), "Extração já recebida antes; nada foi duplicado.");
        }
        if (read.rows().isEmpty()) {
            // An article without any occurrence to load does not become a submission (nor a source).
            return new Outcome(externalId, null, false, "SEM_OCORRENCIAS", 0, Map.of(),
                    "Nenhuma ocorrência carregável (" + read.occurrences() + " na entrega"
                            + (read.skippedByStatus().isEmpty() ? "" : ", por status: " + read.skippedByStatus()) + "); artigo não gravado.");
        }

        String title = source.title() == null ? externalId : source.title();
        List<String> authors = source.authors().stream().map(author -> truncate(author, 200)).toList();
        Integer year = source.year() != null && source.year() >= 1500 && source.year() <= 2100 ? source.year() : null;
        String firstDisease = read.rows().stream().map(NormalizedExtractionReader.Row::disease)
                .filter(java.util.Objects::nonNull).findFirst().orElse(null);
        ArticleDataDto article = new ArticleDataDto(truncate(title, 500), authors, year, truncate(doi(source.doi()), 200),
                truncate(firstDisease, 200), null, null, null, null, null, null, null, null,
                "Recebido automaticamente do pipeline de extração (" + (source.model() == null ? "modelo não informado" : source.model()) + ").");
        Integer submissionId = insertSubmission(article, title, year, firstDisease, "COMPLETED", source.model());

        String note = read.rows().size() + " linha(s) de " + (read.occurrences() - read.skippedByStatus().values().stream()
                .mapToInt(Integer::intValue).sum()) + " ocorrência(s) carregada(s), uma por parasito"
                + (read.skippedByStatus().isEmpty() ? "." : "; não carregadas por status: " + read.skippedByStatus() + ".");
        Integer extractionId = jdbc.queryForObject("""
                INSERT INTO extracao (id_submissao, id_externo, modelo, qualidade, ocorrencias_lidas, observacao_leitura, conteudo_bruto)
                VALUES (?, ?, ?, 'VALIDA', ?, ?, ?) RETURNING id_extracao""", Integer.class,
                submissionId, externalId, truncate(source.model(), 200), read.rows().size(), truncate(note, 1000), line);

        Map<Precision, Integer> byPrecision = new EnumMap<>(Precision.class);
        int order = 0;
        for (NormalizedExtractionReader.Row row : read.rows()) {
            var where = row.place();
            LocationResolver.Resolution place = locations.resolver().resolve(where.municipality(), where.state(),
                    where.latitude(), where.longitude());
            if (place.precision() == Precision.SEM_LOCAL && "BR".equals(where.country())) {
                place = locations.resolver().country(place.note()); // only "Brazil": point at Brasília, seal PAIS
            }
            Map<String, Object> others = new LinkedHashMap<>(row.others());
            if (place.note() != null) {
                Object previous = others.get("location_note");
                others.put("location_note", previous == null ? place.note() : previous + " " + place.note());
            }
            jdbc.update("""
                    INSERT INTO ocorrencia_extraida (id_extracao, ordem, doenca, doenca_original, parasito, vetor, hospedeiro,
                        categoria_hospedeiro, local_texto, municipio_texto, uf_texto, id_municipio, id_estado, latitude, longitude,
                        precisao_local, ano, data_inicio, data_fim, origem_data, sexo_hospedeiro, idade_valor, idade_unidade,
                        faixa_etaria, tratamento, desfecho, chave_ocorrencia, tipo_registro, quantidade_total, quantidade_afetada,
                        unidade_contagem, percentual_texto, contagem_principal, outros)
                    VALUES (?, ?, ?, ?, ?, NULL, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,
                        ?, ?, ?, ?, ?, ?, ?, ?::jsonb)""",
                    extractionId, ++order, truncate(row.disease(), 300), truncate(row.disease(), 300), truncate(row.parasite(), 300),
                    truncate(row.host(), 300), truncate(row.hostCategory(), 100), truncate(where.text(), 1000),
                    truncate(where.municipality(), 300), truncate(where.state(), 100), place.municipalityId(), place.stateId(),
                    place.latitude(), place.longitude(), place.precision().name(), row.year(),
                    row.dateStart(), row.dateEnd(), row.dateOrigin(), row.sex(), row.ageValue(), row.ageUnit(), row.ageBand(),
                    row.treatment(), row.outcome(), truncate(row.key(), 20), row.count().recordType(), row.count().total(),
                    row.count().affected(), row.count().unit(), truncate(row.count().percentText(), 300), row.count().main(),
                    write(others));
            byPrecision.merge(place.precision(), 1, Integer::sum);
        }
        return new Outcome(externalId, submissionId, true, "VALIDA", read.rows().size(), byPrecision, note);
    }

    private Integer insertSubmission(ArticleDataDto article, String title, Integer year, String disease,
                                     String extractionStatus, String model) {
        String articleJson = write(article);
        Integer pipelineUser = jdbc.queryForObject(
                "SELECT id_usuario FROM usuario WHERE email = 'pipeline@sidpb.invalid'", Integer.class);
        Integer submissionId = jdbc.queryForObject("""
                INSERT INTO submissao_artigo (id_usuario, titulo, status, ano, doenca, dados_usuario, dados_llm,
                    extraction_status, extracted_at, extraction_model, extraction_mock, origem)
                VALUES (?, ?, 'PENDING', ?, ?, ?::jsonb, ?::jsonb, ?, CURRENT_TIMESTAMP, ?, FALSE, 'EXTRACAO')
                RETURNING id_submissao""", Integer.class,
                pipelineUser, truncate(title, 500), year, truncate(disease, 200), articleJson, articleJson,
                extractionStatus, truncate(model, 100));
        // The article is the source of its occurrences: same DOI (or, without one, same title) reuses it (V018).
        jdbc.update("UPDATE submissao_artigo SET id_fonte = fonte_do_artigo(?, ?::jsonb, ?) WHERE id_submissao = ?",
                article.title() == null ? title : article.title(), write(article.authors() == null ? List.of() : article.authors()),
                article.doi(), submissionId);
        return submissionId;
    }

    /**
     * The curator's article data (title, authors, DOI) also corrects the source of an extracted article.
     * Submissions sent by people have no source: nothing happens to them.
     */
    public void updateSource(Integer submissionId, ArticleDataDto curated) {
        if (curated == null) return;
        jdbc.update("""
                UPDATE fonte f SET titulo = COALESCE(left(NULLIF(btrim(?), ''), 500), f.titulo), autores = ?::jsonb,
                       url = CASE WHEN NULLIF(btrim(?), '') IS NULL THEN NULL ELSE 'https://doi.org/' || btrim(?) END
                  FROM submissao_artigo s
                 WHERE s.id_submissao = ? AND s.origem = 'EXTRACAO' AND f.id_fonte = s.id_fonte""",
                curated.title(), write(curated.authors() == null ? List.of() : curated.authors()),
                curated.doi(), curated.doi(), submissionId);
    }

    /**
     * Result of the pipeline for a PDF a person submitted: attached to THAT submission (the id travels
     * with the job), never matched by content. A second result for the same submission is ignored.
     */
    @Transactional
    public Outcome attach(Integer submissionId, Payload payload) {
        List<Map<String, Object>> submission = jdbc.queryForList(
                "SELECT origem FROM submissao_artigo WHERE id_submissao = ? FOR UPDATE", submissionId);
        if (submission.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Submissão não encontrada.");
        if (!"USUARIO".equals(submission.get(0).get("origem"))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Só submissões enviadas por pessoas aguardam extração.");
        }
        List<Map<String, Object>> existing = jdbc.queryForList(
                "SELECT qualidade, ocorrencias_lidas, id_externo FROM extracao WHERE id_submissao = ?", submissionId);
        if (!existing.isEmpty()) {
            Map<String, Object> row = existing.get(0);
            return new Outcome((String) row.get("id_externo"), submissionId, false, (String) row.get("qualidade"),
                    ((Number) row.get("ocorrencias_lidas")).intValue(), Map.of(), "Esta submissão já tinha uma extração; nada foi alterado.");
        }
        String raw = rawText(payload.sumarization());
        ExtractionReader.Result read = ExtractionReader.read(raw);
        String externalId = ExtractionText.clean(payload.id()) == null ? "submissao:" + submissionId : truncate(payload.id().strip(), 500);
        String firstDisease = read.occurrences().stream()
                .map(occurrence -> ExtractionText.normalizeDisease(diseaseText(occurrence)))
                .filter(java.util.Objects::nonNull).findFirst().orElse(null);
        jdbc.update("""
                UPDATE submissao_artigo SET extraction_status = ?, extracted_at = CURRENT_TIMESTAMP, extraction_model = ?,
                    extraction_mock = FALSE, extraction_lease_until = NULL, updated_at = CURRENT_TIMESTAMP,
                    dados_llm = jsonb_set(dados_usuario, '{disease}', to_jsonb(COALESCE(?, dados_usuario->>'disease')))
                WHERE id_submissao = ?""",
                read.quality() == ExtractionReader.Quality.ILEGIVEL ? "FAILED" : "COMPLETED",
                truncate(payload.model(), 100), truncate(firstDisease, 200), submissionId);
        return store(submissionId, externalId, payload.model(), raw, read);
    }

    /**
     * On approval, the curator's forms become the only occurrences of this source: the extracted ones
     * are removed and the confirmed ones are stored as CURADA (keeping the evidence of the extracted
     * occurrence each form came from). Works for extraction submissions and plain user submissions.
     */
    @Transactional
    public int replaceWithCurated(Integer submissionId, List<com.nca.sistema_miiase_app.dto.curation.CuratedOccurrenceDto> curated) {
        List<Integer> found = jdbc.queryForList("SELECT id_extracao FROM extracao WHERE id_submissao = ?", Integer.class, submissionId);
        Integer extractionId = !found.isEmpty() ? found.get(0) : jdbc.queryForObject("""
                INSERT INTO extracao (id_submissao, id_externo, qualidade, ocorrencias_lidas, observacao_leitura, conteudo_bruto)
                VALUES (?, ?, 'VALIDA', 0, 'Sem extração automática: ocorrências registradas pelo curador.', '')
                RETURNING id_extracao""", Integer.class, submissionId, "curadoria:" + submissionId);

        Map<Integer, Map<String, Object>> sources = new java.util.HashMap<>();
        jdbc.query("""
                SELECT id_ocorrencia_extraida, doenca_original, outros::text AS outros, data_inicio, data_fim, origem_data,
                       sexo_hospedeiro, idade_valor, idade_unidade, tratamento, desfecho, chave_ocorrencia, tipo_registro,
                       quantidade_total, quantidade_afetada, unidade_contagem, percentual_texto, contagem_principal, faixa_etaria
                FROM ocorrencia_extraida WHERE id_extracao = ?""",
                (org.springframework.jdbc.core.RowCallbackHandler) rs -> {
                    Map<String, Object> source = new java.util.HashMap<>();
                    source.put("original", rs.getString(2) == null ? "" : rs.getString(2));
                    source.put("outros", rs.getString(3));
                    // Partial dates of the extracted occurrence survive the curator's confirmation.
                    source.put("data_inicio", rs.getString(4));
                    source.put("data_fim", rs.getString(5));
                    source.put("origem_data", rs.getString(6));
                    // Host sex/age, treatment and outcome are not on the curator's form: kept from the source.
                    source.put("sexo_hospedeiro", rs.getString(7));
                    source.put("idade_valor", rs.getBigDecimal(8));
                    source.put("idade_unidade", rs.getString(9));
                    source.put("tratamento", rs.getString(10));
                    source.put("desfecho", rs.getString(11));
                    // Counts of the occurrence (and which row carries them) stay with the confirmed form.
                    source.put("chave_ocorrencia", rs.getString(12));
                    source.put("tipo_registro", rs.getString(13));
                    source.put("quantidade_total", rs.getObject(14));
                    source.put("quantidade_afetada", rs.getObject(15));
                    source.put("unidade_contagem", rs.getString(16));
                    source.put("percentual_texto", rs.getString(17));
                    source.put("contagem_principal", rs.getBoolean(18));
                    source.put("faixa_etaria", rs.getString(19));
                    sources.put(rs.getInt(1), source);
                }, extractionId);
        // The LLM reading stays fixed: freeze the extracted occurrences before the first replacement
        // (later replacements find it already frozen; curator-only extractions have no LLM reading).
        jdbc.update("""
                UPDATE extracao e SET ocorrencias_llm = COALESCE((
                    SELECT jsonb_agg(to_jsonb(o) - 'id_extracao' ORDER BY o.ordem)
                    FROM ocorrencia_extraida o WHERE o.id_extracao = e.id_extracao), '[]'::jsonb)
                WHERE e.id_extracao = ? AND e.ocorrencias_llm IS NULL AND e.id_externo NOT LIKE 'curadoria:%'""", extractionId);
        jdbc.update("DELETE FROM ocorrencia_extraida WHERE id_extracao = ?", extractionId);

        int order = 0;
        for (var occurrence : curated) {
            order++;
            String seal = occurrence.locationSeal();
            LocationResolver.Resolution place = locations.resolver().resolve(
                    occurrence.municipality(), occurrence.state(), occurrence.latitude(), occurrence.longitude());
            BigDecimal latitude = null, longitude = null;
            Integer municipalityId = place.municipalityId(), stateId = place.stateId();
            switch (seal) {
                case "EXATA" -> {
                    if (occurrence.latitude() == null || occurrence.longitude() == null) throw invalid(order,
                            "informe latitude e longitude para marcar a localização como exata.");
                    latitude = occurrence.latitude();
                    longitude = occurrence.longitude();
                }
                case "MUNICIPIO" -> {
                    if (municipalityId == null || place.precision() == Precision.ESTADO || place.precision() == Precision.SEM_LOCAL) {
                        throw invalid(order, "município não reconhecido na base do IBGE" + (place.note() == null ? "" : " (" + place.note() + ")")
                                + ". Corrija o município/UF ou escolha outro selo.");
                    }
                    LocationResolver.Resolution centroid = locations.resolver().resolve(occurrence.municipality(), occurrence.state(), null, null);
                    latitude = centroid.latitude();
                    longitude = centroid.longitude();
                }
                case "ESTADO" -> {
                    if (stateId == null) throw invalid(order, "UF não reconhecida. Informe a sigla ou o nome do estado.");
                    // Point at the state capital's centroid; the seal says only the state is known.
                    LocationResolver.Resolution capital = locations.resolver().resolve(null, occurrence.state(), null, null);
                    latitude = capital.latitude();
                    longitude = capital.longitude();
                }
                case "PAIS" -> {
                    municipalityId = null; stateId = null;
                    LocationResolver.Resolution brasilia = locations.resolver().country(null);
                    latitude = brasilia.latitude();
                    longitude = brasilia.longitude();
                }
                default -> { municipalityId = null; stateId = null; }
            }
            if (seal.equals("ESTADO")) municipalityId = null;
            if ((occurrence.hostAgeValue() == null) != (occurrence.hostAgeUnit() == null)) {
                throw invalid(order, "informe a idade com valor e unidade juntos.");
            }
            boolean ageFromForm = occurrence.hostAgeValue() != null;

            Map<String, Object> source = occurrence.sourceId() == null ? null : sources.get(occurrence.sourceId());
            Map<String, Object> others = new LinkedHashMap<>();
            if (source != null && source.get("outros") != null) {
                try { others.putAll(JSON.readValue((String) source.get("outros"), new com.fasterxml.jackson.core.type.TypeReference<LinkedHashMap<String, Object>>() { })); }
                catch (Exception ignored) { /* evidence is optional */ }
            }
            others.remove("location_note");
            if (ExtractionText.clean(occurrence.notes()) != null) others.put("curator_notes", occurrence.notes().strip());
            String original = source == null || ((String) source.get("original")).isEmpty() ? null : (String) source.get("original");

            jdbc.update("""
                    INSERT INTO ocorrencia_extraida (id_extracao, ordem, status_curadoria, doenca, doenca_original, parasito, vetor,
                        hospedeiro, categoria_hospedeiro, municipio_texto, uf_texto, id_municipio, id_estado, latitude, longitude,
                        precisao_local, ano, data_inicio, data_fim, origem_data, sexo_hospedeiro, idade_valor, idade_unidade,
                        faixa_etaria, tratamento, desfecho, chave_ocorrencia, tipo_registro, quantidade_total, quantidade_afetada,
                        unidade_contagem, percentual_texto, contagem_principal, outros)
                    VALUES (?, ?, 'CURADA', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,
                        ?, ?, ?, ?, ?, ?, ?, ?::jsonb)""",
                    extractionId, order, ExtractionText.clean(occurrence.disease()), original, ExtractionText.clean(occurrence.parasite()),
                    ExtractionText.clean(occurrence.vector()), ExtractionText.clean(occurrence.host()), ExtractionText.clean(occurrence.hostCategory()),
                    ExtractionText.clean(occurrence.municipality()), ExtractionText.clean(occurrence.state()), municipalityId, stateId,
                    latitude, longitude, seal, occurrence.year(),
                    source == null ? null : source.get("data_inicio"), source == null ? null : source.get("data_fim"),
                    source == null ? null : source.get("origem_data"),
                    formOrSource(occurrence.hostSex(), source, "sexo_hospedeiro"),
                    ageFromForm ? occurrence.hostAgeValue() : fromSource(source, "idade_valor"),
                    ageFromForm ? occurrence.hostAgeUnit() : fromSource(source, "idade_unidade"),
                    formOrSource(occurrence.hostAgeBand(), source, "faixa_etaria"),
                    formOrSource(occurrence.treatment(), source, "tratamento"), formOrSource(occurrence.outcome(), source, "desfecho"),
                    fromSource(source, "chave_ocorrencia"), fromSource(source, "tipo_registro"), fromSource(source, "quantidade_total"),
                    fromSource(source, "quantidade_afetada"), fromSource(source, "unidade_contagem"), fromSource(source, "percentual_texto"),
                    source == null || !Boolean.FALSE.equals(source.get("contagem_principal")), write(others));
        }
        return order;
    }

    private static Object fromSource(Map<String, Object> source, String key) {
        return source == null ? null : source.get(key);
    }

    /** The curator's value when sent; otherwise what the extracted occurrence had. */
    private static Object formOrSource(String formValue, Map<String, Object> source, String key) {
        String value = ExtractionText.clean(formValue);
        return value != null ? value : fromSource(source, key);
    }

    private static ResponseStatusException invalid(int order, String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ocorrência " + order + ": " + message);
    }

    private Outcome store(Integer submissionId, String externalId, String model, String raw, ExtractionReader.Result read) {
        Integer extractionId = jdbc.queryForObject("""
                INSERT INTO extracao (id_submissao, id_externo, modelo, qualidade, ocorrencias_lidas, observacao_leitura, conteudo_bruto)
                VALUES (?, ?, ?, ?, ?, ?, ?) RETURNING id_extracao""", Integer.class,
                submissionId, externalId, truncate(model, 200), read.quality().name(),
                read.occurrences().size(), truncate(read.note(), 1000), raw);

        Map<Precision, Integer> byPrecision = new EnumMap<>(Precision.class);
        int order = 0;
        for (JsonNode occurrence : read.occurrences()) {
            Precision precision = insertOccurrence(extractionId, ++order, occurrence);
            byPrecision.merge(precision, 1, Integer::sum);
        }
        return new Outcome(externalId, submissionId, true, read.quality().name(), read.occurrences().size(), byPrecision, read.note());
    }

    private Precision insertOccurrence(Integer extractionId, int order, JsonNode occurrence) {
        JsonNode host = occurrence.path("host");
        JsonNode location = occurrence.path("location");
        String diseaseOriginal = diseaseText(occurrence);
        LocationResolver.Resolution place = locations.resolver().resolve(
                text(location, "municipality_candidate"), text(location, "state_candidate"),
                decimal(location.path("latitude")), decimal(location.path("longitude")));

        Map<String, Object> others = new LinkedHashMap<>();
        Iterator<Map.Entry<String, JsonNode>> fields = occurrence.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> field = fields.next();
            if (!MAPPED.contains(field.getKey()) && !field.getValue().isNull()) others.put(field.getKey(), field.getValue());
        }
        putIfPresent(others, "host_sex", host.path("sex"));
        putIfPresent(others, "host_age", host.path("age"));
        putIfPresent(others, "parasite_raw_name", occurrence.path("parasite").path("raw_name"));
        putIfPresent(others, "location_note", place.note() == null ? null : JSON.getNodeFactory().textNode(place.note()));

        jdbc.update("""
                INSERT INTO ocorrencia_extraida (id_extracao, ordem, doenca, doenca_original, parasito, vetor, hospedeiro,
                    categoria_hospedeiro, local_texto, municipio_texto, uf_texto, id_municipio, id_estado, latitude, longitude,
                    precisao_local, ano, outros)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb)""",
                extractionId, order, truncate(ExtractionText.normalizeDisease(diseaseOriginal), 300), truncate(diseaseOriginal, 300),
                truncate(firstText(occurrence.path("parasite"), "scientific_name", "raw_name"), 300),
                truncate(vectorText(occurrence.path("vector")), 300),
                truncate(firstText(host, "scientific_name", "raw_name", "especie"), 300),
                truncate(text(host, "category"), 100),
                truncate(text(location, "location_raw"), 1000), truncate(text(location, "municipality_candidate"), 300),
                truncate(text(location, "state_candidate"), 100), place.municipalityId(), place.stateId(),
                place.latitude(), place.longitude(), place.precision().name(),
                year(occurrence.path("event_year").asText(null)), write(others));
        return place.precision();
    }

    /** Bare DOI ("10.xxxx/...") from whatever the pipeline sends (plain, "doi:" or a doi.org URL). */
    static String doi(String value) {
        if (value == null) return null;
        Matcher matcher = DOI.matcher(value);
        return matcher.find() ? matcher.group().replaceAll("[.,;)]+$", "") : null;
    }

    private static String diseaseText(JsonNode occurrence) {
        return firstText(occurrence.path("disease"), "normalized_name", "raw_name");
    }

    private static String vectorText(JsonNode vector) {
        if (vector == null || vector.isNull() || vector.isMissingNode()) return null;
        if (vector.isTextual()) return ExtractionText.clean(vector.asText());
        return firstText(vector, "scientific_name", "raw_name", "name");
    }

    private static String firstText(JsonNode node, String... keys) {
        if (node == null) return null;
        for (String key : keys) {
            String value = text(node, key);
            if (value != null) return value;
        }
        return null;
    }

    private static String text(JsonNode node, String key) {
        JsonNode value = node == null ? null : node.get(key);
        return value == null || value.isNull() || value.isContainerNode() ? null : ExtractionText.clean(value.asText());
    }

    private static BigDecimal decimal(JsonNode node) {
        if (node == null || node.isNull() || node.isMissingNode()) return null;
        try { return node.isNumber() ? node.decimalValue() : new BigDecimal(node.asText().strip()); }
        catch (NumberFormatException invalid) { return null; }
    }

    private static Integer year(String value) {
        if (value == null) return null;
        Matcher matcher = YEAR.matcher(value);
        return matcher.find() ? Integer.valueOf(matcher.group(1)) : null;
    }

    private static void putIfPresent(Map<String, Object> target, String key, JsonNode value) {
        if (value != null && !value.isNull() && !value.isMissingNode() && !(value.isTextual() && ExtractionText.clean(value.asText()) == null)) {
            target.put(key, value);
        }
    }

    private static String rawText(Object sumarization) {
        if (sumarization == null) return "";
        if (sumarization instanceof String text) return text;
        if (sumarization instanceof JsonNode node) return node.isTextual() ? node.asText() : node.toString();
        return write(sumarization); // Map/List bound by Spring from a JSON object
    }

    private static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }

    private static String write(Object value) {
        try { return JSON.writeValueAsString(value); }
        catch (Exception impossible) { throw new IllegalStateException(impossible); }
    }
}
