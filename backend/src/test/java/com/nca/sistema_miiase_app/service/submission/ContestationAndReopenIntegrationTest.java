package com.nca.sistema_miiase_app.service.submission;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.nca.sistema_miiase_app.domain.entity.SubmissaoStatus;
import com.nca.sistema_miiase_app.domain.repository.UsuarioRepository;
import com.nca.sistema_miiase_app.dto.curation.ApproveRequestDto;
import com.nca.sistema_miiase_app.dto.curation.CuratedOccurrenceDto;
import com.nca.sistema_miiase_app.dto.curation.RejectRequestDto;
import com.nca.sistema_miiase_app.dto.submission.SubmissionDetailDto;
import com.nca.sistema_miiase_app.dto.submission.SubmissionRequestDto;
import com.nca.sistema_miiase_app.service.curation.CurationService;

/** Contestation by the author, explicit reopening by the curator, 2-version history and the fixed LLM extraction. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
@Transactional
class ContestationAndReopenIntegrationTest {
    @Autowired SubmissionService submissions;
    @Autowired CurationService curation;
    @Autowired UsuarioRepository users;
    @Autowired JdbcTemplate jdbc;

    @Test void contestarReprovacaoVoltaParaFilaMarcadaComJustificativaEHistorico() {
        var created = create("Contestável");
        curation.reject(created.id(), new RejectRequestDto(curatorId(), "Faltam evidências."));
        var contested = submissions.contest(created.id(), userId(), "  O artigo traz a tabela 2 com os casos.  ");

        assertEquals(SubmissaoStatus.PENDING, contested.status());
        assertTrue(contested.contested());
        assertEquals(1, contested.contestationCount());
        assertEquals("O artigo traz a tabela 2 com os casos.", contested.contestationReason());
        assertNotNull(contested.contestedAt());
        assertNull(contested.reviewedBy());
        assertNull(contested.rejectionReason());
        assertEquals(1, contested.history().size());
        var archived = contested.history().getFirst();
        assertEquals(SubmissaoStatus.REJECTED, archived.status());
        assertEquals("Faltam evidências.", archived.rejectionReason());
        assertEquals("CONTESTACAO", archived.reason());
        assertNotNull(archived.reviewedBy().code());
        assertNull(archived.reviewedBy().name(), "curador aparece só pelo código");

        var queue = submissions.list(null, SubmissaoStatus.PENDING, "Contestável", null, null, null, null, 0, 10);
        assertTrue(queue.items().getFirst().contested());
        assertEquals(1, queue.items().getFirst().contestationCount());

        // The new decision answers the contestation: no longer marked, counter kept.
        var decided = curation.approve(created.id(), new ApproveRequestDto(curatorId(), FlowData.data("Contestável")));
        assertFalse(decided.contested());
        assertEquals(1, decided.contestationCount());
    }

    @Test void limiteDeTresContestacoes() {
        var created = create("Limite");
        for (int round = 1; round <= SubmissionDetailDto.MAX_CONTESTATIONS; round++) {
            curation.reject(created.id(), new RejectRequestDto(curatorId(), "Reprovada " + round));
            assertEquals(round, submissions.contest(created.id(), userId(), "Justificativa " + round).contestationCount());
        }
        curation.reject(created.id(), new RejectRequestDto(curatorId(), "Reprovada de novo"));
        var blocked = assertThrows(ResponseStatusException.class, () -> submissions.contest(created.id(), userId(), "Quarta"));
        assertEquals(HttpStatus.CONFLICT, blocked.getStatusCode());
        var after = submissions.getForUser(created.id(), userId());
        assertEquals(SubmissaoStatus.REJECTED, after.status());
        assertEquals(3, after.contestationCount());
    }

    @Test void soOAutorContestaESoUmaReprovacaoComJustificativa() {
        var created = create("Regras");
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> submissions.contest(created.id(), userId(), "Ainda pendente")).getStatusCode());
        curation.reject(created.id(), new RejectRequestDto(curatorId(), "Motivo"));
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> submissions.contest(created.id(), userId(), "   ")).getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ResponseStatusException.class,
                () -> submissions.contest(created.id(), curatorId(), "Não sou o autor")).getStatusCode());
        curation.approve(created.id(), new ApproveRequestDto(curatorId(), FlowData.data("Regras")), true);
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> submissions.contest(created.id(), userId(), "Aprovada não se contesta")).getStatusCode());
    }

    @Test void curadorReabreDecisaoEHistoricoGuardaSoAsDuasUltimasComLlmIntacta() {
        var created = create("Reabertura");
        // Simulated LLM reading: dados_llm + one extracted occurrence.
        jdbc.update("UPDATE submissao_artigo SET dados_llm = jsonb_build_object('title','Leitura da LLM') WHERE id_submissao = ?", created.id());
        Integer extraction = jdbc.queryForObject("""
                INSERT INTO extracao (id_submissao, id_externo, qualidade, ocorrencias_lidas, observacao_leitura, conteudo_bruto)
                VALUES (?, ?, 'VALIDA', 1, 'teste', '{"lida":"pela LLM"}') RETURNING id_extracao""", Integer.class, created.id(), "teste:" + created.id());
        jdbc.update("INSERT INTO ocorrencia_extraida (id_extracao, ordem, doenca, precisao_local) VALUES (?, 1, 'Miíase da LLM', 'SEM_LOCAL')", extraction);

        curation.approve(created.id(), new ApproveRequestDto(curatorId(), FlowData.data("Versão 1"), List.of(occurrence("Curada 1"))));
        // A plain decision on a decided submission is still refused (stale queue)...
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> curation.reject(created.id(), new RejectRequestDto(curatorId(), "Engano")), "sem reabertura explícita").getStatusCode());
        // ...but an explicit reopening replaces it and archives the previous one.
        var second = curation.reject(created.id(), new RejectRequestDto(curatorId(), "Cliquei errado antes"), true);
        assertEquals(SubmissaoStatus.REJECTED, second.status());
        assertNull(second.curatedData());
        assertEquals(1, second.history().size());
        assertEquals("REABERTURA", second.history().getFirst().reason());
        assertEquals("Versão 1", second.history().getFirst().curatedData().title());
        assertEquals(1, second.history().getFirst().occurrenceCount());

        curation.approve(created.id(), new ApproveRequestDto(curatorId(), FlowData.data("Versão 3"), List.of(occurrence("Curada 3"))), true);
        var fourth = curation.approve(created.id(), new ApproveRequestDto(curatorId(), FlowData.data("Versão 4"), List.of(occurrence("Curada 4"))), true);

        assertEquals("Versão 4", fourth.curatedData().title());
        assertEquals(2, fourth.history().size(), "no máximo 2 versões anteriores");
        assertEquals("Versão 3", fourth.history().get(0).curatedData().title());
        assertEquals(SubmissaoStatus.REJECTED, fourth.history().get(1).status());
        assertEquals("Cliquei errado antes", fourth.history().get(1).rejectionReason());
        assertEquals(2, jdbc.queryForObject("SELECT count(*) FROM submissao_curadoria_historico WHERE id_submissao = ?", Integer.class, created.id()));

        // The LLM reading never changed: dados_llm, raw content and the occurrences frozen before the first replacement.
        assertEquals("Leitura da LLM", jdbc.queryForObject("SELECT dados_llm->>'title' FROM submissao_artigo WHERE id_submissao = ?", String.class, created.id()));
        assertEquals("{\"lida\":\"pela LLM\"}", jdbc.queryForObject("SELECT conteudo_bruto FROM extracao WHERE id_extracao = ?", String.class, extraction));
        assertEquals("Miíase da LLM", jdbc.queryForObject("SELECT ocorrencias_llm->0->>'doenca' FROM extracao WHERE id_extracao = ?", String.class, extraction));
        assertEquals(1, jdbc.queryForObject("SELECT jsonb_array_length(ocorrencias_llm) FROM extracao WHERE id_extracao = ?", Integer.class, extraction));
        assertThrows(Exception.class, () -> jdbc.update(
                "UPDATE submissao_artigo SET dados_llm = '{}'::jsonb WHERE id_submissao = ?", created.id()), "dados_llm imutável");
    }

    private static CuratedOccurrenceDto occurrence(String disease) {
        return new CuratedOccurrenceDto(null, disease, null, null, null, null, null, null, null, null, null, "SEM_LOCAL", null);
    }
    private SubmissionDetailDto create(String title) {
        return submissions.create(new SubmissionRequestDto(userId(), "https://example.org/" + title.hashCode(), FlowData.data(title)), null);
    }
    private Integer userId() { return users.findByEmail("usuario@sidpb.local").orElseThrow().getId(); }
    private Integer curatorId() { return users.findByEmail("curador@sidpb.local").orElseThrow().getId(); }

    /** Same article data as the submission flow tests. */
    static final class FlowData {
        static com.nca.sistema_miiase_app.dto.submission.ArticleDataDto data(String title) { return SubmissionFlowIntegrationTest.data(title); }
    }
}
