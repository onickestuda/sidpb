package com.nca.sistema_miiase_app.service.curation;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nca.sistema_miiase_app.domain.entity.SubmissaoStatus;
import com.nca.sistema_miiase_app.domain.entity.UsuarioRole;
import com.nca.sistema_miiase_app.dto.submission.ArticleDataDto;
import com.nca.sistema_miiase_app.dto.submission.CurationHistoryDto;
import com.nca.sistema_miiase_app.dto.submission.PersonDto;

/**
 * Previous curator decisions of a submission. Archiving copies the decision as it is stored right now
 * (decision fields + the occurrences that decision left in ocorrencia_extraida); the database keeps only
 * the 2 most recent archived versions (trigger in V013). The LLM extraction is never part of this flow.
 */
@Service
public class CurationHistoryService {
    public static final String REOPENED = "REABERTURA";
    public static final String CONTESTED = "CONTESTACAO";
    public static final int KEPT_VERSIONS = 2;

    private static final ObjectMapper JSON = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    private final JdbcTemplate jdbc;

    public CurationHistoryService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    /** Archives the persisted decision of a decided submission. Call before changing the entity. */
    public void archive(Integer submissionId, String reason) {
        jdbc.update("""
                INSERT INTO submissao_curadoria_historico
                    (id_submissao, status, dados_curados, ocorrencias, rejection_reason, id_curador, reviewed_at, motivo)
                SELECT s.id_submissao, s.status, s.dados_curados,
                       COALESCE((SELECT jsonb_agg(to_jsonb(o) - 'id_extracao' ORDER BY o.ordem)
                                 FROM ocorrencia_extraida o JOIN extracao e ON e.id_extracao = o.id_extracao
                                 WHERE e.id_submissao = s.id_submissao), '[]'::jsonb),
                       s.rejection_reason, s.id_curador, s.reviewed_at, ?
                FROM submissao_artigo s
                WHERE s.id_submissao = ? AND s.status IN ('APPROVED', 'REJECTED')""", reason, submissionId);
    }

    public List<CurationHistoryDto> list(Integer submissionId) {
        return jdbc.query("""
                SELECT h.id_historico, h.status, h.dados_curados::text AS dados, jsonb_array_length(h.ocorrencias) AS total,
                       h.rejection_reason, h.reviewed_at, h.arquivado_em, h.motivo,
                       u.id_usuario, u.codigo_publico, u.role
                FROM submissao_curadoria_historico h LEFT JOIN usuario u ON u.id_usuario = h.id_curador
                WHERE h.id_submissao = ? ORDER BY h.id_historico DESC LIMIT ?""",
                (rs, n) -> {
                    Integer curatorId = (Integer) rs.getObject("id_usuario");
                    String role = rs.getString("role");
                    PersonDto curator = curatorId == null ? null
                            : new PersonDto(curatorId, null, rs.getString("codigo_publico"), role == null ? null : UsuarioRole.valueOf(role));
                    var reviewed = rs.getTimestamp("reviewed_at");
                    return new CurationHistoryDto(rs.getLong("id_historico"), SubmissaoStatus.valueOf(rs.getString("status")),
                            article(rs.getString("dados")), rs.getInt("total"), rs.getString("rejection_reason"), curator,
                            reviewed == null ? null : reviewed.toInstant(), rs.getTimestamp("arquivado_em").toInstant(),
                            rs.getString("motivo"));
                }, submissionId, KEPT_VERSIONS);
    }

    private static ArticleDataDto article(String json) {
        if (json == null) return null;
        try { return JSON.readValue(json, ArticleDataDto.class); }
        catch (Exception unreadable) { return null; }
    }
}
