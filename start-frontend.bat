@echo off
set "PATH=C:\nvm4w\nodejs;%PATH%"
cd /d "%~dp0frontend"
echo Starting FleetOps React Frontend on http://localhost:5173...
call npm run dev
pause
