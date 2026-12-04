package com.nca.sistema_miiase_app.service.extraction;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nca.sistema_miiase_app.service.extraction.LocationResolver.Precision;

/** Pipeline v2 line -> rows of ocorrencia_extraida, and where they are placed. Fictitious data. */
class NormalizedExtractionReaderTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static final String LINE = """
            {"id_artigo": "10.0000/teste.1", "arquivo": "teste.pdf",
             "pipeline": {"modelo_extracao": "modelo-a", "modelo_normalizacao": "modelo-b"},
             "fonte": {"titulo": "Artigo de teste", "ano": 2010, "doi": "10.0000/teste.1",
                       "autores": [{"nome": "Autora A"}, "Autor B", "NAO_INFORMADO"]},
             "ocorrencias": [
               {"chave": "O1", "status": "OK", "doenca": "myiasis", "tipo_registro": "AGREGADO",
                "data": {"inicio": "2008-03", "fim": "2008-11", "origem": "TEXTO"},
                "hospedeiro": {"nome_cientifico": "Bos taurus", "condicao": "ANIMAL_PRODUCAO", "sexo": "FEMININO",
                               "idade": {"valor": 2, "unidade": "ANOS", "faixa": "ADULTO"}},
                "requer_revisao": true, "coberto_por": [],
                "contagem": {"quantidade_total": 300, "quantidade_afetada": 45, "unidade": "HOSPEDEIROS",
                             "percentual_texto": "15%"},
                "parasitos": [{"nome_cientifico": "Cochliomyia hominivorax"}, {"nome_cientifico": "Dermatobia hominis"}],
                "locais": [{"origem_local": "INSTITUICAO", "municipio": "Recife", "uf": "PE", "pais": "BR"},
                           {"origem_local": "CASO", "municipio": "Pelotas", "uf": "RS", "pais": "BR",
                            "coordenada": {"tipo": "PONTO", "decimal": {"lat": -31.77, "lon": -52.34}}}],
                "tratamento": "ivermectina", "desfecho": "cura"},
               {"chave": "O2", "status": "REVISAR", "doenca": "miíase",
                "data": {"inicio": "2005", "fim": "2007"},
                "hospedeiro": {"nome_cientifico": "Homo sapiens", "sexo": "X", "idade": {"unidade": "ANOS"}},
                "contagem": {"quantidade_afetada": "dez", "unidade": "LARVAS"},
                "parasitos": [{"nome_cientifico": "NAO_INFORMADO"}],
                "locais": [{"origem_local": "INSTITUICAO", "municipio": "Recife", "uf": "PE", "pais": "BR"}],
                "tratamento": "NAO_INFORMADO"},
               {"chave": "O3", "status": "COBERTO", "contagem": {"quantidade_afetada": 5}, "parasitos": [], "locais": []},
               {"chave": "O4", "status": "NAO_E_OCORRENCIA"},
               {"chave": "O5", "status": "OK", "hospedeiro": {"nome_cientifico": "Canis lupus familiaris", "categoria": "ANIMAL_COMPANHIA"},
                "parasitos": [], "locais": [{"origem_local": "CASO", "nome_local": "Buenos Aires", "pais": "AR"}]},
               {"chave": "O6", "status": "EXCLUIDA_CARGA", "parasitos": [{"nome_cientifico": "Musca domestica"}]},
               {"chave": "O7", "status": "OK", "contagem_principal": false, "contagem": {"quantidade_afetada": 104},
                "hospedeiro": {"idade": {"faixa": "XYZ"}}, "parasitos": [], "locais": []}
             ]}
            """;

    private static NormalizedExtractionReader.Result read() throws Exception {
        return NormalizedExtractionReader.read(JSON.readTree(LINE));
    }

    private static JsonNode node(String json) throws Exception {
        return JSON.readTree(json);
    }

    @Test void reconheceSoOFormatoV2() throws Exception {
        assertTrue(NormalizedExtractionReader.isNormalized(node(LINE)));
        assertFalse(NormalizedExtractionReader.isNormalized(node("{\"id\": \"x\", \"model\": \"m\", \"sumarization\": {}}")));
        assertFalse(NormalizedExtractionReader.isNormalized(node("{\"id_artigo\": \"x\", \"ocorrencias\": {}}")));
        assertFalse(NormalizedExtractionReader.isNormalized(null));
    }

    @Test void leOArtigoSemMarcadoresDoPipeline() throws Exception {
        var article = read().article();
        assertEquals("10.0000/teste.1", article.externalId());
        assertEquals("Artigo de teste", article.title());
        assertEquals(List.of("Autora A", "Autor B"), article.authors());
        assertEquals(2010, article.year());
        assertEquals("modelo-a / modelo-b", article.model());
    }

    @Test void carregaSoOkERevisarEContaOsDemaisStatus() throws Exception {
        var result = read();
        assertEquals(7, result.occurrences());
        assertEquals(Map.of("COBERTO", 1, "NAO_E_OCORRENCIA", 1, "EXCLUIDA_CARGA", 1), result.skippedByStatus());
        // O1 has two parasites (two rows); O2, O5 and O7 one row each.
        assertEquals(List.of("O1", "O1", "O2", "O5", "O7"),
                result.rows().stream().map(NormalizedExtractionReader.Row::key).toList());
        assertEquals("REVISAR", JSON.convertValue(result.rows().get(2).others().get("status_pipeline"), String.class));
    }

    @Test void contagemRepetidaPorAjusteNaoEntraNaSoma() throws Exception {
        var rows = read().rows();
        assertEquals(104, rows.get(4).count().affected());
        assertFalse(rows.get(4).count().main(), "\"contagem_principal\": false set by a load adjustment");
        assertTrue(rows.get(2).count().main());
    }

    @Test void faixaEtariaECamposDeRevisao() throws Exception {
        var rows = read().rows();
        assertEquals("ADULTO", rows.get(0).ageBand());
        assertNull(rows.get(2).ageBand());
        assertNull(rows.get(4).ageBand(), "unknown band is not stored");
        assertEquals(Boolean.TRUE, JSON.convertValue(rows.get(0).others().get("requer_revisao"), Boolean.class));
        assertFalse(rows.get(0).others().containsKey("coberto_por"), "empty list is not kept");
    }

    @Test void umaLinhaPorParasitoSemContarDuasVezes() throws Exception {
        var rows = read().rows();
        var first = rows.get(0);
        var second = rows.get(1);
        assertEquals("Cochliomyia hominivorax", first.parasite());
        assertEquals("Dermatobia hominis", second.parasite());
        assertTrue(first.count().main());
        assertFalse(second.count().main(), "the second parasite repeats the counts but is not summed");
        assertEquals(45, second.count().affected());
        int summed = rows.stream().filter(row -> row.count().main() && row.count().affected() != null)
                .mapToInt(row -> row.count().affected()).sum();
        assertEquals(45, summed);
        assertEquals(new NormalizedExtractionReader.Count("AGREGADO", 300, 45, "HOSPEDEIROS", "15%", true), first.count());
        assertEquals(List.of("Cochliomyia hominivorax", "Dermatobia hominis"),
                JSON.convertValue(first.others().get("parasitos_da_ocorrencia"), List.class));
    }

    @Test void contagemNuncaViraNumeroInventado() throws Exception {
        var count = read().rows().get(2).count();
        assertNull(count.affected(), "\"dez\" is text, not a count");
        assertNull(count.unit(), "LARVAS is not a unit of hosts/episodes");
        assertNull(count.recordType());
    }

    @Test void datasParciaisSemDiaOuMesInventado() throws Exception {
        var rows = read().rows();
        assertEquals("2008-03", rows.get(0).dateStart());
        assertEquals("2008-11", rows.get(0).dateEnd());
        assertEquals("TEXTO", rows.get(0).dateOrigin());
        assertEquals(2008, rows.get(0).year());
        assertNull(rows.get(2).year(), "2005..2007 does not fall in a single year");
        assertEquals("2005", rows.get(2).dateStart());
        assertNull(rows.get(3).dateStart());

        assertEquals(2020, NormalizedExtractionReader.singleYear("2020-01-05", "2020-12"));
        assertEquals(2020, NormalizedExtractionReader.singleYear("2020", null));
        assertNull(NormalizedExtractionReader.singleYear("2020", "2021"));
        assertNull(NormalizedExtractionReader.singleYear(null, "2021"));
    }

    @Test void sexoEIdadeSoComValoresValidos() throws Exception {
        var rows = read().rows();
        assertEquals("FEMININO", rows.get(0).sex());
        assertEquals(0, new BigDecimal("2").compareTo(rows.get(0).ageValue()));
        assertEquals("ANOS", rows.get(0).ageUnit());
        assertNull(rows.get(2).sex(), "\"X\" is not a known sex");
        assertNull(rows.get(2).ageValue(), "a unit without a number says nothing");
        assertNull(rows.get(2).ageUnit());
    }

    @Test void marcadoresNaoInformadoViramNulo() throws Exception {
        var row = read().rows().get(2);
        assertNull(row.parasite());
        assertNull(row.treatment());
        assertEquals("Miíase", row.disease());
        assertEquals("ivermectina", read().rows().get(0).treatment());
        assertEquals("cura", read().rows().get(0).outcome());
    }

    @Test void categoriaExplicitaOuDerivadaDoHospedeiro() throws Exception {
        var rows = read().rows();
        assertEquals("ANIMAL_PRODUCAO", rows.get(0).hostCategory());
        assertEquals("HUMANO", rows.get(2).hostCategory());
        assertEquals("ANIMAL_COMPANHIA", rows.get(3).hostCategory());
        assertEquals("ANIMAL_SELVAGEM", NormalizedExtractionReader.category(node("{\"condicao\": \"VIDA_LIVRE\"}"), "Cerdocyon thous"));
        assertNull(NormalizedExtractionReader.category(node("{}"), "Equus caballus"));
    }

    @Test void localDoCasoAntesDaInstituicao() throws Exception {
        var place = read().rows().get(0).place();
        assertEquals("Pelotas", place.municipality());
        assertEquals("RS", place.state());
        assertEquals("CASO", place.origin());
        assertEquals(0, new BigDecimal("-31.77").compareTo(place.latitude()));
        assertNull(place.note());
    }

    @Test void instituicaoSoQuandoNaoHaLocalDoCaso() throws Exception {
        var place = read().rows().get(2).place();
        assertEquals("Recife", place.municipality());
        assertEquals("INSTITUICAO", place.origin());
        assertNotNull(place.note());
    }

    @Test void paisEstrangeiroNaoEhComparadoAoIbge() throws Exception {
        var place = read().rows().get(3).place();
        assertNull(place.municipality());
        assertNull(place.state());
        assertEquals("AR", place.country());
        assertEquals("Buenos Aires", place.text());
    }

    @Test void coordenadaSoDePontoSemRevisaoPendente() throws Exception {
        var pending = NormalizedExtractionReader.place(node("""
                [{"origem_local": "CASO", "municipio": "Pelotas",
                  "coordenada": {"tipo": "PONTO", "revisao_pendente": true, "decimal": {"lat": -31.7, "lon": -52.3}}}]"""));
        assertNull(pending.latitude());
        var area = NormalizedExtractionReader.place(node("""
                [{"origem_local": "CASO", "coordenada": {"tipo": "AREA", "decimal": {"lat": -31.7, "lon": -52.3}}}]"""));
        assertNull(area.latitude());
        var none = NormalizedExtractionReader.place(node("[]"));
        assertNull(none.municipality());
        assertNull(none.country());
    }

    // Placement: state -> its capital's centroid; only Brazil -> Brasília's centroid; never a random point.
    private static LocationResolver resolver() {
        var states = List.of(
                new LocationResolver.State(43, "RS", "Rio Grande do Sul", new BigDecimal("-30.0"), new BigDecimal("-53.0")),
                new LocationResolver.State(53, "DF", "Distrito Federal", new BigDecimal("-15.8"), new BigDecimal("-47.8")));
        var municipalities = List.of(
                new LocationResolver.Municipality(1, "Porto Alegre", 43, new BigDecimal("-30.03"), new BigDecimal("-51.23")),
                new LocationResolver.Municipality(2, "Pelotas", 43, new BigDecimal("-31.77"), new BigDecimal("-52.34")),
                new LocationResolver.Municipality(3, "Brasília", 53, new BigDecimal("-15.79"), new BigDecimal("-47.88")));
        return new LocationResolver(states, municipalities, Map.of(43, 1, 53, 3), 3);
    }

    @Test void estadoFicaNoCentroideDaCapital() {
        var resolution = resolver().resolve(null, "Rio Grande do Sul", null, null);
        assertEquals(Precision.ESTADO, resolution.precision());
        assertNull(resolution.municipalityId());
        assertEquals(43, resolution.stateId());
        assertEquals(new BigDecimal("-30.03"), resolution.latitude());
        assertEquals(new BigDecimal("-51.23"), resolution.longitude());
    }

    @Test void soOPaisFicaNoCentroideDeBrasilia() {
        var resolution = resolver().country("só o país");
        assertEquals(Precision.PAIS, resolution.precision());
        assertNull(resolution.stateId());
        assertEquals(new BigDecimal("-15.79"), resolution.latitude());
        assertEquals("só o país", resolution.note());
    }

    @Test void municipioUsaOProprioCentroideEDesconhecidoFicaSemLocal() {
        var city = resolver().resolve("pelotas", "rs", null, null);
        assertEquals(Precision.MUNICIPIO, city.precision());
        assertEquals(2, city.municipalityId());
        var unknown = resolver().resolve("Cidade Inexistente", null, null, null);
        assertEquals(Precision.SEM_LOCAL, unknown.precision());
        assertNull(unknown.latitude());
        assertNotNull(unknown.note());
    }
}
