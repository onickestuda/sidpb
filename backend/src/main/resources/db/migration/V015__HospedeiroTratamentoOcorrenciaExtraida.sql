-- Sexo e idade do hospedeiro, tratamento e desfecho das ocorrências extraídas em colunas próprias
-- (antes só dentro de "outros"), para filtro e exibição. Colunas opcionais: linhas existentes não mudam.
-- O texto original (ex.: em inglês) continua em "outros" quando foi traduzido.
ALTER TABLE ocorrencia_extraida
    ADD COLUMN sexo_hospedeiro VARCHAR(15),
    ADD COLUMN idade_valor     NUMERIC(6,2),
    ADD COLUMN idade_unidade   VARCHAR(10),
    ADD COLUMN tratamento      TEXT,
    ADD COLUMN desfecho        TEXT,
    ADD CONSTRAINT ck_ocorrencia_extraida_sexo CHECK (
        sexo_hospedeiro IS NULL OR sexo_hospedeiro IN ('MASCULINO', 'FEMININO', 'NAO_INFORMADO', 'NAO_SE_APLICA')),
    ADD CONSTRAINT ck_ocorrencia_extraida_idade_valor CHECK (idade_valor IS NULL OR idade_valor BETWEEN 0 AND 150),
    ADD CONSTRAINT ck_ocorrencia_extraida_idade_unidade CHECK (
        idade_unidade IS NULL OR idade_unidade IN ('DIAS', 'SEMANAS', 'MESES', 'ANOS')),
    ADD CONSTRAINT ck_ocorrencia_extraida_idade_par CHECK ((idade_valor IS NULL) = (idade_unidade IS NULL));

CREATE INDEX idx_ocorrencia_extraida_sexo ON ocorrencia_extraida (sexo_hospedeiro);

COMMENT ON COLUMN ocorrencia_extraida.sexo_hospedeiro IS
    'MASCULINO, FEMININO, NAO_INFORMADO (o artigo não diz) ou NAO_SE_APLICA (registro agregado).';
COMMENT ON COLUMN ocorrencia_extraida.idade_valor IS 'Idade informada no artigo; NULL se ausente. Sempre com idade_unidade.';
COMMENT ON COLUMN ocorrencia_extraida.tratamento IS 'Tratamentos em português, separados por "; ".';
COMMENT ON COLUMN ocorrencia_extraida.desfecho IS 'Desfecho em português.';
