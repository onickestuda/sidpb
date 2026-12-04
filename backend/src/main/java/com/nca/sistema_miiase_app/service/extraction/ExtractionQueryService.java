package com.nca.sistema_miiase_app.service.extraction;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nca.sistema_miiase_app.dto.response.mapa.MapOccurrenceDto;

/** Read side of the extractions: map points (curated or not) and the curator's detail view. */
@Service
public class ExtractionQueryService {

    public record OccurrenceView(Integer id, int order, String curationStatus, String disease, String diseaseOriginal,
                                 String parasite, String vector, String host, String hostCategory, String locationText,
                                 String municipality, String state, String locationPrecision, BigDecimal latitude,
                                 BigDecimal longitude, Integer year, Map<String, Object> others) { }

    public record ExtractionView(Integer submissionId, String externalId, String model, String quality,
                                 int occurrencesRead, String readingNote, Instant receivedAt, String rawContent,
                                 List<OccurrenceView> occurrences) { }

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String OCCURRENCE_COLUMNS = """
            o.id_ocorrencia_extraida, o.ordem, o.status_curadoria, o.doenca, o.doenca_original, o.parasito, o.vetor,
            o.hospedeiro, o.categoria_hospedeiro, o.local_texto, COALESCE(m.nome, o.municipio_texto) AS municipio,
            COALESCE(es.sigla, o.uf_texto) AS uf, o.precisao_local, o.latitude, o.longitude, o.ano, o.outros::text AS outros,
            o.data_inicio, o.data_fim, o.origem_data, o.sexo_hospedeiro, o.idade_valor, o.idade_unidade, o.faixa_etaria, o.tratamento,
            o.desfecho, o.chave_ocorrencia, o.tipo_registro, o.quantidade_total, o.quantidade_afetada,
            o.unidade_contagem, o.percentual_texto, o.contagem_principal
            """;

    /**
     * First and last year of the occurrence: from its partial dates, else its single year, else the article's
     * year (all of them are dates of the occurrence). Only a row with none of them has no year.
     */
    private static final String START_YEAR = "COALESCE(CAST(left(o.data_inicio, 4) AS INTEGER), o.ano, s.ano)";
    private static final String END_YEAR = "COALESCE(CAST(left(o.data_fim, 4) AS INTEGER), " + START_YEAR + ")";

    private final JdbcTemplate jdbc;

    public ExtractionQueryService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    /** Filters of the map that apply to extracted rows (all optional; already validated and normalized). */
    public record MapFilter(String uf, String city, Integer fromYear, Integer toYear, String hostCategory, String sex,
                            Integer diseaseId, Integer parasiteId, Integer vectorId, Integer sourceId, String sourceType) {
        public static final MapFilter NONE = new MapFilter(null, null, null, null, null, null, null, null, null, null, null);
    }

    /** Extracted occurrences shown to everyone: not yet curated and curated; rejected ones never appear. */
    public List<MapOccurrenceDto> mapOccurrences() {
        return mapOccurrences(MapFilter.NONE);
    }

    /**
     * Same, filtered. A period keeps the rows whose period (data_inicio..data_fim, else ano, else the article's
     * year) overlaps it. Ids match the links to doenca/parasito/vetor kept by the V017 trigger and the article's
     * source (V018); a row without that attribute is left out while it is filtered.
     */
    public List<MapOccurrenceDto> mapOccurrences(MapFilter filter) {
        StringBuilder where = new StringBuilder("WHERE o.status_curadoria IN ('NAO_CURADA', 'CURADA')");
        List<Object> args = new ArrayList<>();
        if (filter.uf() != null) { where.append(" AND COALESCE(es.sigla, o.uf_texto) = ?"); args.add(filter.uf()); }
        if (filter.city() != null) { where.append(" AND lower(COALESCE(m.nome, o.municipio_texto)) = lower(?)"); args.add(filter.city()); }
        if (filter.fromYear() != null) { where.append(" AND ").append(END_YEAR).append(" >= ?"); args.add(filter.fromYear()); }
        if (filter.toYear() != null) { where.append(" AND ").append(START_YEAR).append(" <= ?"); args.add(filter.toYear()); }
        if (filter.hostCategory() != null) { where.append(" AND o.categoria_hospedeiro = ?"); args.add(filter.hostCategory()); }
        if (filter.sex() != null) { where.append(" AND o.sexo_hospedeiro = ?"); args.add(filter.sex()); }
        if (filter.diseaseId() != null) { where.append(" AND o.id_doenca = ?"); args.add(filter.diseaseId()); }
        if (filter.parasiteId() != null) { where.append(" AND o.id_parasito = ?"); args.add(filter.parasiteId()); }
        if (filter.vectorId() != null) { where.append(" AND o.id_vetor = ?"); args.add(filter.vectorId()); }
        if (filter.sourceId() != null) { where.append(" AND s.id_fonte = ?"); args.add(filter.sourceId()); }
        if (filter.sourceType() != null) { where.append(" AND lower(f.tipo_fonte) = lower(?)"); args.add(filter.sourceType()); }
        return jdbc.query("SELECT " + OCCURRENCE_COLUMNS + """
                , s.id_submissao, s.titulo, s.ano AS ano_artigo, COALESCE(s.dados_curados, s.dados_usuario)::text AS artigo, e.modelo,
                f.id_fonte, f.nome_fonte, f.tipo_fonte
                FROM ocorrencia_extraida o
                JOIN extracao e ON e.id_extracao = o.id_extracao
                JOIN submissao_artigo s ON s.id_submissao = e.id_submissao
                LEFT JOIN fonte f ON f.id_fonte = s.id_fonte
                LEFT JOIN municipio m ON m.id_municipio = o.id_municipio
                LEFT JOIN estado es ON es.id_estado = o.id_estado
                """ + where + " ORDER BY o.id_ocorrencia_extraida", (rs, row) -> toMap(rs), args.toArray());
    }

    public ExtractionView detail(Integer submissionId) {
        List<ExtractionView> found = jdbc.query("""
                SELECT e.id_extracao, e.id_externo, e.modelo, e.qualidade, e.ocorrencias_lidas, e.observacao_leitura,
                       e.recebida_em, e.conteudo_bruto
                FROM extracao e WHERE e.id_submissao = ?""", (rs, row) -> new ExtractionView(submissionId,
                rs.getString("id_externo"), rs.getString("modelo"), rs.getString("qualidade"), rs.getInt("ocorrencias_lidas"),
                rs.getString("observacao_leitura"), rs.getTimestamp("recebida_em").toInstant(), rs.getString("conteudo_bruto"),
                occurrences(rs.getInt("id_extracao"))), submissionId);
        if (found.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Esta submissão não veio de uma extração automática.");
        return found.get(0);
    }

    private List<OccurrenceView> occurrences(int extractionId) {
        return jdbc.query("SELECT " + OCCURRENCE_COLUMNS + """
                FROM ocorrencia_extraida o
                LEFT JOIN municipio m ON m.id_municipio = o.id_municipio
                LEFT JOIN estado es ON es.id_estado = o.id_estado
                WHERE o.id_extracao = ? ORDER BY o.ordem""", (rs, row) -> new OccurrenceView(
                rs.getInt("id_ocorrencia_extraida"), rs.getInt("ordem"), rs.getString("status_curadoria"),
                rs.getString("doenca"), rs.getString("doenca_original"), rs.getString("parasito"), rs.getString("vetor"),
                rs.getString("hospedeiro"), rs.getString("categoria_hospedeiro"), rs.getString("local_texto"),
                rs.getString("municipio"), rs.getString("uf"), rs.getString("precisao_local"), rs.getBigDecimal("latitude"),
                rs.getBigDecimal("longitude"), (Integer) rs.getObject("ano"), withDates(others(rs.getString("outros")), rs)), extractionId);
    }

    private MapOccurrenceDto toMap(ResultSet rs) throws SQLException {
        Map<String, Object> article = others(rs.getString("artigo"));
        Integer articleYear = (Integer) rs.getObject("ano_artigo");
        Integer eventYear = (Integer) rs.getObject("ano");
        @SuppressWarnings("unchecked")
        List<String> authors = article.get("authors") instanceof List<?> list ? (List<String>) list : List.of();
        String doi = article.get("doi") instanceof String value && !value.isBlank() ? value.strip() : null;
        String title = article.get("title") instanceof String value && !value.isBlank() ? value : rs.getString("titulo");
        var source = new MapOccurrenceDto.FonteDto((Integer) rs.getObject("id_fonte"), rs.getString("nome_fonte"),
                rs.getString("tipo_fonte"), new ArrayList<>(authors), title,
                doi == null ? null : "https://doi.org/" + doi, articleYear == null ? null : LocalDate.of(articleYear, 1, 1));

        int id = rs.getInt("id_ocorrencia_extraida");
        // The point stored at import: the coordinate (EXATA), the municipality's centroid (MUNICIPIO), the state
        // capital's (ESTADO) or Brasília's (PAIS); precisaoLocal tells the screen how precise it is. SEM_LOCAL has none.
        BigDecimal latitude = rs.getBigDecimal("latitude");
        BigDecimal longitude = rs.getBigDecimal("longitude");
        if (latitude == null || longitude == null || "SEM_LOCAL".equals(rs.getString("precisao_local"))) latitude = longitude = null;
        var dto = new MapOccurrenceDto(-id, null, rs.getString("municipio"), rs.getString("uf"), null,
                latitude, longitude, rs.getString("doenca"), rs.getString("hospedeiro"),
                rs.getString("categoria_hospedeiro"), rs.getString("parasito"), rs.getString("vetor"),
                null, null, List.of(source)); // only the year is known: never fake a day/month
        Map<String, Object> others = withDates(others(rs.getString("outros")), rs);
        if (rs.getString("desfecho") != null) dto.setDesfecho(rs.getString("desfecho"));
        else if (others.get("outcome") instanceof String outcome) dto.setDesfecho(outcome); // loaded before V015
        if (eventYear != null) others.put("event_year", eventYear);
        if (rs.getString("doenca_original") != null) others.put("disease_original", rs.getString("doenca_original"));
        if (rs.getString("local_texto") != null) others.put("location_raw", rs.getString("local_texto"));
        dto.setChave("E-" + id);
        dto.setCuradoria(rs.getString("status_curadoria"));
        dto.setPrecisaoLocal(rs.getString("precisao_local"));
        dto.setIdSubmissao(rs.getInt("id_submissao"));
        dto.setModeloExtracao(rs.getString("modelo"));
        dto.setOutros(others);
        return dto;
    }

    /**
     * Partial dates (AAAA, AAAA-MM...), host sex/age, treatment and counts go with "outros": the screens already
     * show it, so the response contract does not change.
     */
    private static Map<String, Object> withDates(Map<String, Object> others, ResultSet rs) throws SQLException {
        for (String column : List.of("data_inicio", "data_fim", "origem_data", "sexo_hospedeiro", "idade_unidade", "faixa_etaria", "tratamento", "desfecho",
                "chave_ocorrencia", "tipo_registro", "unidade_contagem", "percentual_texto")) {
            if (rs.getString(column) != null) others.put(column, rs.getString(column));
        }
        for (String column : List.of("quantidade_total", "quantidade_afetada")) {
            if (rs.getObject(column) != null) others.put(column, rs.getInt(column));
        }
        // Rows of one occurrence (one per parasite) share its counts: only the main one is summed.
        others.put("contagem_principal", rs.getBoolean("contagem_principal"));
        BigDecimal age = rs.getBigDecimal("idade_valor");
        if (age != null) { // 59.00 -> 59, 0.50 -> 0.5 (never "6E+1")
            BigDecimal plain = age.stripTrailingZeros();
            others.put("idade_valor", plain.scale() < 0 ? plain.setScale(0) : plain);
        }
        return others;
    }

    private static Map<String, Object> others(String json) {
        if (json == null) return new LinkedHashMap<>();
        try { return JSON.readValue(json, new TypeReference<LinkedHashMap<String, Object>>() { }); }
        catch (Exception invalid) { return new LinkedHashMap<>(); }
    }
}
