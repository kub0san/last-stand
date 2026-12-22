# g46-driver.ps1 - G4.6: enter a match, stop the server, restart, reconnect, snapshot.
# Usage: .\g46-driver.ps1 -Tag g46-run1
param([Parameter(Mandatory = $true)][string]$Tag)
$ErrorActionPreference = 'Continue'
$root = 'C:\Projects\last-stand\test-results\g4\g4b1'
$log = Join-Path $root "logs\$Tag.log"
$serverId = '1fe89678d3323bf9e55fdca7eca6ddeb'
$mctest = 'C:\Tools\mctest\mctest.exe'
$cw = 'C:\Projects\last-stand\test-results\g4\tools\cw.ps1'
$logPath = Join-Path $env:LOCALAPPDATA "mctest\instances\$serverId\server\logs\latest.log"
Remove-Item $log -ErrorAction SilentlyContinue

& (Join-Path $root 'tools\run-case.ps1') -Scenario (Join-Path $root 'scenarios\g46-part1.txt') -Log $log

Add-Content $log ">>> mctest server stop $serverId"
(& $mctest server stop $serverId) 2>&1 | Add-Content $log
Start-Sleep -Seconds 3
Add-Content $log '--- last server log lines before restart ---'
Get-Content $logPath -Tail 40 | Add-Content $log

Add-Content $log ">>> mctest server start $serverId"
(& $mctest server start $serverId) 2>&1 | Add-Content $log
$deadline = (Get-Date).AddSeconds(180)
do { Start-Sleep -Seconds 3; $line = (& $mctest server list | Select-String '1fe89678') } until ($line -match 'READY' -or (Get-Date) -gt $deadline)
Add-Content $log "--- server list: $line"

Add-Content $log '--- reconnect clients ---'
foreach ($u in 'AgentView', 'AgentView2') {
  try { & $cw -Tool client_process -ArgsJson "{`"instance`":`"$u`",`"action`":`"stop`",`"username`":`"$u`"}" 2>&1 | Add-Content $log } catch { Add-Content $log "stop $u failed: $_" }
}
foreach ($u in 'AgentView', 'AgentView2') {
  $out = & $cw -Tool client_process -ArgsJson "{`"instance`":`"$u`",`"action`":`"start`",`"server`":`"127.0.0.1:25567`",`"version`":`"26.3`",`"username`":`"$u`",`"lite`":true}" 2>&1
  try { ($out | ConvertFrom-Json).state | Add-Content $log } catch { $out | Add-Content $log }
}

& (Join-Path $root 'tools\run-case.ps1') -Scenario (Join-Path $root 'scenarios\g46-part2.txt') -Log $log
Write-Host "g46 driver done: $log"
