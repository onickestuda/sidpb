@echo off
rem SIDPB - desliga o sistema (os dados ficam guardados).
cd /d "%~dp0"
docker compose stop
pause
