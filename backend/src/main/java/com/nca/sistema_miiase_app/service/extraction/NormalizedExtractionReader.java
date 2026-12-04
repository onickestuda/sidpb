package com.nca.sistema_miiase_app.service.extraction;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;

/**
 * Reads one line of the normalized delivery (pipeline v2: "id_artigo", "fonte", "ocorrencias") into
 * rows ready for ocorrencia_extraida: one row per parasite of each occurrence with status OK or REVISAR
 * (they enter as NAO_CURADA and the status goes to "outros"); the other statuses (COBERTO,
 * NAO_E_OCORRENCIA, EXCLUIDA_CARGA from a load adjustment...) are only counted. Nothing is invented: unknown values stay null and
 * everything without a column goes to "outros"; the whole line is kept as the raw content.
 */
public final class NormalizedExtractionReader {

    /** Pipeline statuses that become occurrences; the others are counted in the extraction note. */
    public static final Set<String> LOADED_STATUSES = Set.of("OK", "REVISAR");

    public record Article(String externalId, String title, List<String> authors, Integer year, String doi, String model) { }

    /** country: ISO code from the delivery ("BR"), null when not informed. */
    public record Place(String municipality, String state, String country, String text, String origin,
                        BigDecimal latitude, BigDecimal longitude, String note) { }

    /** Counts of the occurrence; "main" is true only on its first row (first parasite), for sums without repeats. */
    public record Count(String recordType, Integer total, Integer affected, String unit, String percentText, boolean main) { }

    public record Row(String key, String disease, String parasite, String host, String hostCategory, Place place,
                      String dateStart, String dateEnd, String dateOrigin, Integer year, String sex, BigDecimal ageValue,
                      String ageUnit, String ageBand, String treatment, String outcome, Count count, Map<String, Object> others) { }

    private static final Set<String> SEXES = Set.of("MASCULINO", "FEMININO", "NAO_INFORMADO", "NAO_SE_APLICA");
    private static final Set<String> AGE_UNITS = Set.of("DIAS", "SEMANAS", "MESES", "ANOS");
    private static final Set<String> AGE_BANDS = Set.of("NEONATO", "JOVEM", "ADULTO", "IDOSO", "NAO_SE_APLICA", "NAO_INFORMADO");

    public record Result(Article article, List<Row> rows, int occurrences, Map<String, Integer> skippedByStatus) { }

    private static final JsonNodeFactory NODES = JsonNodeFactory.instance;

    private NormalizedExtractionReader() { }

    /** True for a line of the normalized delivery (and not the legacy {"id","model","sumarization"} envelope). */
    public static boolean isNormalized(JsonNode line) {
        return line != null && line.isObject() && line.has("id_artigo") && line.path("ocorrencias").isArray();
    }

    public static Result read(JsonNode line) {
        JsonNode source = line.path("fonte");
        List<String> authors = new ArrayList<>();
        source.path("autores").forEach(author -> {
            String name = text(author.isObject() ? author.get("nome") : author);
            if (name != null && authors.size() < 50) authors.add(name);
        });
        String title = text(source.get("titulo"));
        if (title == null) title = text(line.get("arquivo"));
        JsonNode pipeline = line.path("pipeline");
        String model = join(text(pipeline.get("modelo_extracao")), text(pipeline.get("modelo_normalizacao")));
        Article article = new Article(text(line.get("id_artigo")), title, authors,
                source.path("ano").isInt() ? source.get("ano").asInt() : null, text(source.get("doi")), model);

        List<Row> rows = new ArrayList<>();
        Map<String, Integer> skipped = new LinkedHashMap<>();
        int occurrences = 0;
        for (JsonNode occurrence : line.path("ocorrencias")) {
            if (!occurrence.isObject()) continue;
            occurrences++;
            String status = text(occurrence.get("status"));
            if (!LOADED_STATUSES.contains(status)) {
                skipped.merge(String.valueOf(status), 1, Integer::sum);
                continue;
            }
            rows.addAll(rows(occurrence, status));
        }
        return new Result(article, rows, occurrences, skipped);
    }

    private static List<Row> rows(JsonNode occurrence, String status) {
        JsonNode host = occurrence.path("hospedeiro");
        JsonNode date = occurrence.path("data");
        String start = text(date.get("inicio"));
        String end = text(date.get("fim"));
        Integer year = singleYear(start, end);
        Place place = place(occurrence.path("locais"));
        String hostName = taxon(host.get("nome_cientifico"));
        String sex = SEXES.contains(host.path("sexo").asText()) ? host.get("sexo").asText() : null;
        JsonNode age = host.path("idade");
        // An age needs both value and unit; a unit alone (no number) says nothing.
        BigDecimal ageValue = age.path("valor").isNumber() && AGE_UNITS.contains(age.path("unidade").asText())
                ? age.get("valor").decimalValue() : null;
        String ageUnit = ageValue == null ? null : age.get("unidade").asText();
        String ageBand = AGE_BANDS.contains(age.path("faixa").asText()) ? age.get("faixa").asText() : null;
        // Counts are summed once per occurrence (first parasite row), never for a covered occurrence nor
        // for one a load adjustment marked as repeated elsewhere ("contagem_principal": false).
        // "contagem_principal": false comes from a load adjustment: the count is already in another article.
        boolean counted = occurrence.path("contagem_principal").asBoolean(true);
        List<JsonNode> parasites = new ArrayList<>();
        occurrence.path("parasitos").forEach(parasites::add);
        if (parasites.isEmpty()) parasites.add(NODES.objectNode());

        JsonNode counting = occurrence.path("contagem");
        String unit = text(counting.get("unidade"));
        String recordType = text(occurrence.get("tipo_registro"));

        List<Row> rows = new ArrayList<>();
        for (JsonNode parasite : parasites) {
            Count count = new Count("INDIVIDUAL".equals(recordType) || "AGREGADO".equals(recordType) ? recordType : null,
                    integer(counting.get("quantidade_total")), integer(counting.get("quantidade_afetada")),
                    "HOSPEDEIROS".equals(unit) || "EPISODIOS".equals(unit) ? unit : null,
                    text(counting.get("percentual_texto")), counted && rows.isEmpty());
            Map<String, Object> others = new LinkedHashMap<>();
            put(others, "chave", occurrence.get("chave"));
            put(others, "status_pipeline", status == null ? null : NODES.textNode(status));
            put(others, "motivos", occurrence.get("motivos"));
            put(others, "requer_revisao", occurrence.get("requer_revisao"));
            put(others, "coberto_por", occurrence.get("coberto_por"));
            put(others, "tipo_infestacao", occurrence.get("tipo_infestacao"));
            put(others, "refs_origem", occurrence.get("refs_origem"));
            put(others, "contida_em", occurrence.get("contida_em"));
            put(others, "hospedeiro_extraido", host);
            put(others, "parasite_raw_name", parasite.get("nome_original"));
            put(others, "parasito_extraido", parasite);
            if (parasites.size() > 1) {
                ArrayNode names = NODES.arrayNode();
                parasites.forEach(other -> { String name = taxon(other.get("nome_cientifico")); if (name != null) names.add(name); });
                others.put("parasitos_da_ocorrencia", names);
            }
            put(others, "tratamento_original", occurrence.get("tratamento_original"));
            put(others, "desfecho_original", occurrence.get("desfecho_original"));
            put(others, "alertas", occurrence.get("alertas"));
            put(others, "locais", occurrence.get("locais"));
            put(others, "local_origem", place.origin() == null ? null : NODES.textNode(place.origin()));
            put(others, "location_note", place.note() == null ? null : NODES.textNode(place.note()));
            put(others, "ajustes_carga", occurrence.get("ajustes_carga"));

            rows.add(new Row(text(occurrence.get("chave")), ExtractionText.normalizeDisease(text(occurrence.get("doenca"))),
                    taxon(parasite.get("nome_cientifico")), hostName, category(host, hostName), place,
                    start, end, text(date.get("origem")), year, sex, ageValue, ageUnit, ageBand,
                    text(occurrence.get("tratamento")), text(occurrence.get("desfecho")), count, others));
        }
        return rows;
    }

    /**
     * Where the case happened: the first place marked CASO with a municipality (else with a state, else
     * the first CASO); only when there is no CASO, the institution. A foreign country is never matched
     * against the Brazilian base. Coordinates only for a point read without pending review.
     */
    static Place place(JsonNode places) {
        List<JsonNode> cases = new ArrayList<>();
        List<JsonNode> institutions = new ArrayList<>();
        places.forEach(place -> ("INSTITUICAO".equals(text(place.get("origem_local"))) ? institutions : cases).add(place));
        List<JsonNode> candidates = cases.isEmpty() ? institutions : cases;
        if (candidates.isEmpty()) return new Place(null, null, null, null, null, null, null, null);
        JsonNode chosen = candidates.stream().filter(place -> text(place.get("municipio")) != null).findFirst()
                .orElse(candidates.stream().filter(place -> text(place.get("uf")) != null).findFirst().orElse(candidates.get(0)));

        String origin = text(chosen.get("origem_local"));
        String country = text(chosen.get("pais"));
        String placeText = text(chosen.get("nome_local"));
        if (placeText == null) placeText = text(chosen.get("texto_bruto"));
        if (country != null && !country.equals("BR")) {
            return new Place(null, null, country, placeText, origin, null, null, "País informado \"" + country + "\": local não comparado à base do IBGE.");
        }
        BigDecimal latitude = null, longitude = null;
        JsonNode coordinate = chosen.path("coordenada");
        JsonNode decimal = coordinate.path("decimal");
        if ("PONTO".equals(text(coordinate.get("tipo"))) && !coordinate.path("revisao_pendente").asBoolean(false)
                && decimal.path("lat").isNumber() && decimal.path("lon").isNumber()) {
            latitude = decimal.get("lat").decimalValue();
            longitude = decimal.get("lon").decimalValue();
        }
        String note = cases.isEmpty() ? "Sem local do caso; usado o local da instituição." : null;
        return new Place(text(chosen.get("municipio")), text(chosen.get("uf")), country, placeText, origin, latitude, longitude, note);
    }

    /** Explicit category of the delivery; otherwise derived from the host and its condition. */
    static String category(JsonNode host, String hostName) {
        String explicit = text(host.get("categoria"));
        if (explicit != null) return explicit;
        if ("Homo sapiens".equals(hostName)) return "HUMANO";
        return switch (String.valueOf(text(host.get("condicao")))) {
            case "ANIMAL_PRODUCAO" -> "ANIMAL_PRODUCAO";
            case "VIDA_LIVRE" -> "ANIMAL_SELVAGEM";
            case "COM_TUTOR" -> "ANIMAL_COMPANHIA";
            default -> null;
        };
    }

    /** The year only when the event (or the whole period) falls in a single year. */
    static Integer singleYear(String start, String end) {
        if (start == null || start.length() < 4) return null;
        String first = start.substring(0, 4);
        if (end != null && (end.length() < 4 || !end.startsWith(first))) return null;
        return Integer.valueOf(first);
    }

    /** Non-negative whole number, or null (percentages and text are never turned into counts). */
    private static Integer integer(JsonNode node) {
        return node != null && node.canConvertToInt() && node.isIntegralNumber() && node.asInt() >= 0 ? node.asInt() : null;
    }

    /** Scientific name, or null for the pipeline's "not applicable/informed" markers. */
    private static String taxon(JsonNode node) {
        String value = text(node);
        return value == null || value.startsWith("NAO_") ? null : value;
    }

    /** Text value; null for blank, the literal "null" and the pipeline's NAO_INFORMADO. */
    static String text(JsonNode node) {
        if (node == null || node.isNull() || node.isContainerNode()) return null;
        String value = ExtractionText.clean(node.asText());
        return value == null || value.equals("NAO_INFORMADO") ? null : value;
    }

    private static String join(String first, String second) {
        if (first == null) return second;
        return second == null || second.equalsIgnoreCase(first) ? first : first + " / " + second;
    }

    private static void put(Map<String, Object> target, String key, JsonNode value) {
        if (value == null || value.isNull() || value.isMissingNode()) return;
        if (value.isContainerNode() && value.isEmpty()) return;
        if (value.isTextual() && ExtractionText.clean(value.asText()) == null) return;
        target.put(key, value);
    }
}
