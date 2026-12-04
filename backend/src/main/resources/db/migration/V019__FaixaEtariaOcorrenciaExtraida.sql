-- Faixa etária do hospedeiro (o pipeline informa mesmo quando não há idade em número).
-- Mesmos valores do schema de entrega do pipeline (hospedeiro.idade.faixa).
ALTER TABLE ocorrencia_extraida
    ADD COLUMN faixa_etaria VARCHAR(15),
    ADD CONSTRAINT ck_ocorrencia_extraida_faixa_etaria CHECK (
        faixa_etaria IS NULL OR faixa_etaria IN ('NEONATO', 'JOVEM', 'ADULTO', 'IDOSO', 'NAO_SE_APLICA', 'NAO_INFORMADO'));

COMMENT ON COLUMN ocorrencia_extraida.faixa_etaria IS
    'Faixa etária do hospedeiro: NEONATO, JOVEM, ADULTO, IDOSO, NAO_SE_APLICA ou NAO_INFORMADO; independente de idade_valor/idade_unidade.';
