package com.nca.sistema_miiase_app.service.curation;

import java.time.Instant;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.nca.sistema_miiase_app.domain.entity.SubmissaoArtigo;
import com.nca.sistema_miiase_app.domain.entity.SubmissaoStatus;
import com.nca.sistema_miiase_app.domain.repository.SubmissaoArtigoRepository;
import com.nca.sistema_miiase_app.dto.curation.ApproveRequestDto;
import com.nca.sistema_miiase_app.dto.curation.RejectRequestDto;
import com.nca.sistema_miiase_app.dto.submission.SubmissionDetailDto;
import com.nca.sistema_miiase_app.service.submission.SubmissionService;

@Service
@Transactional
public class CurationService {
    private final SubmissionService submissions;
    private final SubmissaoArtigoRepository repository;
    private final JdbcTemplate jdbc;
    private final com.nca.sistema_miiase_app.service.extraction.ExtractionIngestionService extractions;
    private final CurationHistoryService history;

    public CurationService(SubmissionService submissions, SubmissaoArtigoRepository repository, JdbcTemplate jdbc,
                           com.nca.sistema_miiase_app.service.extraction.ExtractionIngestionService extractions,
                           CurationHistoryService history) {
        this.history = history;
        this.submissions = submissions;
        this.repository = repository;
        this.jdbc = jdbc;
        this.extractions = extractions;
    }

    // Occurrences extracted by the LLM follow the decision on their submission:
    // approved -> CURADA (stays on the map as confirmed), rejected -> REPROVADA (leaves the map).
    private void syncExtractedOccurrences(Integer submissionId, String status) {
        jdbc.update("""
                UPDATE ocorrencia_extraida SET status_curadoria = ?
                WHERE id_extracao IN (SELECT id_extracao FROM extracao WHERE id_submissao = ?)""", status, submissionId);
    }

    public SubmissionDetailDto approve(Integer id, ApproveRequestDto request) { return approve(id, request, false); }
    public SubmissionDetailDto reject(Integer id, RejectRequestDto request) { return reject(id, request, false); }

    /** reopen: the curator explicitly edits an already decided submission; the previous decision goes to the history. */
    public SubmissionDetailDto approve(Integer id, ApproveRequestDto request, boolean reopen) {
        SubmissionService.validateCoordinates(request.curatedData());
        SubmissaoArtigo submission = decidable(id, request.curatorId(), reopen);
        submission.setStatus(SubmissaoStatus.APPROVED);
        submission.setRejectionReason(null);
        submission.setDadosCurados(request.curatedData());
        // Não inserir em fonte/ocorrencia; manter snapshot final para publicação futura.
        var saved = repository.saveAndFlush(submission);
        extractions.updateSource(saved.getId(), request.curatedData()); // only extracted articles have a source
        if (request.occurrences() != null) extractions.replaceWithCurated(saved.getId(), request.occurrences());
        else syncExtractedOccurrences(saved.getId(), "CURADA");
        return submissions.detail(saved);
    }

    public SubmissionDetailDto reject(Integer id, RejectRequestDto request, boolean reopen) {
        if (request.reason() == null || request.reason().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe o motivo da reprovação.");
        }
        SubmissaoArtigo submission = decidable(id, request.curatorId(), reopen);
        submission.setStatus(SubmissaoStatus.REJECTED);
        submission.setDadosCurados(null);
        submission.setRejectionReason(request.reason().strip());
        var saved = repository.saveAndFlush(submission);
        syncExtractedOccurrences(saved.getId(), "REPROVADA");
        return submissions.detail(saved);
    }

    private SubmissaoArtigo decidable(Integer id, Integer curatorId, boolean reopen) {
        SubmissaoArtigo submission = submissions.find(id);
        // Self-review is allowed: /api/curation already requires CURATOR (ADMIN inherits it).
        // The decision is stamped with the curator (name + public code) and flagged as self-review in the UI.
        if (submission.getStatus() != SubmissaoStatus.PENDING) {
            // A plain decision on a decided submission is a stale queue (409). Reopening is explicit:
            // archive the current decision (the database keeps the 2 latest) and replace it.
            if (!reopen) throw new ResponseStatusException(HttpStatus.CONFLICT, "Esta submissão já recebeu uma decisão. Atualize a fila.");
            history.archive(submission.getId(), CurationHistoryService.REOPENED);
        }
        // A new decision answers the contestation (the counter and the last justification are kept).
        submission.setContestada(false);
        submission.setCurador(submissions.findActor(curatorId));
        submission.setReviewedAt(Instant.now());
        return submission;
    }
}
