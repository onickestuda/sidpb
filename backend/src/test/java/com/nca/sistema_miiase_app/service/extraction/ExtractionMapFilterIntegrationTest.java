package com.nca.sistema_miiase_app.service.extraction;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import com.nca.sistema_miiase_app.domain.repository.UsuarioRepository;
import com.nca.sistema_miiase_app.dto.curation.ApproveRequestDto;
import com.nca.sistema_miiase_app.dto.filter.ocorrencia.OcorrenciaFiltroDto;
import com.nca.sistema_miiase_app.dto.submission.ArticleDataDto;
import com.nca.sistema_miiase_app.service.curation.CurationService;
import com.nca.sistema_miiase_app.dto.response.mapa.MapOccurrenceDto;
import com.nca.sistema_miiase_app.service.analytics.MapDataService;
import com.nca.sistema_miiase_app.service.extraction.ExtractionQueryService.MapFilter;

/** Filters of the map over extracted occurrences: reference tables (V017), article source (V018) and dates. Fictitious data. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
@Transactional
class ExtractionMapFilterIntegrationTest {
    @Autowired ExtractionIngestionService ingestion;
    @Autowired ExtractionQueryService query;
    @Autowired MapDataService map;
    @Autowired JdbcTemplate jdbc;
    @Autowired CurationService curation;
    @Autowired UsuarioRepository users;

    /** O1 dated 2008 (parasite A); O2 without its own date (parasite B): only the article's year, 2015. */
    private int load() {
        return load(null);
    }

    private int load(String doi) {
        String parasiteA = "Parasitus teste " + UUID.randomUUID();
        String parasiteB = "Parasitus outro " + UUID.randomUUID();
        String line = """
                {"id_artigo": "teste-filtro-%s", "fonte": {"titulo": "Artigo de teste %s", "ano": 2015, "doi": %s,
                            "autores": [{"nome": "Autora Ficticia"}]},
                 "ocorrencias": [
                   {"chave": "O1", "status": "OK", "doenca": "miíase", "data": {"inicio": "2008-04", "origem": "DATA_EVENTO"},
                    "hospedeiro": {"nome_cientifico": "Homo sapiens", "sexo": "FEMININO"},
                    "parasitos": [{"nome_cientifico": "%s"}], "locais": []},
                   {"chave": "O2", "status": "OK", "doenca": "miíase", "data": {"origem": "NAO_INFORMADA"},
                    "hospedeiro": {"nome_cientifico": "Homo sapiens"},
                    "parasitos": [{"nome_cientifico": "%s"}], "locais": []}
                 ]}""".formatted(UUID.randomUUID(), UUID.randomUUID(), doi == null ? "null" : "\"" + doi + "\"",
                parasiteA, parasiteB);
        return ingestion.ingestNormalized(line).submissionId();
    }

    private static List<String> keys(List<MapOccurrenceDto> found, int submission) {
        return found.stream().filter(row -> Integer.valueOf(submission).equals(row.getIdSubmissao()))
                .map(row -> (String) row.getOutros().get("chave_ocorrencia")).sorted().toList();
    }

    private Integer id(String sql, int submission, String key) {
        return jdbc.queryForObject(sql + " " + """
                 FROM ocorrencia_extraida o JOIN extracao e ON e.id_extracao = o.id_extracao
                 WHERE e.id_submissao = ? AND o.chave_ocorrencia = ?""", Integer.class, submission, key);
    }

    private static MapFilter filter(Integer from, Integer to, Integer disease, Integer parasite) {
        return new MapFilter(null, null, from, to, null, null, disease, parasite, null, null, null);
    }

    @Test void artigoSemOcorrenciaCarregavelNaoEhGravado() {
        String id = "teste-vazio-" + UUID.randomUUID();
        String title = "Artigo vazio " + UUID.randomUUID();
        String line = """
                {"id_artigo": "%s", "fonte": {"titulo": "%s", "ano": 2015},
                 "ocorrencias": [{"chave": "O1", "status": "NAO_E_OCORRENCIA", "parasitos": [], "locais": []},
                                 {"chave": "O2", "status": "COBERTO", "parasitos": [], "locais": []}]}""".formatted(id, title);
        var outcome = ingestion.ingestNormalized(line);
        assertFalse(outcome.created());
        assertNull(outcome.submissionId());
        assertEquals("SEM_OCORRENCIAS", outcome.quality());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM extracao WHERE id_externo = ?", Integer.class, id));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM fonte WHERE titulo = ?", Integer.class, title));
    }

    @Test void gatilhoLigaNomesAsTabelasDeReferencia() {
        int submission = load();
        Integer disease = id("SELECT o.id_doenca", submission, "O1");
        assertNotNull(disease);
        assertEquals(disease, id("SELECT o.id_doenca", submission, "O2"), "the same disease is linked once");
        assertEquals("Miíase", jdbc.queryForObject("SELECT nome_cientifico FROM doenca WHERE id_doenca = ?", String.class, disease));
        assertNotEquals(id("SELECT o.id_parasito", submission, "O1"), id("SELECT o.id_parasito", submission, "O2"));
        assertNull(id("SELECT o.id_vetor", submission, "O1"), "no vector, no link");
    }

    @Test void filtrosPorIdValemParaAsExtraidas() {
        int submission = load();
        Integer disease = id("SELECT o.id_doenca", submission, "O1");
        Integer parasiteA = id("SELECT o.id_parasito", submission, "O1");
        assertEquals(List.of("O1", "O2"), keys(query.mapOccurrences(filter(null, null, disease, null)), submission));
        assertEquals(List.of("O1"), keys(query.mapOccurrences(filter(null, null, null, parasiteA)), submission));
        assertEquals(List.of(), keys(query.mapOccurrences(new MapFilter(null, null, null, null, null, null, null, null, -1, null, null)), submission));

        OcorrenciaFiltroDto dto = new OcorrenciaFiltroDto();
        dto.setParasitaId(parasiteA);
        assertEquals(List.of("O1"), keys(map.buscarOcorrenciasMapa(dto), submission));
        dto.setTipoFonte("ARTIGO");
        assertEquals(List.of("O1"), keys(map.buscarOcorrenciasMapa(dto), submission));
        dto.setTipoFonte("tese");
        assertEquals(List.of(), keys(map.buscarOcorrenciasMapa(dto), submission));
    }

    private Integer source(int submission) {
        return jdbc.queryForObject("SELECT id_fonte FROM submissao_artigo WHERE id_submissao = ?", Integer.class, submission);
    }

    @Test void artigoViraFonteEFiltroPorFonteValeParaAsExtraidas() {
        int submission = load();
        Integer source = source(submission);
        assertNotNull(source);
        var row = jdbc.queryForMap("SELECT tipo_fonte, titulo, autores::text AS autores, url, data FROM fonte WHERE id_fonte = ?", source);
        assertEquals("artigo", row.get("tipo_fonte"));
        assertTrue(((String) row.get("titulo")).startsWith("Artigo de teste"));
        assertEquals("[\"Autora Ficticia\"]", row.get("autores"));
        assertNull(row.get("url"));
        assertNull(row.get("data"), "only the year is known: no invented day/month");

        OcorrenciaFiltroDto dto = new OcorrenciaFiltroDto();
        dto.setFonteId(source);
        assertEquals(List.of("O1", "O2"), keys(map.buscarOcorrenciasMapa(dto), submission));
        var found = map.buscarOcorrenciasMapa(dto).stream()
                .filter(occurrence -> Integer.valueOf(submission).equals(occurrence.getIdSubmissao())).findFirst().orElseThrow();
        assertEquals(source, found.getFontes().getFirst().getIdFonte());
        assertEquals("artigo", found.getFontes().getFirst().getTipoFonte());
        dto.setFonteId(-1);
        assertEquals(List.of(), keys(map.buscarOcorrenciasMapa(dto), submission));
    }

    @Test void mesmoArtigoReaproveitaAFontePeloDoi() {
        String doi = "10.0000/teste." + UUID.randomUUID();
        int first = load(doi);
        int second = load(doi.toUpperCase());
        assertEquals(source(first), source(second), "same DOI, same source; a reload never duplicates it");
        assertEquals("https://doi.org/" + doi, jdbc.queryForObject("SELECT url FROM fonte WHERE id_fonte = ?", String.class, source(first)));
        assertNotEquals(source(first), source(load()), "another article, another source");
    }

    @Test void aprovacaoCorrigeAFonteDoArtigo() {
        int submission = load();
        Integer curator = users.findByEmail("curador@sidpb.local").orElseThrow().getId();
        var curated = new ArticleDataDto("Título corrigido pelo curador", List.of("Autora Corrigida"), 2015, "10.0000/corrigido",
                "Miíase", null, null, null, null, null, null, null, null, null);
        curation.approve(submission, new ApproveRequestDto(curator, curated));
        var row = jdbc.queryForMap("SELECT titulo, autores::text AS autores, url FROM fonte WHERE id_fonte = ?", source(submission));
        assertEquals("Título corrigido pelo curador", row.get("titulo"));
        assertEquals("[\"Autora Corrigida\"]", row.get("autores"));
        assertEquals("https://doi.org/10.0000/corrigido", row.get("url"));
    }

    @Test void semDataPropriaValeOAnoDoArtigo() {
        int submission = load();
        assertEquals(List.of("O1"), keys(query.mapOccurrences(filter(2008, 2008, null, null)), submission));
        assertEquals(List.of("O2"), keys(query.mapOccurrences(filter(2015, 2015, null, null)), submission));
        assertEquals(List.of("O1", "O2"), keys(query.mapOccurrences(filter(2000, 2020, null, null)), submission));
        assertEquals(List.of(), keys(query.mapOccurrences(filter(2016, null, null, null)), submission));
    }
}
