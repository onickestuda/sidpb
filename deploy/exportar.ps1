<#
  SIDPB - gera o pacote de transferência para outro computador.

  Rode na pasta do projeto, com o sistema ligado (docker compose up):
      powershell -ExecutionPolicy Bypass -File deploy\exportar.ps1
  ou dê dois cliques em deploy\EXPORTAR.cmd.

  O pacote é uma pasta SIDPB pronta para instalar (e um .zip dela) com:
    - o código do último commit (git archive), sem node_modules/target;
    - .env de destino (mesmas senhas; um banco só, "sidpb_db") e infra/pipeline/.env, se existir;
    - transferencia-dados/: dump do banco da aplicação, dump do schema do Keycloak,
      arquivos enviados (PDFs) e um manifesto com SHA-256;
    - INSTALAR.cmd, INICIAR.cmd, PARAR.cmd e LEIA-ME.txt na raiz.
  Durante os dumps, keycloak/api/frontend ficam parados por alguns segundos (cópia consistente)
  e voltam sozinhos no final, mesmo se algo falhar.
#>
[CmdletBinding()]
param(
    [string]$Destino = (Join-Path $env:USERPROFILE ("Downloads\SIDPB-pacote-" + (Get-Date -Format "yyyyMMdd-HHmm"))),
    [switch]$SemZip,
    [switch]$PermitirAlteracoesNaoCommitadas
)

$ErrorActionPreference = "Stop"
$Projeto = Split-Path -Parent $PSScriptRoot
Set-Location $Projeto

# Docker command that may fail on purpose (probe). Windows PowerShell 5.1 turns a native command's
# stderr into a fatal error under "Stop" when it is redirected, so probes run in "Continue".
function Testar-Docker {
    $antes = $ErrorActionPreference; $ErrorActionPreference = "Continue"
    try { & docker @args 2>&1 | Out-Null } finally { $ErrorActionPreference = $antes }
    return ($LASTEXITCODE -eq 0)
}

function Passo($texto) { Write-Host ""; Write-Host "==> $texto" -ForegroundColor Cyan }
function Falha($texto) { Write-Host ""; Write-Host "ERRO: $texto" -ForegroundColor Red; exit 1 }
function Docker-Ok { & docker @args; if ($LASTEXITCODE -ne 0) { throw "docker $($args -join ' ') falhou (código $LASTEXITCODE)" } }

function Ler-Env($arquivo) {
    $valores = [ordered]@{}
    foreach ($linha in Get-Content -LiteralPath $arquivo -Encoding UTF8) {
        if ($linha -match '^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=(.*)$') { $valores[$Matches[1]] = $Matches[2].Trim() }
    }
    return $valores
}

# ---------------------------------------------------------------- verificações
Passo "Verificando o ambiente"
if (-not (Test-Path ".env")) { Falha "Não encontrei o .env na pasta do projeto ($Projeto)." }
if (-not (Testar-Docker info --format "{{.ServerVersion}}")) { Falha "O Docker Desktop não está rodando. Abra o Docker Desktop e tente de novo." }
$rodando = & docker ps --format "{{.Names}}"
if ($rodando -notcontains "sidpb_db") { Falha "O banco (sidpb_db) não está rodando. Rode INICIAR.cmd ou 'docker compose up -d' antes." }

$sujo = & git status --porcelain
if ($sujo -and -not $PermitirAlteracoesNaoCommitadas) {
    Write-Host ($sujo -join "`n")
    Falha "Há alterações não commitadas (acima). O pacote leva o último commit: faça commit/push antes, ou rode com -PermitirAlteracoesNaoCommitadas para levar só o último commit mesmo assim."
}
$commit = (& git rev-parse --short HEAD).Trim()
$branch = (& git rev-parse --abbrev-ref HEAD).Trim()

if (Test-Path $Destino) { Falha "A pasta de destino já existe: $Destino" }
$Pacote = Join-Path $Destino "SIDPB"
$Dados = Join-Path $Pacote "transferencia-dados"

$envOrigem = Ler-Env ".env"
$usuarioDb = $envOrigem["POSTGRES_USER"]
$bancoApp = $envOrigem["POSTGRES_DB"]
$bancoKeycloak = if ($envOrigem["KEYCLOAK_DB_NAME"]) { $envOrigem["KEYCLOAK_DB_NAME"] } else { $bancoApp }
if (-not $usuarioDb -or -not $bancoApp) { Falha ".env sem POSTGRES_USER ou POSTGRES_DB." }

# ---------------------------------------------------------------- código
Passo "Copiando o código do commit $commit ($branch)"
New-Item -ItemType Directory -Force -Path $Dados | Out-Null
$tarCodigo = Join-Path $Destino "codigo.tar"
# core.autocrlf=false: arquivos como estão no repositório (LF), o certo para os containers Linux.
& git -c core.autocrlf=false archive --format=tar -o $tarCodigo HEAD
if ($LASTEXITCODE -ne 0) { Falha "git archive falhou." }
& tar -xf $tarCodigo -C $Pacote
if ($LASTEXITCODE -ne 0) { Falha "Não consegui extrair o código." }
Remove-Item $tarCodigo

# ---------------------------------------------------------------- configuração
Passo "Gerando o .env de destino (mesmas senhas, banco único sidpb_db)"
# No destino tudo fica num banco só, "sidpb_db" (aplicação no schema public e Keycloak no schema keycloak),
# com os volumes padrão do compose. Por isso saem as linhas que apontavam para os volumes/bancos daqui.
$remover = @("KEYCLOAK_DB_NAME", "SIDPB_DB_VOLUME", "SIDPB_SUBMISSIONS_VOLUME", "SIDPB_AUTH_SESSIONS_VOLUME")
$linhas = foreach ($linha in Get-Content -LiteralPath ".env" -Encoding UTF8) {
    if ($linha -match '^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=') {
        $chave = $Matches[1]
        if ($remover -contains $chave) { continue }
        if ($chave -eq "POSTGRES_DB") { "POSTGRES_DB=sidpb_db"; continue }
    } elseif ($linha -match 'reaproveitando os dados|O banco antigo da aplica|continua em sidpb_db') { continue }
    $linha
}
[System.IO.File]::WriteAllLines((Join-Path $Pacote ".env"), [string[]]$linhas, (New-Object System.Text.UTF8Encoding $false))
if (Test-Path "infra\pipeline\.env") { Copy-Item "infra\pipeline\.env" (Join-Path $Pacote "infra\pipeline\.env") }

# ---------------------------------------------------------------- dados
$parados = $false
try {
    Passo "Parando keycloak, api e frontend por alguns segundos (cópia consistente)"
    Docker-Ok compose stop frontend api keycloak
    $parados = $true

    Passo "Exportando o banco da aplicação ($bancoApp)"
    Docker-Ok exec sidpb_db pg_dump -U $usuarioDb -d $bancoApp -n public -Fc -f /tmp/sidpb-app.dump
    Docker-Ok cp sidpb_db:/tmp/sidpb-app.dump (Join-Path $Dados "app.dump")

    Passo "Exportando o Keycloak (schema keycloak de $bancoKeycloak)"
    Docker-Ok exec sidpb_db pg_dump -U $usuarioDb -d $bancoKeycloak -n keycloak -Fc -f /tmp/sidpb-keycloak.dump
    Docker-Ok cp sidpb_db:/tmp/sidpb-keycloak.dump (Join-Path $Dados "keycloak.dump")
    & docker exec sidpb_db rm -f /tmp/sidpb-app.dump /tmp/sidpb-keycloak.dump | Out-Null

    Passo "Copiando os arquivos enviados (PDFs)"
    # JSON instead of a Go template with quotes: Windows PowerShell 5.1 strips quotes inside native arguments.
    $montagens = (& docker inspect sidpb_api --format "{{json .Mounts}}") | ConvertFrom-Json
    $volume = ($montagens | Where-Object { $_.Destination -eq "/app/storage" } | Select-Object -First 1).Name
    if (-not $volume) { throw "Não achei o volume de arquivos da API." }
    Docker-Ok run --rm -v "${volume}:/app/storage:ro" -v "${Dados}:/saida" postgres:15-alpine tar -cf /saida/storage.tar -C /app/storage .
}
catch { Write-Host "ERRO: $_" -ForegroundColor Red; $erro = $true }
finally {
    if ($parados) {
        Passo "Religando keycloak, api e frontend"
        & docker compose up -d --wait keycloak api frontend | Out-Host
    }
}
if ($erro) { Falha "A exportação não terminou. O sistema daqui foi religado; a pasta incompleta está em $Destino (pode apagar)." }

# ---------------------------------------------------------------- atalhos, guia e manifesto
Passo "Colocando atalhos e guia na raiz do pacote"
Copy-Item "deploy\INSTALAR.cmd", "deploy\INICIAR.cmd", "deploy\PARAR.cmd" $Pacote
Copy-Item "deploy\LEIA-ME.md" (Join-Path $Pacote "LEIA-ME.txt")

$arquivos = foreach ($nome in "app.dump", "keycloak.dump", "storage.tar") {
    $caminho = Join-Path $Dados $nome
    [ordered]@{ arquivo = $nome; bytes = (Get-Item $caminho).Length; sha256 = (Get-FileHash $caminho -Algorithm SHA256).Hash.ToLower() }
}
$manifesto = [ordered]@{
    gerado_em = (Get-Date).ToString("s"); commit = $commit; branch = $branch
    origem = [ordered]@{ banco_app = $bancoApp; banco_keycloak = $bancoKeycloak }
    destino = [ordered]@{ banco = "sidpb_db" }
    arquivos = @($arquivos)
}
$manifesto | ConvertTo-Json -Depth 5 | Set-Content -Encoding UTF8 (Join-Path $Dados "manifesto.json")

if (-not $SemZip) {
    Passo "Compactando em $Destino.zip"
    & tar -a -c -f "$Destino.zip" -C $Destino SIDPB
    if ($LASTEXITCODE -ne 0) { Write-Host "Não consegui gerar o .zip; copie a pasta $Pacote inteira." -ForegroundColor Yellow }
}

$total = ($arquivos | ForEach-Object { $_.bytes } | Measure-Object -Sum).Sum / 1MB
Write-Host ""
Write-Host ("Pacote pronto: {0}  (dados: {1:N0} MB, commit {2})" -f $Pacote, $total, $commit) -ForegroundColor Green
if (-not $SemZip -and (Test-Path "$Destino.zip")) { Write-Host "Arquivo único para levar: $Destino.zip" -ForegroundColor Green }
Write-Host "ATENÇÃO: o pacote tem senhas, dados pessoais e arquivos privados. Leve em pendrive/HD ou link privado;"
Write-Host "não publique, não envie por e-mail aberto nem coloque no GitHub."
