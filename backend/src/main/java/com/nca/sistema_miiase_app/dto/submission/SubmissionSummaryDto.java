package com.nca.sistema_miiase_app.dto.submission;

import java.time.Instant;
import com.nca.sistema_miiase_app.domain.entity.SubmissaoStatus;

public record SubmissionSummaryDto(
        Integer id, String title, String originalLink, SubmissaoStatus status,
        Instant createdAt, PersonDto submittedBy, PersonDto reviewedBy, Instant reviewedAt,
        /** USUARIO (sent on the site) or EXTRACAO (automatic extraction). */
        String origin,
        /** Contestations used (max 3) and whether the submission is back in the queue because of one. */
        int contestationCount, boolean contested
) {
    public SubmissionSummaryDto(Integer id, String title, String originalLink, SubmissaoStatus status,
            Instant createdAt, PersonDto submittedBy, PersonDto reviewedBy, Instant reviewedAt) {
        this(id, title, originalLink, status, createdAt, submittedBy, reviewedBy, reviewedAt, null, 0, false);
    }
}
