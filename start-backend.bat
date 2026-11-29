@echo off
set "JAVA_HOME=%LOCALAPPDATA%\Programs\Java\jdk-25"
cd /d "%~dp0backend"
echo Starting FleetOps Spring Boot Backend on http://localhost:8080...
mvn spring-boot:run -o
pause
