package com.nca.sistema_miiase_app.dto.curation;

import java.math.BigDecimal;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * One occurrence confirmed by the curator. sourceId points to the extracted occurrence it came from
 * (to keep its evidence quotes); null when the curator added it from scratch. Host sex/age, treatment and
 * outcome are optional: when not sent (null), the values of the source occurrence are kept.
 */
public record CuratedOccurrenceDto(
        Integer sourceId,
        @Size(max = 300) String disease,
        @Size(max = 300) String parasite,
        @Size(max = 300) String vector,
        @Size(max = 300) String host,
        @Size(max = 100) String hostCategory,
        @Size(max = 300) String municipality,
        @Size(max = 100) String state,
        @DecimalMin("-90") @DecimalMax("90") BigDecimal latitude,
        @DecimalMin("-180") @DecimalMax("180") BigDecimal longitude,
        @Min(1500) @Max(2100) Integer year,
        @NotBlank @Pattern(regexp = "EXATA|MUNICIPIO|ESTADO|PAIS|SEM_LOCAL") String locationSeal,
        @Size(max = 4000) String notes,
        @Pattern(regexp = "MASCULINO|FEMININO|NAO_INFORMADO|NAO_SE_APLICA") String hostSex,
        @DecimalMin("0") @DecimalMax("150") BigDecimal hostAgeValue,
        @Pattern(regexp = "DIAS|SEMANAS|MESES|ANOS") String hostAgeUnit,
        @Size(max = 4000) String treatment,
        @Size(max = 4000) String outcome,
        @Pattern(regexp = "NEONATO|JOVEM|ADULTO|IDOSO|NAO_SE_APLICA|NAO_INFORMADO") String hostAgeBand
) {
    /** Form without the age band (it is then kept from the source occurrence). */
    public CuratedOccurrenceDto(Integer sourceId, String disease, String parasite, String vector, String host,
                                String hostCategory, String municipality, String state, BigDecimal latitude,
                                BigDecimal longitude, Integer year, String locationSeal, String notes, String hostSex,
                                BigDecimal hostAgeValue, String hostAgeUnit, String treatment, String outcome) {
        this(sourceId, disease, parasite, vector, host, hostCategory, municipality, state, latitude, longitude, year,
                locationSeal, notes, hostSex, hostAgeValue, hostAgeUnit, treatment, outcome, null);
    }

    /** Form without the host/treatment fields (they are then kept from the source occurrence). */
    public CuratedOccurrenceDto(Integer sourceId, String disease, String parasite, String vector, String host,
                                String hostCategory, String municipality, String state, BigDecimal latitude,
                                BigDecimal longitude, Integer year, String locationSeal, String notes) {
        this(sourceId, disease, parasite, vector, host, hostCategory, municipality, state, latitude, longitude, year,
                locationSeal, notes, null, null, null, null, null, null);
    }
}
