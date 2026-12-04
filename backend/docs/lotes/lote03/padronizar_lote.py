"""Padroniza um lote do pipeline (formato v2) antes da carga no backend.

Uso:
    python padronizar_lote.py <lote.jsonl> <ajustes.json> <saida.jsonl> <revisao.csv>

Carrega só as ocorrências OK e REVISAR; artigo sem nenhuma delas não vai ao banco.
Aplica o arquivo de ajustes (nomes padronizados, categorias de hospedeiro, anos, títulos e autores
corrigidos, datas sem respaldo no texto, contagens erradas ou repetidas, exclusões) e registra cada mudança em
"ajustes_carga". O lote original não é alterado.
O CSV tem uma linha por ocorrência e parasito, com o que vai (ou não) para o banco.
"""
import copy
import csv
import json
import sys

CARREGADOS = {"OK", "REVISAR"}  # mesmos status que o backend carrega (NormalizedExtractionReader.LOADED_STATUSES)
# Condições de que o backend deriva a categoria quando ela não vem explícita (NormalizedExtractionReader.category).
CONDICAO_CATEGORIA = {"ANIMAL_PRODUCAO": "ANIMAL_PRODUCAO", "VIDA_LIVRE": "ANIMAL_SELVAGEM", "COM_TUTOR": "ANIMAL_COMPANHIA"}


def anotar(obj, mudanca):
    obj.setdefault("ajustes_carga", []).append(mudanca)


def dividir(id_artigo, artigo, ocorrencias, usados):
    """Troca uma ocorrência agregada de várias espécies por uma por espécie, com os números do próprio texto.

    Cada parte é cópia da original com chave, hospedeiro, contagem e parasitos do ajuste; o resto
    (data, locais, evidências) fica igual. A troca fica registrada em "ajustes_carga" de cada parte.
    """
    novas = []
    for oc in artigo["ocorrencias"]:
        chave = f"{id_artigo}#{oc['chave']}"
        partes = ocorrencias.get(chave, {}).get("dividir")
        if not partes:
            novas.append(oc)
            continue
        usados.add(chave)
        for parte in partes:
            nova = copy.deepcopy(oc)
            nova["chave"] = parte["chave"]
            nova["hospedeiro"].update(parte["hospedeiro"])
            nova["contagem"] = parte["contagem"]
            nova["parasitos"] = parte["parasitos"]
            anotar(nova, {"campo": "divisao", "antes": oc["chave"], "depois": parte["chave"],
                          "motivo": ocorrencias[chave]["motivo"]})
            novas.append(nova)
    artigo["ocorrencias"] = novas


def local_escolhido(locais):
    """Mesma escolha do backend: CASO com município, senão com UF, senão o primeiro; sem CASO, a instituição."""
    casos = [l for l in locais if l.get("origem_local") != "INSTITUICAO"]
    candidatos = casos or [l for l in locais if l.get("origem_local") == "INSTITUICAO"]
    if not candidatos:
        return {}
    def tem(l, k):
        return l.get(k) not in (None, "", "NAO_INFORMADO")
    return next((l for l in candidatos if tem(l, "municipio")),
                next((l for l in candidatos if tem(l, "uf")), candidatos[0]))


def main(entrada, ajustes_path, saida, revisao):
    ajustes = json.load(open(ajustes_path, encoding="utf-8"))
    parasitos, hospedeiros = ajustes["parasitos"], ajustes["hospedeiros"]
    categorias, artigos, ocorrencias = ajustes["categorias"], ajustes["artigos"], ajustes["ocorrencias"]
    textos = ajustes.get("textos", {})
    usados, avisos, linhas_csv, sem_traducao, sem_ocorrencias = set(), [], [], set(), []

    with open(entrada, encoding="utf-8") as f_in, open(saida, "w", encoding="utf-8", newline="\n") as f_out:
        for linha in f_in:
            if not linha.strip():
                continue
            artigo = json.loads(linha)
            id_artigo = artigo["id_artigo"]
            fonte = artigo["fonte"]

            ajuste_artigo = artigos.get(id_artigo)
            if ajuste_artigo:
                usados.add(id_artigo)
                for campo in ("ano", "titulo", "autores"):
                    if campo in ajuste_artigo:
                        anotar(fonte, {"campo": campo, "antes": fonte.get(campo), "depois": ajuste_artigo[campo],
                                       "motivo": ajuste_artigo["motivo"]})
                        fonte[campo] = ajuste_artigo[campo]

            dividir(id_artigo, artigo, ocorrencias, usados)
            for oc in artigo["ocorrencias"]:
                chave = f"{id_artigo}#{oc['chave']}"
                oc["doenca"] = ajustes["doenca"]

                ajuste_oc = ocorrencias.get(chave)
                if ajuste_oc:
                    usados.add(chave)
                    if "status" in ajuste_oc:
                        anotar(oc, {"campo": "status", "antes": oc["status"], "depois": ajuste_oc["status"],
                                    "motivo": ajuste_oc["motivo"]})
                        oc["status"] = ajuste_oc["status"]
                    if "data" in ajuste_oc:
                        anotar(oc, {"campo": "data", "antes": oc["data"], "depois": ajuste_oc["data"],
                                    "motivo": ajuste_oc["motivo"]})
                        oc["data"] = ajuste_oc["data"]
                    if "contagem" in ajuste_oc:
                        anotar(oc, {"campo": "contagem", "antes": oc.get("contagem"), "depois": ajuste_oc["contagem"],
                                    "motivo": ajuste_oc["motivo"]})
                        oc["contagem"] = ajuste_oc["contagem"]
                    if "contagem_principal" in ajuste_oc:
                        anotar(oc, {"campo": "contagem_principal", "antes": oc.get("contagem_principal", True),
                                    "depois": ajuste_oc["contagem_principal"], "motivo": ajuste_oc["motivo"]})
                        oc["contagem_principal"] = ajuste_oc["contagem_principal"]
                    for campo, valor in ajuste_oc.get("hospedeiro", {}).items():
                        anotar(oc, {"campo": f"hospedeiro.{campo}", "antes": oc["hospedeiro"].get(campo), "depois": valor,
                                    "motivo": ajuste_oc["motivo"]})
                        oc["hospedeiro"][campo] = valor

                for campo in ("tratamento", "desfecho"):
                    traducao = textos.get(campo, {}).get(oc.get(campo))
                    if traducao:
                        oc[f"{campo}_original"] = oc[campo]
                        oc[campo] = traducao
                        anotar(oc, {"campo": campo, "antes": oc[f"{campo}_original"], "depois": traducao,
                                    "motivo": "Tradução para o português."})
                    elif oc.get(campo) and oc["status"] in CARREGADOS:
                        sem_traducao.add(oc[campo])

                for p in oc["parasitos"]:
                    novo = parasitos.get(p["nome_cientifico"])
                    if novo and novo["nome"] != p["nome_cientifico"]:
                        p["nome_original"] = p["nome_cientifico"]
                        p["nome_cientifico"] = novo["nome"]
                        anotar(oc, {"campo": "parasito", "antes": p["nome_original"], "depois": novo["nome"],
                                    "motivo": novo["motivo"]})

                h = oc["hospedeiro"]
                novo = hospedeiros.get(h["nome_cientifico"])
                if novo:
                    h["nome_original"] = h["nome_cientifico"]
                    h["nome_cientifico"] = novo["nome"]
                    anotar(oc, {"campo": "hospedeiro", "antes": h["nome_original"], "depois": novo["nome"],
                                "motivo": novo["motivo"]})
                derivada = CONDICAO_CATEGORIA.get(h.get("condicao"))
                if h["nome_cientifico"] in categorias:
                    h["categoria"] = categorias[h["nome_cientifico"]]
                elif derivada:
                    pass  # o backend deriva da condição
                elif oc["status"] in CARREGADOS:
                    avisos.append(f"Sem categoria para o hospedeiro '{h['nome_cientifico']}' em {chave}")

                carregada = oc["status"] in CARREGADOS
                local = local_escolhido(oc["locais"])
                for p in oc["parasitos"] or [{}]:
                    linhas_csv.append({
                        "artigo": id_artigo, "chave": oc["chave"], "status": oc["status"],
                        "carregada": "sim" if carregada else "não",
                        "tipo_registro": oc["tipo_registro"],
                        "parasito": p.get("nome_cientifico"), "hospedeiro": h["nome_cientifico"],
                        "categoria": h.get("categoria") or derivada, "municipio": local.get("municipio"), "uf": local.get("uf"),
                        "pais": local.get("pais"), "origem_local": local.get("origem_local"),
                        "data_inicio": oc["data"].get("inicio"), "data_fim": oc["data"].get("fim"),
                        "ano_artigo": fonte.get("ano"),
                        "sexo": h.get("sexo"), "idade": h.get("idade", {}).get("valor"),
                        "idade_unidade": h.get("idade", {}).get("unidade"), "faixa": h.get("idade", {}).get("faixa"),
                        "quantidade_afetada": (oc.get("contagem") or {}).get("quantidade_afetada"),
                        "contagem_principal": "não" if oc["status"] == "COBERTO" or oc.get("contagem_principal") is False else "sim",
                        "tratamento": oc.get("tratamento"), "desfecho": oc.get("desfecho"),
                        "ajustes": " | ".join(a["campo"] if a["campo"] in ("tratamento", "desfecho", "data")
                                              else f"{a['campo']}: {a['antes']} -> {a['depois']}" for a in oc.get("ajustes_carga", [])),
                    })
            if not any(oc["status"] in CARREGADOS for oc in artigo["ocorrencias"]):
                sem_ocorrencias.append(id_artigo)  # o backend não grava artigo sem ocorrência carregável
            f_out.write(json.dumps(artigo, ensure_ascii=False) + "\n")

    with open(revisao, "w", encoding="utf-8-sig", newline="") as f_csv:
        escritor = csv.DictWriter(f_csv, fieldnames=list(linhas_csv[0].keys()), delimiter=";")
        escritor.writeheader()
        escritor.writerows(linhas_csv)

    for chave in list(artigos) + list(ocorrencias):
        if chave not in usados:
            avisos.append(f"Ajuste não aplicado (id não encontrado no lote): {chave}")
    carregadas = [l for l in linhas_csv if l["carregada"] == "sim"]
    print(f"linhas CSV={len(linhas_csv)} carregadas={len(carregadas)} "
          f"ocorrencias_carregadas={len({(l['artigo'], l['chave']) for l in carregadas})}")
    for id_artigo in sem_ocorrencias:
        print("SEM OCORRÊNCIAS (não vai ao banco):", id_artigo[:90])
    for texto in sorted(sem_traducao):
        print("SEM TRADUÇÃO (conferir se já está em português):", texto[:90])
    for aviso in avisos:
        print("AVISO:", aviso)
    return 1 if avisos else 0


if __name__ == "__main__":
    sys.exit(main(*sys.argv[1:5]))
