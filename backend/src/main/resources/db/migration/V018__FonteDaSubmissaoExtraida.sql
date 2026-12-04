-- Cada artigo recebido do pipeline de extração passa a ter um registro em "fonte", para que os filtros
-- fonteId e tipoFonte valham também para as ocorrências extraídas. A submissão aponta para a fonte.
-- Submissões enviadas por pessoas não mudam: a aprovação delas não cria fonte (publicação futura).

ALTER TABLE submissao_artigo ADD COLUMN id_fonte INTEGER REFERENCES fonte (id_fonte);
CREATE INDEX idx_submissao_artigo_fonte ON submissao_artigo (id_fonte);
COMMENT ON COLUMN submissao_artigo.id_fonte IS
    'Fonte do artigo (só origem EXTRACAO). O mesmo artigo (mesmo DOI; sem DOI, mesmo título) reaproveita a fonte.';

-- Fonte de um artigo: reaproveita a de mesmo DOI (url) ou, sem DOI, a de mesmo título; senão cria.
-- "data" fica nula: do artigo só se conhece o ano (submissao_artigo.ano), e um dia/mês seria inventado.
CREATE FUNCTION fonte_do_artigo(titulo_artigo TEXT, autores_artigo JSONB, doi TEXT) RETURNS INTEGER LANGUAGE plpgsql AS $$
DECLARE
    endereco TEXT := CASE WHEN NULLIF(btrim(doi), '') IS NULL THEN NULL ELSE 'https://doi.org/' || btrim(doi) END;
    titulo_limpo TEXT := left(NULLIF(btrim(titulo_artigo), ''), 500);
    encontrada INTEGER;
BEGIN
    IF endereco IS NOT NULL THEN
        SELECT id_fonte INTO encontrada FROM fonte WHERE lower(url) = lower(endereco) ORDER BY id_fonte LIMIT 1;
    ELSIF titulo_limpo IS NOT NULL THEN
        SELECT id_fonte INTO encontrada FROM fonte
         WHERE url IS NULL AND lower(titulo) = lower(titulo_limpo) AND lower(tipo_fonte) = 'artigo'
         ORDER BY id_fonte LIMIT 1;
    END IF;
    IF encontrada IS NULL THEN
        INSERT INTO fonte (tipo_fonte, titulo, autores, url)
        VALUES ('artigo', titulo_limpo,
                CASE WHEN jsonb_typeof(autores_artigo) = 'array' THEN autores_artigo ELSE '[]'::jsonb END, endereco)
        RETURNING id_fonte INTO encontrada;
    END IF;
    RETURN encontrada;
END $$;

-- Artigos já carregados (dados curados, se houver; senão os recebidos).
UPDATE submissao_artigo s
   SET id_fonte = fonte_do_artigo(COALESCE(a.artigo ->> 'title', s.titulo), a.artigo -> 'authors', a.artigo ->> 'doi')
  FROM (SELECT id_submissao, COALESCE(dados_curados, dados_usuario) AS artigo FROM submissao_artigo) a
 WHERE a.id_submissao = s.id_submissao AND s.origem = 'EXTRACAO' AND s.id_fonte IS NULL;
