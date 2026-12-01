-- Código público da conta: 6 dígitos numéricos, único e imutável (o prefixo ADM-/CUR-/USR-
-- é montado na exibição conforme o perfil atual). Substitui o antigo código hexadecimal, que era
-- derivado do identificador do Keycloak e nunca foi gravado no banco.

CREATE FUNCTION gerar_codigo_publico() RETURNS VARCHAR(6)
LANGUAGE plpgsql VOLATILE AS $$
DECLARE
    candidato VARCHAR(6);
BEGIN
    LOOP
        -- 100000..999999: sem zero à esquerda, para o código nunca ser lido como um número menor.
        candidato := (100000 + floor(random() * 900000))::INTEGER::TEXT;
        EXIT WHEN NOT EXISTS (SELECT 1 FROM usuario WHERE codigo_publico = candidato);
    END LOOP;
    RETURN candidato;
END;
$$;

ALTER TABLE usuario ADD COLUMN codigo_publico VARCHAR(6);

-- Contas já existentes: um código por linha, verificado contra os já atribuídos.
DO $$
DECLARE
    conta RECORD;
BEGIN
    FOR conta IN SELECT id_usuario FROM usuario WHERE codigo_publico IS NULL ORDER BY id_usuario LOOP
        UPDATE usuario SET codigo_publico = gerar_codigo_publico() WHERE id_usuario = conta.id_usuario;
    END LOOP;
END;
$$;

ALTER TABLE usuario
    ALTER COLUMN codigo_publico SET DEFAULT gerar_codigo_publico(),
    ALTER COLUMN codigo_publico SET NOT NULL,
    ADD CONSTRAINT uq_usuario_codigo_publico UNIQUE (codigo_publico),
    ADD CONSTRAINT ck_usuario_codigo_publico CHECK (codigo_publico ~ '^[0-9]{6}$');

-- Imutável: o número acompanha a pessoa mesmo quando o perfil muda.
CREATE FUNCTION impedir_troca_codigo_publico() RETURNS TRIGGER
LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.codigo_publico IS DISTINCT FROM OLD.codigo_publico THEN
        RAISE EXCEPTION 'codigo_publico é imutável';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_usuario_codigo_publico_imutavel
    BEFORE UPDATE OF codigo_publico ON usuario
    FOR EACH ROW EXECUTE FUNCTION impedir_troca_codigo_publico();

COMMENT ON COLUMN usuario.codigo_publico IS
    'Código público numérico (6 dígitos), único e imutável. Exibido como ADM-/CUR-/USR- + código conforme o perfil atual.';
