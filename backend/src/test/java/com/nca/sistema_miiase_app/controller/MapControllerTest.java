package com.nca.sistema_miiase_app.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import com.nca.sistema_miiase_app.dto.filter.ocorrencia.OcorrenciaFiltroDto;
import com.nca.sistema_miiase_app.dto.response.mapa.MapDataResponseDto;
import com.nca.sistema_miiase_app.dto.response.mapa.MapOccurrenceDto;
import com.nca.sistema_miiase_app.dto.response.mapa.MapPointDto;
import com.nca.sistema_miiase_app.service.analytics.MapDataService;

@org.springframework.context.annotation.Import(com.nca.sistema_miiase_app.config.SecurityConfig.class)
@WebMvcTest(MapController.class)
class MapControllerTest {
    @MockitoBean org.springframework.security.oauth2.jwt.JwtDecoder jwtDecoder;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MapDataService mapDataService;

    @Test
    void deveRetornarPontosMapaComTotal() throws Exception {
        MapDataResponseDto payload = new MapDataResponseDto(
                3L,
                List.of(
                        new MapPointDto(10, "Campinas", "SP", new BigDecimal("-22.9056"), new BigDecimal("-47.0608"), 2L),
                        new MapPointDto(20, "Valinhos", "SP", new BigDecimal("-22.9706"), new BigDecimal("-46.9950"), 1L)
                )
        );
        when(mapDataService.buscarPontosMapa(any(OcorrenciaFiltroDto.class))).thenReturn(payload);

        mockMvc.perform(get("/api/mapa/pontos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalOcorrencias").value(3))
                .andExpect(jsonPath("$.pontos[0].idLocal").value(10))
                .andExpect(jsonPath("$.pontos[0].cidade").value("Campinas"));
    }

    @Test
    void deveRepassarFiltrosParaService() throws Exception {
        when(mapDataService.buscarPontosMapa(any(OcorrenciaFiltroDto.class)))
                .thenReturn(new MapDataResponseDto(0L, List.of()));

        mockMvc.perform(get("/api/mapa/pontos")
                        .queryParam("uf", "Maranhao")
                        .queryParam("cidade", "Sao Luis")
                        .queryParam("anoInicial", "2020")
                        .queryParam("anoFinal", "2023"))
                .andExpect(status().isOk());

        ArgumentCaptor<OcorrenciaFiltroDto> captor = ArgumentCaptor.forClass(OcorrenciaFiltroDto.class);
        verify(mapDataService).buscarPontosMapa(captor.capture());
        OcorrenciaFiltroDto filtro = captor.getValue();
        assertEquals("Maranhao", filtro.getUf());
        assertEquals("Sao Luis", filtro.getCidade());
        assertEquals(2020, filtro.getAnoInicial());
        assertEquals(2023, filtro.getAnoFinal());
    }

    @Test
    void deveRetornar400QuandoFiltroInvalido() throws Exception {
        when(mapDataService.buscarPontosMapa(any(OcorrenciaFiltroDto.class)))
                .thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, "Filtro invalido"));

        mockMvc.perform(get("/api/mapa/pontos").queryParam("uf", "Atlantida"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void ocorrenciasMapaRepassaFiltrosDeTempoESexo() throws Exception {
        when(mapDataService.buscarOcorrenciasMapa(any(OcorrenciaFiltroDto.class))).thenReturn(List.of());

        mockMvc.perform(get("/api/mapa/ocorrencias")
                        .queryParam("sexo", "FEMININO")
                        .queryParam("anoInicial", "2005")
                        .queryParam("anoFinal", "2010"))
                .andExpect(status().isOk());

        ArgumentCaptor<OcorrenciaFiltroDto> captor = ArgumentCaptor.forClass(OcorrenciaFiltroDto.class);
        verify(mapDataService).buscarOcorrenciasMapa(captor.capture());
        assertEquals("FEMININO", captor.getValue().getSexo());
        assertEquals(2005, captor.getValue().getAnoInicial());
        assertEquals(2010, captor.getValue().getAnoFinal());
    }

    @Test
    void ocorrenciasMapaComFiltroInvalidoRetorna400ComMensagem() throws Exception {
        when(mapDataService.buscarOcorrenciasMapa(any(OcorrenciaFiltroDto.class)))
                .thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, "Filtro invalido: sexo"));

        mockMvc.perform(get("/api/mapa/ocorrencias").queryParam("sexo", "X"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Filtro invalido: sexo"));
        mockMvc.perform(get("/api/mapa/ocorrencias").queryParam("categoriaHospedeiro", "DRAGAO"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Filtro invalido: categoriaHospedeiro"));
    }

    @Test
    void deveRetornarOcorrenciasMapa() throws Exception {
        MapOccurrenceDto payload = new MapOccurrenceDto(
                1,
                10,
                "Fortaleza",
                "CE",
                "Centro",
                new BigDecimal("-3.7319"),
                new BigDecimal("-38.5267"),
                "Miiase",
                "Homo sapiens",
                "HUMANO",
                "Cochliomyia hominivorax",
                "Cochliomyia hominivorax",
                LocalDate.of(2025, 1, 10),
                "cura clinica",
                List.of(new MapOccurrenceDto.FonteDto(
                        1,
                        "SIDPB_TEST_MIIASE:F001",
                        "artigo",
                        List.of("Equipe Ficticia SIDPB"),
                        "DADO FICTICIO PARA TESTE DE INTEGRACAO DO SIDPB",
                        "https://example.test/sidpb/miiase/f001",
                        LocalDate.of(2025, 1, 1)
                ))
        );
        when(mapDataService.buscarOcorrenciasMapa(any())).thenReturn(List.of(payload));

        mockMvc.perform(get("/api/mapa/ocorrencias"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].idOcorrencia").value(1))
                .andExpect(jsonPath("$[0].latitude").value(-3.7319))
                .andExpect(jsonPath("$[0].longitude").value(-38.5267))
                .andExpect(jsonPath("$[0].doencaNomeCientifico").value("Miiase"))
                .andExpect(jsonPath("$[0].fontes[0].nomeFonte").value("SIDPB_TEST_MIIASE:F001"));
    }
}
