<#
  SIDPB - instala o pacote de transferência neste computador (primeira vez).
  Dê dois cliques em INSTALAR.cmd na pasta do pacote, ou:
      powershell -ExecutionPolicy Bypass -File deploy\instalar.ps1

  Passos: confere Docker, portas e integridade dos dados -> compila as imagens -> sobe o banco ->
  restaura aplicação e Keycloak -> restaura os PDFs -> sobe tudo e abre o navegador.
  Nunca grava por cima de dados existentes: se já houver um banco do SIDPB neste computador,
  para e explica o que fazer. Depois de instalado, use INICIAR.cmd e PARAR.cmd.
#>
[CmdletBinding()]
param([switch]$NaoAbrirNavegador)

$ErrorActionPreference = "Stop"
$Projeto = Split-Path -Parent $PSScriptRoot
Set-Location $Projeto
$Dados = Join-Path $Projeto "transferencia-dados"
$Marcador = Join-Path $Dados "INSTALADO.txt"

function Passo($texto) { Write-Host ""; Write-Host "==> $texto" -ForegroundColor Cyan }
function Falha($texto) { Write-Host ""; Write-Host "ERRO: $texto" -ForegroundColor Red; exit 1 }
function Docker-Ok { & docker @args; if ($LASTEXITCODE -ne 0) { Falha "docker $($args -join ' ') falhou (código $LASTEXITCODE). Veja a mensagem acima." } }

function Ler-Env($arquivo) {
    $valores = @{}
    foreach ($linha in Get-Content -LiteralPath $arquivo -Encoding UTF8) {
        if ($linha -match '^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=(.*)$') { $valores[$Matches[1]] = $Matches[2].Trim() }
    }
    return $valores
}

# ---------------------------------------------------------------- verificações
Passo "Verificando o Docker"
& docker info --format "{{.ServerVersion}}" *> $null
if ($LASTEXITCODE -ne 0) { Falha "O Docker Desktop não está rodando (ou não está instalado). Instale/abra o Docker Desktop, espere ficar 'Engine running' e rode de novo." }
$sistema = (& docker info --format "{{.OSType}}").Trim()
if ($sistema -ne "linux") { Falha "O Docker está em modo Windows containers. No ícone do Docker, escolha 'Switch to Linux containers'." }

if (Test-Path $Marcador) {
    Write-Host "Este pacote já foi instalado aqui; só vou ligar o sistema." -ForegroundColor Yellow
    & (Join-Path $PSScriptRoot "iniciar.ps1") @PSBoundParameters
    exit $LASTEXITCODE
}

if (-not (Test-Path ".env")) { Falha "Falta o arquivo .env na pasta $Projeto (ele vem no pacote; confira se extraiu o ZIP inteiro)." }
$cfg = Ler-Env ".env"
foreach ($chave in "POSTGRES_USER", "POSTGRES_DB", "KEYCLOAK_DB_PASSWORD", "AUTH_ORIGIN", "NEXT_PUBLIC_BASE_PATH") {
    if (-not $cfg[$chave]) { Falha "O .env não tem $chave." }
}
$usuarioDb = $cfg["POSTGRES_USER"]; $banco = $cfg["POSTGRES_DB"]
$usuarioKeycloak = if ($cfg["KEYCLOAK_DB_USER"]) { $cfg["KEYCLOAK_DB_USER"] } else { "sidpb_keycloak" }
$volumeBanco = if ($cfg["SIDPB_DB_VOLUME"]) { $cfg["SIDPB_DB_VOLUME"] } else { "sidpb-completo_db_data" }
$volumeArquivos = if ($cfg["SIDPB_SUBMISSIONS_VOLUME"]) { $cfg["SIDPB_SUBMISSIONS_VOLUME"] } else { "sidpb-completo_submissions_data" }
if ($banco -ne "sidpb_db") { Falha "No pacote o banco deve se chamar sidpb_db (POSTGRES_DB no .env)." }

Passo "Conferindo os arquivos de dados"
$manifesto = Get-Content (Join-Path $Dados "manifesto.json") -Raw -Encoding UTF8 | ConvertFrom-Json
foreach ($item in $manifesto.arquivos) {
    $caminho = Join-Path $Dados $item.arquivo
    if (-not (Test-Path $caminho)) { Falha "Falta transferencia-dados\$($item.arquivo). Extraia o pacote inteiro." }
    $hash = (Get-FileHash $caminho -Algorithm SHA256).Hash.ToLower()
    if ($hash -ne $item.sha256) { Falha "transferencia-dados\$($item.arquivo) está corrompido (cópia incompleta?). Copie o pacote de novo." }
    Write-Host ("  ok  {0} ({1:N0} MB)" -f $item.arquivo, ($item.bytes / 1MB))
}
Write-Host "  Pacote do commit $($manifesto.commit), gerado em $($manifesto.gerado_em)."

Passo "Conferindo portas (5432, 8080, 8081, 7080) e dados existentes"
$ocupadas = @(Get-NetTCPConnection -State Listen -ErrorAction SilentlyContinue | Where-Object { $_.LocalPort -in 5432, 8080, 8081, 7080 } | Select-Object -ExpandProperty LocalPort -Unique)
if ($ocupadas.Count -gt 0) { Falha "Porta(s) em uso: $($ocupadas -join ', '). Feche o programa que usa (ex.: um PostgreSQL instalado usa a 5432) e rode de novo." }
& docker volume inspect $volumeBanco *> $null
if ($LASTEXITCODE -eq 0) {
    Falha "Já existe um banco do SIDPB neste computador (volume $volumeBanco). Para não apagar nada, a instalação parou. Se esse banco puder ser descartado, apague-o você mesmo (docker volume rm $volumeBanco) e rode de novo; se não, fale com quem mantém o sistema."
}

# ---------------------------------------------------------------- imagens
Passo "Compilando as imagens (primeira vez: 5 a 15 minutos, precisa de internet)"
Docker-Ok compose build
Docker-Ok compose create

# ---------------------------------------------------------------- banco
Passo "Subindo o banco"
Docker-Ok compose up -d --wait db

Passo "Restaurando os dados da aplicação"
Docker-Ok cp (Join-Path $Dados "app.dump") sidpb_db:/tmp/app.dump
# O PostGIS já vem instalado no banco novo: a lista tira só as extensões do dump.
Docker-Ok exec sidpb_db sh -ec "pg_restore -l /tmp/app.dump | grep -v -E ' EXTENSION | COMMENT - EXTENSION ' > /tmp/app.list; pg_restore -U '$usuarioDb' -d '$banco' --no-owner --no-privileges --single-transaction --exit-on-error -L /tmp/app.list /tmp/app.dump; rm -f /tmp/app.dump /tmp/app.list"

Passo "Preparando o usuário do Keycloak no banco"
Docker-Ok compose run --rm --no-deps keycloak-db-init

Passo "Restaurando o Keycloak (contas, senhas, login Google, e-mail)"
Docker-Ok cp (Join-Path $Dados "keycloak.dump") sidpb_db:/tmp/keycloak.dump
# O schema já foi criado pelo passo anterior (dono: usuário do Keycloak); as tabelas entram com o mesmo dono.
Docker-Ok exec sidpb_db sh -ec "pg_restore -l /tmp/keycloak.dump | grep -v -E ' SCHEMA - keycloak ' > /tmp/kc.list; pg_restore -U '$usuarioDb' -d '$banco' --no-owner --no-privileges --role='$usuarioKeycloak' --single-transaction --exit-on-error -L /tmp/kc.list /tmp/keycloak.dump; rm -f /tmp/keycloak.dump /tmp/kc.list"

Passo "Restaurando os arquivos enviados (PDFs)"
Docker-Ok run --rm -v "${volumeArquivos}:/app/storage" -v "${Dados}:/entrada:ro" postgres:15-alpine tar -xpf /entrada/storage.tar -C /app/storage

# ---------------------------------------------------------------- tudo no ar
Passo "Subindo Keycloak, API e site (o Keycloak leva 1-2 minutos na primeira vez)"
Docker-Ok compose up -d --wait

Set-Content -Path $Marcador -Encoding UTF8 -Value ("Instalado em {0} (commit {1})." -f (Get-Date).ToString("s"), $manifesto.commit)
$site = "$($cfg['AUTH_ORIGIN'])$($cfg['NEXT_PUBLIC_BASE_PATH'])/"
Write-Host ""
Write-Host "SIDPB instalado e no ar: $site" -ForegroundColor Green
Write-Host "Painel do Keycloak: $($cfg['KEYCLOAK_PUBLIC_URL'])/admin/"
Write-Host "Use as mesmas contas do computador de origem (as sessões não vêm junto: entre de novo)."
Write-Host "Daqui em diante: INICIAR.cmd liga, PARAR.cmd desliga."
if (-not $NaoAbrirNavegador) { Start-Process $site }
