# Manual do Usuário — SIDPB

**Sistema de Informação de Doenças Parasitárias do Brasil**

O **SIDPB** é uma plataforma web para consultar, reunir e validar a ocorrência de doenças parasitárias no Brasil a partir de artigos científicos. No mapa interativo, qualquer pessoa pode explorar registros georreferenciados, aplicar filtros e acessar as fontes bibliográficas originais. Usuários cadastrados podem contribuir enviando novos artigos, que passam por uma etapa de curadoria especializada antes de serem publicados como dados curados.

---

## Sumário

- [Visão geral e perfis de acesso](#visão-geral-e-perfis-de-acesso)
- [1. Primeiros passos e acesso ao sistema](#1-primeiros-passos-e-acesso-ao-sistema)
- [2. Explorando o mapa público](#2-explorando-o-mapa-público)
  - [2.1 Barra de pesquisa](#21-barra-de-pesquisa)
  - [2.2 Ferramentas do mapa](#22-ferramentas-do-mapa)
  - [2.3 Filtros](#23-filtros)
  - [2.4 Marcadores, agrupamentos e telemetria](#24-marcadores-agrupamentos-e-telemetria)
  - [2.5 Ocorrências sem local cadastrado](#25-ocorrências-sem-local-cadastrado)
  - [2.6 Painel de detalhes da ocorrência](#26-painel-de-detalhes-da-ocorrência)
- [3. Gerenciando sua conta](#3-gerenciando-sua-conta)
- [4. Submetendo artigos (Perfil Usuário)](#4-submetendo-artigos-perfil-usuário)
  - [4.1 Como enviar um artigo](#41-como-enviar-um-artigo)
  - [4.2 Rascunho automático](#42-rascunho-automático)
  - [4.3 Acompanhando suas submissões e status](#43-acompanhando-suas-submissões-e-status)
  - [4.4 Como contestar uma reprovação](#44-como-contestar-uma-reprovação)
- [5. Curadoria de artigos (Perfil Curador)](#5-curadoria-de-artigos-perfil-curador)
  - [5.1 Fila de artigos e filtros](#51-fila-de-artigos-e-filtros)
  - [5.2 Filtro de especialidade](#52-filtro-de-especialidade)
  - [5.3 Revisando uma submissão](#53-revisando-uma-submissão)
  - [5.4 Aprovar, reprovar e reabrir decisões](#54-aprovar-reprovar-e-reabrir-decisões)
- [6. Administração de usuários (Perfil Administrador)](#6-administração-de-usuários-perfil-administrador)
- [7. Perguntas frequentes (FAQ)](#7-perguntas-frequentes-faq)

---

## Visão geral e perfis de acesso

O SIDPB funciona em quatro níveis de acesso. Você não precisa criar conta apenas para consultar o mapa.

| Perfil | O que pode fazer |
|---|---|
| **Visitante (sem login)** | Acessar o mapa interativo, pesquisar, aplicar filtros, visualizar detalhes das ocorrências e abrir os artigos de referência. |
| **Usuário** | Tudo o que o visitante faz + enviar artigos científicos para análise, acompanhar o andamento das suas submissões, contestar reprovações e gerenciar sua conta. |
| **Curador** | Tudo o que o usuário faz + acessar a fila de curadoria, configurar sua especialidade, comparar dados extraídos e submetidos, aprovar ou reprovar submissões e reabrir decisões. |
| **Administrador** | Tudo o que o curador faz + gerenciar contas de usuários, alterar perfis de acesso, ativar/desativar contas e consultar o histórico administrativo. |

### Como um artigo chega ao mapa

```mermaid
flowchart LR
    A["Usuário envia artigo (PDF ou link)"] --> B["Submissão entra na fila como Pendente"]
    B --> C["Curador analisa dados e ocorrências"]
    C -->|Aprovado| D["Ocorrências curadas aparecem no mapa"]
    C -->|Reprovado| E["Autor visualiza o motivo"]
    E -->|Pode contestar até 3x| B
```

---

## 1. Primeiros passos e acesso ao sistema

Ao abrir o site, você verá a **tela inicial** sobre um plano de fundo do mapa do Brasil com as seguintes opções:

- **Acessar o mapa**: leva diretamente ao mapa público, sem necessidade de cadastro ou login.
- **Continuar com e-mail**: entra na sua conta usando e-mail e senha.
- **Continuar com Google**: entra usando sua conta Google.
- **Cadastre-se**: cria uma nova conta gratuita para poder submeter artigos.
- **Voltar para minha área**: aparece automaticamente quando você já está conectado, levando direto para o painel correspondente ao seu perfil.

### Menu do usuário

Quando você está conectado, o canto superior direito do cabeçalho exibe o **menu do usuário** (ícone de pessoa com o seu nome). Ao clicar nele, você acessa rapidamente:

- **Conta** — dados pessoais, segurança e exclusão de conta.
- **Submissões** — envio e acompanhamento de artigos.
- **Curadoria** — fila de avaliação *(visível para Curadores e Administradores)*.
- **Usuários e permissões** — painel administrativo *(visível para Administradores)*.
- **Sair** — encerra sua sessão com segurança.

---

## 2. Explorando o mapa público

A tela do mapa é o coração do SIDPB. Ela é dividida em quatro áreas:

1. **Cabeçalho superior**: logotipo do SIDPB, barra de pesquisa central, link **Voltar para início** e o menu do usuário.
2. **Barra lateral esquerda**: reúne **Ferramentas** de navegação do mapa e **Filtros** de dados.
3. **Área central**: mapa interativo do Brasil com os marcadores, agrupamentos, legenda e indicadores de coordenadas/escala.
4. **Painel lateral direito**: abre automaticamente quando você clica em um marcador, em um agrupamento ou no aviso de ocorrências sem local cadastrado.

### 2.1 Barra de pesquisa

Localizada no topo da tela, permite digitar termos livres para buscar ocorrências por **doença**, **agente etiológico**, **hospedeiro** ou outros dados relacionados.

- Digite o termo desejado e pressione **Enter** ou clique no botão de busca.
- O termo pesquisado fica registrado no endereço da página (URL), permitindo copiar e compartilhar o link com os mesmos resultados.
- Para remover a busca, apague o texto e pesquise novamente.

### 2.2 Ferramentas do mapa

Na parte superior da barra lateral esquerda, você encontra os controles visuais do mapa:

| Ferramenta | Função |
|---|---|
| **Localizar** | Solicita permissão ao navegador para identificar sua posição atual e marca o local no mapa com um pino roxo. |
| **Modo satélite** | Alterna entre o mapa padrão e a visualização por imagens de satélite. |
| **Legenda** | Exibe ou oculta o quadro de legenda no canto superior direito do mapa. |
| **Redefinir mapa** | Retorna o mapa à posição e ao nível de zoom iniciais (visão geral do Brasil). |
| **Tela cheia** | Expande a visualização para ocupar toda a tela do monitor. |
| **Zoom (`+` / `-`)** | Aproxima ou afasta o mapa (também é possível usar a roda do mouse ou gesto de pinça). |

### 2.3 Filtros

Logo abaixo das ferramentas, a seção **Filtros** permite refinar os registros exibidos no mapa em cinco categorias:

- **Agentes etiológicos**
- **Curadoria** *(permite filtrar por registros curados ou não curados)*
- **Doenças**
- **Estados**
- **Hospedeiros**

Como usar:
- Clique no título de uma categoria para expandir ou recolher suas opções.
- Marque uma ou mais caixas de seleção. Ao lado de cada opção aparece a quantidade de ocorrências correspondentes.
- Os filtros podem ser combinados entre si e também com a barra de pesquisa.
- Quando houver filtros ativos, o botão **Limpar** aparece no topo da seção para desmarcar tudo de uma só vez.

### 2.4 Marcadores, agrupamentos e telemetria

Para facilitar a leitura quando há muitos registros próximos, o mapa usa diferentes símbolos (também explicados no botão **Legenda**):

- **Pino de ocorrência curada**: registro já verificado por um curador humano.
- **Pino de ocorrência não curada**: registro gerado por extração automática que ainda aguarda validação humana.
- **Círculo verde escuro ao redor do pino**: indica a ocorrência atualmente selecionada no painel direito.
- **Agrupamentos (círculos numerados)**: reúnem várias ocorrências próximas em uma mesma região:
  - **Verde**: 2 a 9 ocorrências.
  - **Amarelo**: 10 a 99 ocorrências.
  - **Laranja**: 100 ou mais ocorrências.
  - *Dica*: ao clicar em um agrupamento grande, o mapa aproxima a região; quando o agrupamento tem até 40 ocorrências (ou todas estão no mesmo ponto, ou no zoom máximo), o painel lateral direito abre listando todas elas.
- **Marcadores de apoio**: pino para **Local pesquisado** e pino roxo para **Sua localização**.
- **Telemetria (canto inferior direito)**: mostra em tempo real a **latitude e longitude** sob o cursor do mouse e a **barra de escala em quilômetros (km)**.

### 2.5 Ocorrências sem local cadastrado

Alguns artigos científicos relatam ocorrências sem informar o município ou coordenadas exatas. O SIDPB **nunca inventa uma posição no mapa** para esses casos.

Quando existem registros assim para os filtros atuais, um botão de aviso aparece no canto inferior esquerdo do mapa:

> **X ocorrências sem local cadastrado** — *Não aparecem no mapa · ver lista*

Clique nesse botão para abrir todas essas ocorrências no painel lateral direito e consultar seus detalhes e artigos de origem normalmente.

### 2.6 Painel de detalhes da ocorrência

Ao clicar em um pino, em um agrupamento ou no aviso de ocorrências sem local, o **painel lateral direito** é aberto com a lista de ocorrências daquela seleção:

- **Cabeçalho do painel**: informa o total de ocorrências, o local compartilhado (quando aplicável), o botão **`X`** para fechar o painel e o seletor **Ordenar** (*Mais recentes* ou *Mais antigas*, quando há datas disponíveis).
- **Indicadores coloridos (semáforo de status)**: cada ocorrência exibe dois pontos coloridos ao lado do título — um para curadoria e outro para precisão da localização:
  - 🟢 **Curada**: verificada por um curador.
  - 🔴 **Não curada**: extraída automaticamente e ainda não verificada por um curador.
  - 🔵 **Localização exata**: possui coordenadas precisas do ponto de coleta.
  - 🟡 **Localização aproximada**: baseada no município ou estado, sem coordenadas exatas *(as coordenadas exibem o aviso `(centro do município)`)*.
  - ⚫ **Sem localização**: ocorrência sem local cadastrado.
- **Resumo do cartão**: mostra doença, local, hospedeiro, agente etiológico, data de coleta, coordenadas e o link rápido **Abrir fonte** (quando o artigo possui URL).
- **Ver detalhes / Ocultar detalhes**: expande o cartão para mostrar:
  - **Dados completos**: número da ocorrência, cidade, estado, coordenadas, doença, data, hospedeiro, categoria, sexo, idade, agente etiológico e desfecho.
  - **Artigos e fontes**: título do artigo, **DOI** clicável, autores, revista, ano e link externo da fonte.
  - **Outras informações**: dados complementares extraídos do estudo (ano do evento, quantidade, tipo de registro — *caso individual* ou *agregado*, parte do corpo, tratamento, observações sobre o local), eventuais alertas da extração automática e os **trechos exatos do artigo** (com número de página) que embasaram o registro.
- **Paginação**: quando a seleção possui muitas ocorrências, use as setas no rodapé do painel para navegar entre as páginas.

---

## 3. Gerenciando sua conta

Acesse **Conta** pelo menu do usuário no canto superior direito. A página está organizada em quatro blocos:

1. **Resumo da conta**: exibe suas iniciais, nome, e-mail e o **código público da conta**.
2. **Dados pessoais**: mostra Nome, E-mail e Perfil de acesso (*Usuário*, *Curador* ou *Administrador*). Clique em **Editar dados pessoais** para atualizar seu cadastro.
3. **Acesso e segurança**:
   - **Senha** (*Configurar*): crie ou altere sua senha de acesso.
   - **Conta Google** (*Vincular*): conecte ou gerencie o login com Google.
   - **Sessões e dispositivos** (*Ver sessões*): visualize onde sua conta está conectada e encerre sessões se necessário.
4. **Excluir conta**:
   - Clique em **Quero excluir minha conta**, digite **`EXCLUIR`** no campo de confirmação e clique em **Excluir permanentemente**.
   - **Importante**: a exclusão é permanente e encerra seu acesso imediatamente. Seus dados pessoais são removidos, mas contribuições científicas e autoria bibliográfica já registradas são preservadas de forma anonimizada. Um novo cadastro não recupera o histórico anterior.

---

## 4. Submetendo artigos (Perfil Usuário)

Usuários conectados podem contribuir com a base do SIDPB acessando **Submissões** no menu do usuário. A tela possui duas abas: **Submeter artigo** e **Minhas submissões**.

### 4.1 Como enviar um artigo

Na aba **Submeter artigo**, preencha o formulário dividido em duas seções:

#### 1. Dados da fonte
- **PDF do artigo** e/ou **Link da fonte original**: é obrigatório informar **pelo menos um dos dois** (você pode enviar ambos).
  - O arquivo deve estar no formato **PDF** e ter no máximo **20 MB**.
  - Após escolher o arquivo, o sistema exibe uma **prévia do PDF** na própria tela (com botões para *Ocultar/Visualizar*, *Trocar* ou *Remover*).
- **Metadados do artigo** *(opcionais, mas recomendados para agilizar a curadoria)*: Título do artigo, Ano, DOI, Revista / fonte, Autores *(um por linha)* e Observações.

#### 2. Ocorrências desta fonte
Você pode informar uma ou mais ocorrências descritas no artigo — ou deixar em branco caso queira enviar apenas a fonte para análise.

- Para cada ocorrência, é possível preencher: **Doença**, **Agente etiológico**, **Hospedeiro**, **Categoria do hospedeiro**, **Ano do evento**, **Estado (UF)**, **Município**, **Latitude**, **Longitude** e **Observações da ocorrência**.
- **Regra de coordenadas**: informe **latitude e longitude juntas** ou deixe ambas vazias.
- Use **Adicionar ocorrência** para incluir novos casos relatados no mesmo artigo, ou **Remover** para excluir um bloco.

Ao finalizar, clique em **Enviar para análise**. A submissão será criada com o status **Pendente** e ficará disponível na fila dos curadores.

### 4.2 Rascunho automático

Enquanto você preenche o formulário, o SIDPB salva automaticamente um rascunho no seu navegador (inclusive se você alternar entre as abas *Submeter artigo* e *Minhas submissões* ou fechar a página).

- Ao voltar, um aviso de rascunho restaurado aparece no topo do formulário, com a opção de descartá-lo se desejar começar do zero.
- **Atenção**: por segurança do navegador, o arquivo **PDF não fica salvo no rascunho**. Se a página for recarregada, o sistema avisará qual PDF você havia escolhido para que você o anexe novamente antes de enviar.

### 4.3 Acompanhando suas submissões e status

Na aba **Minhas submissões**, você visualiza a tabela com todos os artigos enviados e pode clicar em qualquer item para ver os detalhes completos, o PDF enviado e o parecer da curadoria.

Os status possíveis são:

| Status | Significado |
|---|---|
| **Pendente** | Aguardando análise da equipe de curadoria. |
| **Aprovado** | Validado pela curadoria; as ocorrências aprovadas foram integradas ao mapa. |
| **Reprovado** | Não aprovado pela curadoria. Abra a submissão para ler o motivo informado. |
| **Contestada (`X/3`)** | Você contestou uma reprovação e a submissão retornou à fila para nova análise. |

### 4.4 Como contestar uma reprovação

Se uma submissão for reprovada e você discordar da decisão ou quiser esclarecer algum ponto:

1. Abra os detalhes da submissão reprovada em **Minhas submissões**.
2. Na seção **Discorda da reprovação?**, clique em **Contestar decisão**.
3. Escreva sua **Justificativa** *(obrigatória, até 2.000 caracteres)* e clique em **Enviar contestação**.

- A submissão volta imediatamente para a fila da curadoria com a marcação **Contestada (`X/3`)** e sua justificativa visível para o curador.
- Cada submissão pode ser contestada no máximo **3 vezes**.

---

## 5. Curadoria de artigos (Perfil Curador)

Curadores e Administradores acessam a área de curadoria pelo menu do usuário em **Curadoria**.

### 5.1 Fila de artigos e filtros

A tela inicial de curadoria exibe a **Fila de artigos** organizada em três abas:

- **Pendentes**: artigos aguardando análise (incluindo submissões contestadas, que aparecem destacadas).
- **Aprovados**: histórico de submissões já aprovadas.
- **Reprovados**: histórico de submissões reprovadas.

Recursos da fila:
- **Atualizar fila**: recarrega a lista e os contadores de filtros.
- **Busca avançada**: filtre por **Título do artigo**, **Ano do artigo** e intervalo de data de envio (**Enviado a partir de** / **Enviado até**).

### 5.2 Filtro de especialidade

Curadores podem configurar seus temas de atuação clicando em **Filtrar especialidade**:

- Abre uma janela com busca rápida e quatro categorias: **Agentes etiológicos**, **Doenças**, **Estados** e **Hospedeiros**.
- Marque os itens desejados e clique em **Aplicar e salvar** (ou **Limpar** para ver toda a fila).
- A especialidade fica **salva na sua conta** e é aplicada automaticamente sempre que você abrir a fila de curadoria.

### 5.3 Revisando uma submissão

Ao clicar em um artigo da fila, a página de revisão apresenta o resumo da submissão, o visualizador do PDF (quando houver), eventuais notas de **contestação** do autor e o **histórico de revisões** anteriores.

O formulário de **Decisão de curadoria** funciona por comparação lado a lado:

#### 1. Dados da fonte
- Compara os dados enviados pelo usuário (**Submetida**) com o formulário editável (**Registro final**). Para submissões vindas diretamente da extração automática, exibe apenas o **Registro final**.

#### 2. Comparação de ocorrências
Exibe até três colunas independentes:
1. **Submetidas**: sugestões preenchidas pelo usuário *(não aparece quando o artigo veio diretamente da extração automática)*.
2. **Extração automática**: ocorrências identificadas automaticamente a partir do texto do artigo, acompanhadas de seus trechos de evidência e alertas.
3. **Registro final**: a coluna editável que define exatamente o que será publicado no mapa ao aprovar.

Como trabalhar na coluna **Registro final**:
- O sistema pré-carrega automaticamente as ocorrências da extração automática (ou, na ausência dela, as sugestões do usuário).
- Você pode clicar em **Copiar para curadoria** em qualquer cartão das colunas *Submetidas* ou *Extração automática* para copiá-lo para o *Registro final*.
- Edite os campos, remova duplicatas ou clique em **Adicionar ocorrência** para criar uma nova manualmente.
- **Selo de localização**: para cada ocorrência do *Registro final*, selecione a precisão correta:
  - **Localização exata** *(quando há coordenadas reais do ponto de coleta)*;
  - **Localização aproximada, sem coordenadas exatas** *(quando apenas o município é conhecido)*;
  - **Sem local cadastrado** *(quando o texto não permite localizar o município)*.
- **Rascunho automático**: suas edições durante a revisão são salvas automaticamente no navegador. Se outro curador alterar a submissão nesse meio tempo, o sistema descarta o rascunho desatualizado para evitar conflitos.

### 5.4 Aprovar, reprovar e reabrir decisões

- **Aprovar com X ocorrência(s)**:
  - Abre uma janela de confirmação informando quantas ocorrências curadas serão registradas.
  - Ao confirmar, os registros curados substituem os da extração automática e passam a aparecer no mapa como **Curadas**.
- **Reprovar**:
  - Exige o preenchimento do campo **Motivo da reprovação (obrigatório ao reprovar)**.
  - Abre confirmação e, ao confirmar, registra o motivo no histórico (visível ao autor) e remove as ocorrências desta fonte do mapa.
- **Reabrir para edição**:
  - Em qualquer submissão já **Aprovada** ou **Reprovada**, clique em **Reabrir para edição** caso precise corrigir algum dado ou reverter uma decisão tomada por engano.
  - A decisão anterior é preservada no bloco de **revisões anteriores** (o sistema mantém as 2 últimas revisões registradas).

---

## 6. Administração de usuários (Perfil Administrador)

Administradores acessam o painel em **Usuários e permissões** no menu do usuário. A tela possui três abas:

1. **Usuários**: lista todas as contas cadastradas no sistema.
2. **Curadoria**: lista a equipe de curadoria (Curadores e Administradores), exibindo também a quantidade de **Avaliações** realizadas por cada membro e o atalho **Abrir curadoria**.
3. **Histórico**: registro cronológico de auditoria de todas as alterações administrativas de perfil e status de conta (quem realizou, quem foi alterado, data/hora, resultado e estado *Antes* e *Depois*).

### Como buscar e editar uma conta

1. Use os filtros de **Nome ou e-mail**, **Perfil** (*Usuário comum*, *Curador*, *Administrador*) e **Status** (*Ativa* / *Desativada*) e clique em **Buscar**.
2. Clique em **Ver detalhes** na linha da pessoa desejada.
3. Na janela de detalhes, você pode visualizar os métodos de acesso, a data de cadastro, o histórico específico daquela conta e realizar duas ações:
   - **Alterar perfil de acesso**: selecione o novo perfil, clique em **Revisar alteração de perfil**, marque a caixa de confirmação (*"Entendo as consequências e confirmo esta alteração"*) e clique em **Confirmar alteração**.
   - **Desativar / Ativar conta**: clique em **Desativar conta** (ou **Ativar conta**), confirme na caixa de revisão e salve.

**Regras de segurança importantes:**
- Ao alterar o perfil ou desativar uma conta, **todas as sessões ativas daquele usuário são encerradas imediatamente**.
- Todas as submissões e avaliações já feitas pelo usuário são **preservadas**.
- Um administrador **não pode alterar o próprio perfil nem desativar a própria conta** — para isso, outro administrador deve realizar a alteração.

---

## 7. Perguntas frequentes (FAQ)

**Preciso criar uma conta para usar o SIDPB?**
Não. O mapa público, os filtros, a busca e a consulta às ocorrências e fontes científicas são abertos para qualquer visitante. A conta só é necessária se você quiser enviar artigos para o sistema ou atuar na curadoria.

**Qual a diferença entre uma ocorrência "Curada" e uma "Não curada"?**
Ocorrências **Curadas** (ponto verde) já foram revisadas e validadas por um especialista humano. Ocorrências **Não curadas** (ponto vermelho) foram identificadas por extração automática a partir de artigos e ainda aguardam conferência de um curador.

**Por que algumas ocorrências mostram "(centro do município)" nas coordenadas?**
Porque o artigo informou o município onde o caso ocorreu, mas não apresentou latitude e longitude exatas do local da coleta. Nesses casos, o ponto é posicionado no centro geográfico do município e sinalizado com o ponto amarelo (**Localização aproximada**).

**Por que existem ocorrências que não aparecem no mapa?**
Quando um artigo não permite identificar o município da ocorrência, o SIDPB não inventa uma localização no mapa. Esses registros ficam acessíveis no botão **ocorrências sem local cadastrado**, no canto inferior esquerdo da tela do mapa.

**Posso enviar um artigo sem preencher os campos de ocorrências?**
Sim. Basta enviar o PDF do artigo e/ou o link da fonte original (e, se possível, os dados básicos do artigo). Os campos de ocorrências são opcionais no envio.

**Meu artigo foi reprovado. Posso pedir uma nova análise?**
Sim. Abra a submissão em **Minhas submissões**, leia o motivo da reprovação e use o botão **Contestar decisão** informando sua justificativa. É possível contestar até 3 vezes por submissão.

**Quero me tornar curador. Como faço?**
Crie uma conta comum no sistema e entre em contato com um administrador do SIDPB informando seu nome e e-mail cadastrado para que seu perfil seja atualizado para **Curador**.
