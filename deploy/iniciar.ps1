<#
  SIDPB - liga o sistema (depois de instalado) e abre o navegador.
#>
[CmdletBinding()]
param([switch]$NaoAbrirNavegador)

$ErrorActionPreference = "Stop"
Set-Location (Split-Path -Parent $PSScriptRoot)

& docker info --format "{{.ServerVersion}}" *> $null
if ($LASTEXITCODE -ne 0) { Write-Host "Abra o Docker Desktop, espere ficar 'Engine running' e tente de novo." -ForegroundColor Red; exit 1 }

Write-Host "Ligando o SIDPB (pode levar 1-2 minutos)..." -ForegroundColor Cyan
& docker compose up -d --wait
if ($LASTEXITCODE -ne 0) {
    Write-Host "Algum serviço não ficou saudável. Para ver o motivo: docker compose ps  e  docker compose logs --tail 100" -ForegroundColor Red
    exit 1
}
$origem = ""; $base = ""
foreach ($linha in Get-Content ".env" -Encoding UTF8) {
    if ($linha -match '^AUTH_ORIGIN=(.*)$') { $origem = $Matches[1].Trim() }
    if ($linha -match '^NEXT_PUBLIC_BASE_PATH=(.*)$') { $base = $Matches[1].Trim() }
}
$site = "$origem$base/"
Write-Host "SIDPB no ar: $site" -ForegroundColor Green
if (-not $NaoAbrirNavegador) { Start-Process $site }
