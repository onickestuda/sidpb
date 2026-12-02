SIDPB — LEVAR PARA OUTRO COMPUTADOR E COLOCAR NO AR
===================================================

O caminho mais simples: um pacote com o código, a configuração e uma cópia dos dados.
No computador novo só é preciso o Docker Desktop. Não precisa de Git, Java, Node ou Maven.


1) NO COMPUTADOR ATUAL: GERAR O PACOTE
-------------------------------------
1. Deixe o SIDPB ligado.
2. Faça commit e push do que quiser levar: o pacote leva o último commit.
3. Dê dois cliques em deploy\EXPORTAR.cmd.
   O site fica fora do ar por uns segundos enquanto a cópia é feita e volta sozinho.
4. O resultado fica em Downloads:
   - pasta SIDPB-pacote-AAAAMMDD-HHMM\SIDPB;
   - SIDPB-pacote-AAAAMMDD-HHMM.zip, um arquivo único para levar.

O pacote leva:
- o código;
- o .env, com as mesmas senhas;
- o banco da aplicação: ocorrências, submissões, curadoria e base do IBGE;
- o Keycloak: contas, senhas, papéis, login com Google e e-mail;
- os PDFs enviados.

ATENÇÃO: o pacote tem senhas, dados pessoais e arquivos privados.
- Leve em pendrive ou HD, ou use um link privado.
- Não publique, não mande por e-mail aberto e não coloque no GitHub.


2) NO COMPUTADOR NOVO: INSTALAR (uma vez)
----------------------------------------
Requisitos:
- Windows 10 ou 11 de 64 bits, com pelo menos 8 GB de RAM e 15 GB livres;
- internet na primeira instalação.

1. Instale o Docker Desktop (https://www.docker.com/products/docker-desktop/).
   Abra o programa e espere aparecer "Engine running".
2. Copie o .zip e extraia tudo numa pasta local, por exemplo C:\SIDPB.
   Não rode de dentro do ZIP.
3. Dentro da pasta SIDPB, dê dois cliques em INSTALAR.cmd.
   Na primeira vez leva de 5 a 15 minutos, porque compila o sistema.
   No fim, o navegador abre sozinho em http://localhost:7080/sidpb/

O que o instalador faz:
- confere o Docker, as portas livres e a integridade dos arquivos (SHA-256);
- compila as imagens;
- restaura o banco, o Keycloak e os PDFs;
- liga tudo.

Ele nunca grava por cima de um banco do SIDPB que já exista nesse computador: nesse caso ele para e explica.


3) USO NO DIA A DIA
-------------------
- INICIAR.cmd liga o sistema e abre o navegador.
  O Docker Desktop precisa estar aberto. Ele pode iniciar junto com o Windows: Settings > General.
- PARAR.cmd desliga. Os dados ficam guardados.
- Endereços:
  - site: http://localhost:7080/sidpb/
  - painel do Keycloak: http://localhost:8081/admin/
- Contas: as mesmas do computador antigo. As sessões não vêm junto, então entre de novo.


4) SE ALGO DER ERRADO
---------------------
- "Porta em uso": outro programa está usando a porta 5432, 8080, 8081 ou 7080.
  Por exemplo, um PostgreSQL instalado no Windows usa a 5432. Feche esse programa e rode de novo.
- "Docker não está rodando": abra o Docker Desktop e espere o "Engine running".
- Para ver os erros, abra o PowerShell na pasta SIDPB e rode:
      docker compose ps
      docker compose logs --tail 100 api
- NUNCA use "docker compose down -v": isso apaga o banco.
- Não rode os jobs seed_miiase nem base_geografica: os dados já vieram no pacote.


5) PIPELINE DE EXTRAÇÃO (opcional)
----------------------------------
O worker de infra\pipeline roda fora do Docker, com Python 3.10 ou mais novo, e o .env dele vem no pacote.
No computador novo, veja infra\pipeline\README.md e rode "python worker.py" nessa pasta.


6) ACESSO POR OUTROS COMPUTADORES (opcional, passo separado)
------------------------------------------------------------
Do jeito que está, o sistema responde em "localhost", ou seja, no próprio computador.
O login com Google também está configurado para localhost.

Para abrir de outras máquinas da rede ou da internet é preciso:
- um endereço fixo (nome ou IP) e, de preferência, HTTPS;
- trocar AUTH_ORIGIN, API_PUBLIC_URL e KEYCLOAK_PUBLIC_URL no .env;
- atualizar as URLs de retorno no Keycloak (cliente sidpb-web) e no Google Cloud Console;
- recompilar com "docker compose up -d --build".
Faça isso só depois de confirmar que a instalação local está funcionando.


7) DETALHES TÉCNICOS
--------------------
- No computador novo, tudo fica num banco só, "sidpb_db": a aplicação no schema public e o Keycloak no schema keycloak.
- Os volumes Docker são:
  - sidpb-completo_db_data
  - sidpb-completo_submissions_data
  - sidpb-completo_auth_sessions
- Scripts: deploy\exportar.ps1, deploy\instalar.ps1 e deploy\iniciar.ps1.
- O pacote é uma cópia do momento em que foi gerado. Os dois computadores não se sincronizam depois disso.
