-- Data das ocorrências extraídas com a precisão que o artigo dá: AAAA, AAAA-MM ou AAAA-MM-DD.
-- Um período (início e fim) não vira data única; "ano" continua preenchido só quando o período
-- cabe em um único ano. Colunas opcionais: linhas já existentes não mudam.
ALTER TABLE ocorrencia_extraida
    ADD COLUMN data_inicio VARCHAR(10),
    ADD COLUMN data_fim    VARCHAR(10),
    ADD COLUMN origem_data VARCHAR(20),
    ADD CONSTRAINT ck_ocorrencia_extraida_data_inicio CHECK (
        data_inicio IS NULL OR data_inicio ~ '^[0-9]{4}(-(0[1-9]|1[0-2])(-(0[1-9]|[12][0-9]|3[01]))?)?$'),
    ADD CONSTRAINT ck_ocorrencia_extraida_data_fim CHECK (
        data_fim IS NULL OR data_fim ~ '^[0-9]{4}(-(0[1-9]|1[0-2])(-(0[1-9]|[12][0-9]|3[01]))?)?$'),
    ADD CONSTRAINT ck_ocorrencia_extraida_origem_data CHECK (
        origem_data IS NULL OR origem_data IN ('DATA_EVENTO', 'PERIODO_ESTUDO', 'NAO_INFORMADA'));

COMMENT ON COLUMN ocorrencia_extraida.data_inicio IS
    'Início do evento ou do período: AAAA, AAAA-MM ou AAAA-MM-DD, só com os componentes informados.';
COMMENT ON COLUMN ocorrencia_extraida.data_fim IS
    'Fim do período (igual ao início para uma data única), no mesmo formato parcial.';
COMMENT ON COLUMN ocorrencia_extraida.origem_data IS
    'DATA_EVENTO (data do caso), PERIODO_ESTUDO (período do estudo) ou NAO_INFORMADA.';
