@echo off
rem SIDPB - instala o pacote de transferencia (primeira vez). Precisa do Docker Desktop aberto.
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0deploy\instalar.ps1"
pause
