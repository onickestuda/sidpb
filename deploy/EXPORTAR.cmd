@echo off
rem SIDPB - gera o pacote de transferencia (rode com o sistema ligado).
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0exportar.ps1"
pause
