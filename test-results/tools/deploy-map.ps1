# deploy-map.ps1 - build LastStand, deploy jar + config, restart mctest, load /laststand subwaymap
param(
  [string]$Instance = "1fe89678d3323bf9e55fdca7eca6ddeb",
  [string]$Repo = "C:\Projects\last-stand"
)
$ErrorActionPreference = 'Stop'
$Mctest = 'C:\Tools\mctest\mctest.exe'
$Base = "$env:LOCALAPPDATA\mctest\instances\$Instance"
$ServerDir = Join-Path $Base 'server'
$PluginsDir = Join-Path $ServerDir 'plugins'
$Log = Join-Path $ServerDir 'logs\latest.log'

Write-Output "== build"
Push-Location $Repo
$env:JAVA_HOME = 'C:\Tools\Java\zulu25'
& .\gradlew.bat clean test build --console=plain
Pop-Location
if ($LASTEXITCODE -ne 0) { throw "build failed" }

Write-Output "== deploy jar + config"
Copy-Item (Join-Path $Repo 'build\libs\LastStand-0.1.0.jar') (Join-Path $PluginsDir 'LastStand-0.1.0.jar') -Force
Copy-Item (Join-Path $Repo 'src\main\resources\config.yml') (Join-Path $PluginsDir 'LastStand\config.yml') -Force
Write-Output "jar sha256=$((Get-FileHash (Join-Path $PluginsDir 'LastStand-0.1.0.jar') -Algorithm SHA256).Hash)"

Write-Output "== restart"
& $Mctest server stop $Instance | Out-Null
Start-Sleep -Seconds 4
& $Mctest server start $Instance | Out-Null
$ready = $false
$deadline = (Get-Date).AddSeconds(180)
while ((Get-Date) -lt $deadline) {
  Start-Sleep -Seconds 3
  $rec = Get-Content "$Base\readiness.json" -Raw -ErrorAction SilentlyContinue
  if ($rec -and $rec -match '"state"\s*:\s*"READY"') { $ready = $true; break }
}
Write-Output "READY=$ready"
if (-not $ready) { Get-Content $Log | Select-Object -Last 40; throw "server not READY" }

Write-Output "== load subwaymap"
& $Mctest server console $Instance "laststand subwaymap" | Out-Null
Start-Sleep -Seconds 3
& $Mctest server console $Instance "laststand status" | Out-Null
Start-Sleep -Milliseconds 400
Write-Output "== log tail"
Get-Content $Log | Select-Object -Last 30