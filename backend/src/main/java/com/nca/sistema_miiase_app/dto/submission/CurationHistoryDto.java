package com.nca.sistema_miiase_app.dto.submission;

import java.time.Instant;
import com.nca.sistema_miiase_app.domain.entity.SubmissaoStatus;

/**
 * A previous curator decision, archived when the submission was reopened by a curator (REABERTURA)
 * or contested by its author (CONTESTACAO). The curator appears only by public code.
 */
public record CurationHistoryDto(Long id, SubmissaoStatus status, ArticleDataDto curatedData, int occurrenceCount,
        String rejectionReason, PersonDto reviewedBy, Instant reviewedAt, Instant archivedAt, String reason) { }
