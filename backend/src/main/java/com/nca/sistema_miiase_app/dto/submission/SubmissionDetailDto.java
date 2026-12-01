package com.nca.sistema_miiase_app.dto.submission;

import java.time.Instant;
import java.util.List;
import com.nca.sistema_miiase_app.domain.entity.ExtractionStatus;
import com.nca.sistema_miiase_app.domain.entity.SubmissaoStatus;

/**
 * contestationCount: contestations used (max 3); contested: waiting for a new decision after a contestation;
 * history: the previous curator decisions/edits (at most 2, newest first). The LLM extraction is llmData (fixed).
 */
public record SubmissionDetailDto(
        Integer id, String title, String originalLink, String pdfName, Long pdfSize,
        SubmissaoStatus status, Instant createdAt, Instant updatedAt,
        PersonDto submittedBy, ArticleDataDto userData, ArticleDataDto llmData,
        ExtractionStatus extractionStatus, Instant extractedAt, String extractionModel, boolean extractionMock,
        ArticleDataDto curatedData, PersonDto reviewedBy, Instant reviewedAt, String rejectionReason,
        String origin, int contestationCount, boolean contested, String contestationReason, Instant contestedAt,
        List<CurationHistoryDto> history
) {
    public static final int MAX_CONTESTATIONS = 3;

    public SubmissionDetailDto(Integer id, String title, String originalLink, String pdfName, Long pdfSize,
            SubmissaoStatus status, Instant createdAt, Instant updatedAt,
            PersonDto submittedBy, ArticleDataDto userData, ArticleDataDto llmData,
            ExtractionStatus extractionStatus, Instant extractedAt, String extractionModel, boolean extractionMock,
            ArticleDataDto curatedData, PersonDto reviewedBy, Instant reviewedAt, String rejectionReason, String origin) {
        this(id, title, originalLink, pdfName, pdfSize, status, createdAt, updatedAt, submittedBy, userData, llmData,
                extractionStatus, extractedAt, extractionModel, extractionMock, curatedData, reviewedBy, reviewedAt,
                rejectionReason, origin, 0, false, null, null, List.of());
    }
}
