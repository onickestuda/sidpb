package com.nca.sistema_miiase_app.service.analytics;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nca.sistema_miiase_app.domain.entity.Fonte;
import com.nca.sistema_miiase_app.domain.entity.Local;
import com.nca.sistema_miiase_app.domain.entity.Municipio;
import com.nca.sistema_miiase_app.domain.entity.Ocorrencia;
import com.nca.sistema_miiase_app.domain.repository.OcorrenciaRepository;
import com.nca.sistema_miiase_app.service.extraction.ExtractionQueryService;
import com.nca.sistema_miiase_app.dto.filter.ocorrencia.OcorrenciaFiltroDto;
import com.nca.sistema_miiase_app.dto.response.mapa.MapDataResponseDto;
import com.nca.sistema_miiase_app.dto.response.mapa.MapOccurrenceDto;
import com.nca.sistema_miiase_app.dto.response.mapa.MapPointDto;

@Service
@Transactional(readOnly = true)
public class MapDataService {

    private final OcorrenciaRepository ocorrenciaRepository;
    private final OcorrenciaFiltroNormalizer ocorrenciaFiltroNormalizer;
    private final ExtractionQueryService extracoes;

    public MapDataService(
            OcorrenciaRepository ocorrenciaRepository,
            OcorrenciaFiltroNormalizer ocorrenciaFiltroNormalizer,
            ExtractionQueryService extracoes
    ) {
        this.ocorrenciaRepository = ocorrenciaRepository;
        this.ocorrenciaFiltroNormalizer = ocorrenciaFiltroNormalizer;
        this.extracoes = extracoes;
    }

    public MapDataResponseDto buscarPontosMapa(OcorrenciaFiltroDto filtros) {
        OcorrenciaFiltroNormalizer.FiltroNormalizado filtroNormalizado = ocorrenciaFiltroNormalizer.normalizar(filtros);

        List<MapPointDto> pontos = ocorrenciaRepository.findPontosMapaAgregadosFiltrados(
                        filtroNormalizado.uf(),
                        filtroNormalizado.cidade(),
                        filtroNormalizado.anoInicial(),
                        filtroNormalizado.anoFinal(),
                        filtroNormalizado.categoriaHospedeiro(),
                        filtroNormalizado.doencaId(),
                        filtroNormalizado.vetorId(),
                        filtroNormalizado.parasitaId(),
                        filtroNormalizado.fonteId(),
                        filtroNormalizado.tipoFonte(),
                        filtroNormalizado.sexo()
                ).stream()
                .map(this::toMapPointDto)
                .toList();

        long totalOcorrencias = pontos.stream()
                .map(MapPointDto::getTotalOcorrencias)
                .filter(total -> total != null)
                .mapToLong(Long::longValue)
                .sum();

        return new MapDataResponseDto(totalOcorrencias, pontos);
    }

    /** Curated occurrences (normalized tables) plus LLM-extracted ones (not curated yet, or curated). */
    public List<MapOccurrenceDto> buscarOcorrenciasMapa() {
        return buscarOcorrenciasMapa(null);
    }

    /**
     * Same, with the filters of the map. Every filter applies to every occurrence that has the attribute; one
     * without it is left out while it is filtered. The source of an extracted row is its article (V018).
     */
    public List<MapOccurrenceDto> buscarOcorrenciasMapa(OcorrenciaFiltroDto filtros) {
        OcorrenciaFiltroNormalizer.FiltroNormalizado filtro = ocorrenciaFiltroNormalizer.normalizar(filtros);
        List<MapOccurrenceDto> ocorrencias = new java.util.ArrayList<>(ocorrenciaRepository.findOcorrenciasParaMapa()
                .stream()
                .filter(ocorrencia -> atende(ocorrencia, filtro))
                .map(this::toMapOccurrenceDto)
                .toList());
        ocorrencias.addAll(extracoes.mapOccurrences(new ExtractionQueryService.MapFilter(filtro.uf(), filtro.cidade(),
                filtro.anoInicial(), filtro.anoFinal(), filtro.categoriaHospedeiro(), filtro.sexo(),
                filtro.doencaId(), filtro.parasitaId(), filtro.vetorId(), filtro.fonteId(), filtro.tipoFonte())));
        return ocorrencias;
    }

    /** Same rules as the filtered repository queries, for the occurrences of the map. */
    private boolean atende(Ocorrencia ocorrencia, OcorrenciaFiltroNormalizer.FiltroNormalizado filtro) {
        Local local = ocorrencia.getLocal();
        Municipio municipio = local == null ? null : local.getMunicipio();
        String uf = municipio == null || municipio.getEstado() == null ? null : municipio.getEstado().getSigla();
        Integer ano = anoDaOcorrencia(ocorrencia);
        String categoria = ocorrencia.getHospedeiro() == null || ocorrencia.getHospedeiro().getCategoria() == null
                ? null : ocorrencia.getHospedeiro().getCategoria().getNomeCategoria();
        return (filtro.uf() == null || filtro.uf().equals(uf))
                && (filtro.cidade() == null || municipio != null && filtro.cidade().equalsIgnoreCase(municipio.getNome()))
                && (filtro.anoInicial() == null || ano != null && ano >= filtro.anoInicial())
                && (filtro.anoFinal() == null || ano != null && ano <= filtro.anoFinal())
                && (filtro.categoriaHospedeiro() == null || filtro.categoriaHospedeiro().equals(categoria))
                && (filtro.doencaId() == null || ocorrencia.getDoenca() != null && filtro.doencaId().equals(ocorrencia.getDoenca().getId()))
                && (filtro.vetorId() == null || ocorrencia.getVetor() != null && filtro.vetorId().equals(ocorrencia.getVetor().getId()))
                && (filtro.parasitaId() == null || ocorrencia.getParasito() != null && filtro.parasitaId().equals(ocorrencia.getParasito().getId()))
                && (filtro.sexo() == null || ocorrencia.getSexoHospedeiro() != null && filtro.sexo().equalsIgnoreCase(ocorrencia.getSexoHospedeiro().strip()))
                && (filtro.fonteId() == null && filtro.tipoFonte() == null || ocorrencia.getFontes().stream().filter(Objects::nonNull)
                        .anyMatch(fonte -> (filtro.fonteId() == null || filtro.fonteId().equals(fonte.getId()))
                                && (filtro.tipoFonte() == null || filtro.tipoFonte().equalsIgnoreCase(fonte.getTipoFonte()))));
    }

    /** Date of the occurrence, else the earliest date of its sources: all of them are dates of the occurrence. */
    private static Integer anoDaOcorrencia(Ocorrencia ocorrencia) {
        if (ocorrencia.getData() != null) {
            return ocorrencia.getData().getYear();
        }
        return ocorrencia.getFontes().stream()
                .filter(Objects::nonNull)
                .map(Fonte::getData)
                .filter(Objects::nonNull)
                .min(Comparator.naturalOrder())
                .map(java.time.LocalDate::getYear)
                .orElse(null);
    }

    private MapPointDto toMapPointDto(OcorrenciaRepository.PontoMapaProjection projection) {
        return new MapPointDto(
                projection.getIdLocal(),
                projection.getCidade(),
                projection.getUf(),
                projection.getLatitude(),
                projection.getLongitude(),
                projection.getTotalOcorrencias()
        );
    }

    private MapOccurrenceDto toMapOccurrenceDto(Ocorrencia ocorrencia) {
        MapOccurrenceDto dto = buildMapOccurrenceDto(ocorrencia);
        Local local = ocorrencia.getLocal();
        dto.setPrecisaoLocal(local != null && local.getLatitudeOcorrencia() != null ? "EXATA"
                : dto.getLatitude() != null ? "MUNICIPIO" : "SEM_LOCAL");
        return dto;
    }

    private MapOccurrenceDto buildMapOccurrenceDto(Ocorrencia ocorrencia) {
        Local local = ocorrencia.getLocal();
        Municipio municipio = local == null ? null : local.getMunicipio();

        return new MapOccurrenceDto(
                ocorrencia.getId(),
                local == null ? null : local.getId(),
                municipio == null ? null : municipio.getNome(),
                municipio == null || municipio.getEstado() == null ? null : municipio.getEstado().getSigla(),
                local == null ? null : local.getBairro(),
                getLatitude(local),
                getLongitude(local),
                ocorrencia.getDoenca().getNomeCientifico(),
                ocorrencia.getHospedeiro().getNomeCientifico(),
                ocorrencia.getHospedeiro().getCategoria().getNomeCategoria(),
                ocorrencia.getParasito().getNomeCientifico(),
                ocorrencia.getVetor() == null ? null : ocorrencia.getVetor().getNomeCientifico(),
                ocorrencia.getData(),
                ocorrencia.getDesfecho(),
                ocorrencia.getFontes()
                        .stream()
                        .filter(Objects::nonNull)
                        .sorted(Comparator.comparing(Fonte::getId, Comparator.nullsLast(Integer::compareTo)))
                        .map(this::toFonteDto)
                        .toList()
        );
    }

    private MapOccurrenceDto.FonteDto toFonteDto(Fonte fonte) {
        return new MapOccurrenceDto.FonteDto(
                fonte.getId(),
                fonte.getNomeFonte(),
                fonte.getTipoFonte(),
                Optional.ofNullable(fonte.getAutores()).orElse(List.of()),
                fonte.getTitulo(),
                fonte.getUrl(),
                fonte.getData()
        );
    }

    private BigDecimal getLatitude(Local local) {
        if (local == null) {
            return null;
        }
        if (local.getLatitudeOcorrencia() != null) {
            return local.getLatitudeOcorrencia();
        }
        return local.getMunicipio() == null ? null : local.getMunicipio().getLatitudeMunicipio();
    }

    private BigDecimal getLongitude(Local local) {
        if (local == null) {
            return null;
        }
        if (local.getLongitudeOcorrencia() != null) {
            return local.getLongitudeOcorrencia();
        }
        return local.getMunicipio() == null ? null : local.getMunicipio().getLongitudeMunicipio();
    }
}
