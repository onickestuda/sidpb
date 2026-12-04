package com.nca.sistema_miiase_app.service.analytics;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import com.nca.sistema_miiase_app.dto.filter.ocorrencia.OcorrenciaFiltroDto;

class OcorrenciaFiltroNormalizerTest {

    private final OcorrenciaFiltroNormalizer normalizer = new OcorrenciaFiltroNormalizer();

    private static OcorrenciaFiltroDto comSexo(String sexo) {
        OcorrenciaFiltroDto filtro = new OcorrenciaFiltroDto();
        filtro.setSexo(sexo);
        return filtro;
    }

    @Test
    void sexoAceitaOsValoresDoBancoSemDiferenciarGrafia() {
        assertEquals("FEMININO", normalizer.normalizar(comSexo("feminino")).sexo());
        assertEquals("MASCULINO", normalizer.normalizar(comSexo(" MASCULINO ")).sexo());
        assertEquals("NAO_INFORMADO", normalizer.normalizar(comSexo("não informado")).sexo());
        assertEquals("NAO_SE_APLICA", normalizer.normalizar(comSexo("NAO_SE_APLICA")).sexo());
        assertNull(normalizer.normalizar(comSexo("  ")).sexo());
        assertNull(normalizer.normalizar(null).sexo());
    }

    @Test
    void sexoDesconhecidoEhRecusado() {
        assertThrows(ResponseStatusException.class, () -> normalizer.normalizar(comSexo("M")));
    }

    @Test
    void periodoInvertidoEhRecusado() {
        OcorrenciaFiltroDto filtro = new OcorrenciaFiltroDto();
        filtro.setAnoInicial(2020);
        filtro.setAnoFinal(2010);
        assertThrows(ResponseStatusException.class, () -> normalizer.normalizar(filtro));
    }
}
