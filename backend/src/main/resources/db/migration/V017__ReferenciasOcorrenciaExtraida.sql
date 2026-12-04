-- Liga as ocorrências extraídas às tabelas de referência (doenca, parasito, vetor) para que os
-- filtros por id (doencaId, parasitaId, vetorId) valham também para elas.
-- O nome continua nas colunas de texto; o id é derivado dele por gatilho em toda gravação
-- (carga, curadoria e o que vier depois), então nunca fica fora de sincronia com o nome.

ALTER TABLE ocorrencia_extraida
    ADD COLUMN id_doenca   INTEGER REFERENCES doenca (id_doenca),
    ADD COLUMN id_parasito INTEGER REFERENCES parasito (id_parasito),
    ADD COLUMN id_vetor    INTEGER REFERENCES vetor (id_vetor);

CREATE INDEX idx_ocorrencia_extraida_doenca   ON ocorrencia_extraida (id_doenca);
CREATE INDEX idx_ocorrencia_extraida_parasito ON ocorrencia_extraida (id_parasito);
CREATE INDEX idx_ocorrencia_extraida_vetor    ON ocorrencia_extraida (id_vetor);

COMMENT ON COLUMN ocorrencia_extraida.id_doenca IS
    'Doença da tabela de referência com o mesmo nome (ou sinônimo) de "doenca"; preenchido pelo gatilho trg_ocorrencia_extraida_referencias.';
COMMENT ON COLUMN ocorrencia_extraida.id_parasito IS
    'Parasito da tabela de referência com o mesmo nome de "parasito"; preenchido pelo gatilho.';
COMMENT ON COLUMN ocorrencia_extraida.id_vetor IS
    'Vetor da tabela de referência com o mesmo nome (ou sinônimo) de "vetor"; preenchido pelo gatilho.';

-- Id da doença com esse nome ou sinônimo (sem diferenciar maiúsculas); cria a linha se não existir.
-- Nome vazio ou maior que a coluna de referência (200) fica sem vínculo.
CREATE FUNCTION referencia_doenca(nome TEXT) RETURNS INTEGER LANGUAGE plpgsql AS $$
DECLARE
    valor TEXT := btrim(nome);
    encontrado INTEGER;
BEGIN
    IF valor IS NULL OR valor = '' OR length(valor) > 200 THEN RETURN NULL; END IF;
    SELECT id_doenca INTO encontrado FROM doenca
     WHERE lower(nome_cientifico) = lower(valor)
        OR EXISTS (SELECT 1 FROM jsonb_array_elements_text(sinonimos) s WHERE lower(s) = lower(valor))
     ORDER BY (lower(nome_cientifico) = lower(valor)) DESC, id_doenca
     LIMIT 1;
    IF encontrado IS NULL THEN
        INSERT INTO doenca (nome_cientifico) VALUES (valor) ON CONFLICT (nome_cientifico) DO NOTHING
        RETURNING id_doenca INTO encontrado;
        IF encontrado IS NULL THEN
            SELECT id_doenca INTO encontrado FROM doenca WHERE nome_cientifico = valor;
        END IF;
    END IF;
    RETURN encontrado;
END $$;

CREATE FUNCTION referencia_parasito(nome TEXT) RETURNS INTEGER LANGUAGE plpgsql AS $$
DECLARE
    valor TEXT := btrim(nome);
    encontrado INTEGER;
BEGIN
    IF valor IS NULL OR valor = '' OR length(valor) > 200 THEN RETURN NULL; END IF;
    SELECT id_parasito INTO encontrado FROM parasito WHERE lower(nome_cientifico) = lower(valor) ORDER BY id_parasito LIMIT 1;
    IF encontrado IS NULL THEN
        INSERT INTO parasito (nome_cientifico) VALUES (valor) ON CONFLICT (nome_cientifico) DO NOTHING
        RETURNING id_parasito INTO encontrado;
        IF encontrado IS NULL THEN
            SELECT id_parasito INTO encontrado FROM parasito WHERE nome_cientifico = valor;
        END IF;
    END IF;
    RETURN encontrado;
END $$;

CREATE FUNCTION referencia_vetor(nome TEXT) RETURNS INTEGER LANGUAGE plpgsql AS $$
DECLARE
    valor TEXT := btrim(nome);
    encontrado INTEGER;
BEGIN
    IF valor IS NULL OR valor = '' OR length(valor) > 200 THEN RETURN NULL; END IF;
    SELECT id_vetor INTO encontrado FROM vetor
     WHERE lower(nome_cientifico) = lower(valor)
        OR EXISTS (SELECT 1 FROM jsonb_array_elements_text(sinonimos) s WHERE lower(s) = lower(valor))
     ORDER BY (lower(nome_cientifico) = lower(valor)) DESC, id_vetor
     LIMIT 1;
    IF encontrado IS NULL THEN
        INSERT INTO vetor (nome_cientifico) VALUES (valor) ON CONFLICT (nome_cientifico) DO NOTHING
        RETURNING id_vetor INTO encontrado;
        IF encontrado IS NULL THEN
            SELECT id_vetor INTO encontrado FROM vetor WHERE nome_cientifico = valor;
        END IF;
    END IF;
    RETURN encontrado;
END $$;

CREATE FUNCTION vincular_referencias_ocorrencia_extraida() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    NEW.id_doenca := referencia_doenca(NEW.doenca);
    NEW.id_parasito := referencia_parasito(NEW.parasito);
    NEW.id_vetor := referencia_vetor(NEW.vetor);
    RETURN NEW;
END $$;

CREATE TRIGGER trg_ocorrencia_extraida_referencias
    BEFORE INSERT OR UPDATE OF doenca, parasito, vetor ON ocorrencia_extraida
    FOR EACH ROW EXECUTE FUNCTION vincular_referencias_ocorrencia_extraida();

-- Linhas já carregadas: o UPDATE dispara o gatilho.
UPDATE ocorrencia_extraida SET doenca = doenca, parasito = parasito, vetor = vetor;
