# deploy-via.ps1 - install ViaVersion + ViaBackwards on the mctest LastStand instance
# and restart it so qcart's 1.21.11 client can connect to the 26.3 server.
param(
  [string]$Instance = "1fe89678d3323bf9e55fdca7eca6ddeb",
  [string]$Src = "C:\Users\marcus panget\AppData\Local\Temp\opencode\via"
)
$ErrorActionPreference = 'Stop'
$Mctest = 'C:\Tools\mctest\mctest.exe'
$ServerDir = "$env:LOCALAPPDATA\mctest\instances\$Instance\server"
$PluginsDir = Join-Path $ServerDir 'plugins'
$Log = Join-Path $ServerDir 'logs\latest.log'

foreach ($jar in @('ViaVersion-5.13.2.jar', 'ViaBackwards-5.13.2.jar')) {
  Copy-Item (Join-Path $Src $jar) (Join-Path $PluginsDir $jar) -Force
  $h = (Get-FileHash (Join-Path $PluginsDir $jar) -Algorithm SHA256).Hash
  Write-Output "installed $jar sha256=$h"
}

& $Mctest server stop $Instance
Start-Sleep -Seconds 3
& $Mctest server start $Instance

$deadline = (Get-Date).AddSeconds(180)
$ready = $false
while ((Get-Date) -lt $deadline) {
  Start-Sleep -Seconds 3
  $state = (& $Mctest server list) | Select-String -Pattern $Instance
  $rec = Get-Content "$env:LOCALAPPDATA\mctest\instances\$Instance\readiness.json" -Raw -ErrorAction SilentlyContinue
  if ($rec -and $rec -match '"state"\s*:\s*"READY"') { $ready = $true; break }
}
Write-Output "READY=$ready"
if (Test-Path $Log) {
  Get-Content $Log | Select-String -Pattern 'ViaVersion|ViaBackwards|LastStand|Done \(' | Select-Object -Last 25
}
