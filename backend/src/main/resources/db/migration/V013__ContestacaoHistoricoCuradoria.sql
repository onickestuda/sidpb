-- Contestação pelo usuário, reabertura pelo curador e histórico enxuto das decisões de curadoria.

-- 1) Contestação: até 3 por submissão. "contestada" marca a submissão de volta na fila até a nova decisão.
ALTER TABLE submissao_artigo
    ADD COLUMN contestation_count INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN contestation_reason VARCHAR(2000),
    ADD COLUMN contested_at TIMESTAMPTZ,
    ADD COLUMN contestada BOOLEAN NOT NULL DEFAULT FALSE,
    ADD CONSTRAINT ck_submissao_contestacoes CHECK (contestation_count BETWEEN 0 AND 3),
    ADD CONSTRAINT ck_submissao_contestada CHECK (
        NOT contestada OR (status = 'PENDING' AND contestation_count > 0 AND contestation_reason IS NOT NULL));

COMMENT ON COLUMN submissao_artigo.contestation_count IS 'Contestações feitas pelo autor (máximo 3).';
COMMENT ON COLUMN submissao_artigo.contestada IS 'Verdadeiro enquanto a contestação aguarda nova decisão na fila.';

-- 2) Histórico: decisões/edições anteriores de curadores, no máximo as 2 mais recentes por submissão.
--    A versão ativa continua em submissao_artigo; a extração da LLM fica em dados_llm/conteudo_bruto (imutáveis).
CREATE TABLE submissao_curadoria_historico (
    id_historico   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    id_submissao   INTEGER NOT NULL REFERENCES submissao_artigo (id_submissao) ON DELETE CASCADE,
    status         VARCHAR(20) NOT NULL,
    dados_curados  JSONB,
    ocorrencias    JSONB NOT NULL DEFAULT '[]'::jsonb,
    rejection_reason VARCHAR(2000),
    id_curador     INTEGER REFERENCES usuario (id_usuario),
    reviewed_at    TIMESTAMPTZ,
    arquivado_em   TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    motivo         VARCHAR(20) NOT NULL,
    CONSTRAINT ck_historico_status CHECK (status IN ('APPROVED', 'REJECTED')),
    CONSTRAINT ck_historico_motivo CHECK (motivo IN ('REABERTURA', 'CONTESTACAO')),
    CONSTRAINT ck_historico_ocorrencias CHECK (jsonb_typeof(ocorrencias) = 'array')
);
CREATE INDEX idx_historico_submissao ON submissao_curadoria_historico (id_submissao, id_historico DESC);

-- Retenção garantida no banco: ao arquivar uma versão, descarta as que passam das 2 mais recentes.
CREATE FUNCTION reter_historico_curadoria() RETURNS TRIGGER
LANGUAGE plpgsql AS $$
BEGIN
    DELETE FROM submissao_curadoria_historico
    WHERE id_submissao = NEW.id_submissao
      AND id_historico NOT IN (
          SELECT id_historico FROM submissao_curadoria_historico
          WHERE id_submissao = NEW.id_submissao ORDER BY id_historico DESC LIMIT 2);
    RETURN NULL;
END;
$$;
CREATE TRIGGER trg_reter_historico_curadoria
    AFTER INSERT ON submissao_curadoria_historico
    FOR EACH ROW EXECUTE FUNCTION reter_historico_curadoria();

-- 3) Extração da LLM fixa: uma vez gravada, nunca é sobrescrita.
CREATE FUNCTION impedir_troca_extracao_llm() RETURNS TRIGGER
LANGUAGE plpgsql AS $$
BEGIN
    IF TG_TABLE_NAME = 'submissao_artigo' THEN
        IF OLD.dados_llm IS NOT NULL AND NEW.dados_llm IS DISTINCT FROM OLD.dados_llm THEN
            RAISE EXCEPTION 'dados_llm é imutável (extração automática preservada)';
        END IF;
    ELSIF OLD.conteudo_bruto IS DISTINCT FROM NEW.conteudo_bruto
       OR (OLD.ocorrencias_llm IS NOT NULL AND NEW.ocorrencias_llm IS DISTINCT FROM OLD.ocorrencias_llm) THEN
        RAISE EXCEPTION 'extração automática é imutável';
    END IF;
    RETURN NEW;
END;
$$;

-- Ocorrências como a LLM as leu: guardadas antes da primeira substituição pelas ocorrências curadas.
ALTER TABLE extracao ADD COLUMN ocorrencias_llm JSONB;
COMMENT ON COLUMN extracao.ocorrencias_llm IS
    'Ocorrências lidas pela LLM, congeladas antes da curadoria substituí-las. NULL = ainda não substituídas (ou registro anterior a V013).';

-- Submissões ainda pendentes têm as ocorrências originais da LLM: congelar agora.
UPDATE extracao e SET ocorrencias_llm = COALESCE((
        SELECT jsonb_agg(to_jsonb(o) - 'id_extracao' ORDER BY o.ordem)
        FROM ocorrencia_extraida o WHERE o.id_extracao = e.id_extracao), '[]'::jsonb)
WHERE e.id_externo NOT LIKE 'curadoria:%'
  AND EXISTS (SELECT 1 FROM submissao_artigo s WHERE s.id_submissao = e.id_submissao AND s.status = 'PENDING');

CREATE TRIGGER trg_submissao_llm_imutavel
    BEFORE UPDATE OF dados_llm ON submissao_artigo
    FOR EACH ROW EXECUTE FUNCTION impedir_troca_extracao_llm();
CREATE TRIGGER trg_extracao_llm_imutavel
    BEFORE UPDATE OF conteudo_bruto, ocorrencias_llm ON extracao
    FOR EACH ROW EXECUTE FUNCTION impedir_troca_extracao_llm();
