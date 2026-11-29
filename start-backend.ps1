$env:JAVA_HOME = "$env:LOCALAPPDATA\Programs\Java\jdk-25"
Set-Location -Path "$PSScriptRoot\backend"
Write-Host "Starting FleetOps Spring Boot Backend on http://localhost:8080..." -ForegroundColor Cyan
mvn spring-boot:run -o
