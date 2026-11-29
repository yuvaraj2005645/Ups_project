$env:PATH = "C:\nvm4w\nodejs;$env:PATH"
Set-Location -Path "$PSScriptRoot\frontend"
Write-Host "Starting FleetOps Frontend on http://localhost:5173..." -ForegroundColor Cyan
npm run dev
