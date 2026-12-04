-- 1) Contagem das ocorrências extraídas em colunas próprias, sem contar duas vezes.
--    Uma ocorrência com N parasitos vira N linhas (uma por parasito); só a primeira tem
--    contagem_principal = TRUE. Somas de hospedeiros/casos usam WHERE contagem_principal.
ALTER TABLE ocorrencia_extraida
    ADD COLUMN chave_ocorrencia   VARCHAR(20),
    ADD COLUMN tipo_registro      VARCHAR(12),
    ADD COLUMN quantidade_total   INTEGER,
    ADD COLUMN quantidade_afetada INTEGER,
    ADD COLUMN unidade_contagem   VARCHAR(12),
    ADD COLUMN percentual_texto   VARCHAR(300),
    ADD COLUMN contagem_principal BOOLEAN NOT NULL DEFAULT TRUE,
    ADD CONSTRAINT ck_ocorrencia_extraida_tipo_registro CHECK (
        tipo_registro IS NULL OR tipo_registro IN ('INDIVIDUAL', 'AGREGADO')),
    ADD CONSTRAINT ck_ocorrencia_extraida_quantidade_total CHECK (quantidade_total IS NULL OR quantidade_total >= 0),
    ADD CONSTRAINT ck_ocorrencia_extraida_quantidade_afetada CHECK (quantidade_afetada IS NULL OR quantidade_afetada >= 0),
    ADD CONSTRAINT ck_ocorrencia_extraida_unidade_contagem CHECK (
        unidade_contagem IS NULL OR unidade_contagem IN ('HOSPEDEIROS', 'EPISODIOS'));

COMMENT ON COLUMN ocorrencia_extraida.chave_ocorrencia IS
    'Chave da ocorrência no artigo (ex.: O3); as linhas de uma mesma ocorrência (uma por parasito) compartilham a chave dentro da extração.';
COMMENT ON COLUMN ocorrencia_extraida.quantidade_total IS 'Hospedeiros examinados (registro agregado), se informado como número.';
COMMENT ON COLUMN ocorrencia_extraida.quantidade_afetada IS 'Hospedeiros ou episódios afetados, se informado como número (nunca quantidade de larvas).';
COMMENT ON COLUMN ocorrencia_extraida.percentual_texto IS 'Percentual como escrito no artigo; não é convertido em quantidade.';
COMMENT ON COLUMN ocorrencia_extraida.contagem_principal IS
    'TRUE só na primeira linha (primeiro parasito) de cada ocorrência: some quantidades e conte ocorrências com WHERE contagem_principal.';

-- 2) Local só com o país: nova precisão PAIS (ponto na capital federal).
--    ESTADO e PAIS passam a ter ponto no centroide da capital (estadual ou federal);
--    precisao_local continua dizendo qual é a precisão real.
ALTER TABLE ocorrencia_extraida DROP CONSTRAINT ck_ocorrencia_extraida_precisao;
ALTER TABLE ocorrencia_extraida ADD CONSTRAINT ck_ocorrencia_extraida_precisao
    CHECK (precisao_local IN ('EXATA', 'MUNICIPIO', 'ESTADO', 'PAIS', 'SEM_LOCAL'));
COMMENT ON COLUMN ocorrencia_extraida.precisao_local IS
    'EXATA (coordenada informada), MUNICIPIO (centroide do município), ESTADO (centroide da capital do estado), PAIS (centroide de Brasília) ou SEM_LOCAL (sem ponto).';

-- 3) Capitais por UF, pelo nome do município no IBGE. Sem chave estrangeira: as tabelas
--    estado/municipio são preenchidas pelo carregador do IBGE depois das migrations.
CREATE TABLE capital_estado (
    sigla           VARCHAR(2)   PRIMARY KEY,
    municipio       VARCHAR(200) NOT NULL,
    capital_federal BOOLEAN      NOT NULL DEFAULT FALSE
);
CREATE UNIQUE INDEX uq_capital_federal ON capital_estado (capital_federal) WHERE capital_federal;
COMMENT ON TABLE capital_estado IS
    'Capital de cada UF (nome igual ao da tabela municipio). Usada para posicionar ocorrências com precisão ESTADO ou PAIS.';

INSERT INTO capital_estado (sigla, municipio, capital_federal) VALUES
    ('AC', 'Rio Branco', FALSE), ('AL', 'Maceió', FALSE), ('AP', 'Macapá', FALSE), ('AM', 'Manaus', FALSE),
    ('BA', 'Salvador', FALSE), ('CE', 'Fortaleza', FALSE), ('DF', 'Brasília', TRUE), ('ES', 'Vitória', FALSE),
    ('GO', 'Goiânia', FALSE), ('MA', 'São Luís', FALSE), ('MT', 'Cuiabá', FALSE), ('MS', 'Campo Grande', FALSE),
    ('MG', 'Belo Horizonte', FALSE), ('PA', 'Belém', FALSE), ('PB', 'João Pessoa', FALSE), ('PR', 'Curitiba', FALSE),
    ('PE', 'Recife', FALSE), ('PI', 'Teresina', FALSE), ('RJ', 'Rio de Janeiro', FALSE), ('RN', 'Natal', FALSE),
    ('RS', 'Porto Alegre', FALSE), ('RO', 'Porto Velho', FALSE), ('RR', 'Boa Vista', FALSE), ('SC', 'Florianópolis', FALSE),
    ('SP', 'São Paulo', FALSE), ('SE', 'Aracaju', FALSE), ('TO', 'Palmas', FALSE);
