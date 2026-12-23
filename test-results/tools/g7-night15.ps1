# g7-night15.ps1 - rush a match to night 15 with the joined clients, then sample mspt/tps under load.
param(
  [string]$Instance = "1fe89678d3323bf9e55fdca7eca6ddeb"
)
$ErrorActionPreference = 'Stop'
$Mctest = 'C:\Tools\mctest\mctest.exe'
$Log = "$env:LOCALAPPDATA\mctest\instances\$Instance\server\logs\latest.log"
$Out = "C:\Projects\last-stand\test-results\g7"
New-Item -ItemType Directory -Force -Path $Out | Out-Null
function Console([string]$cmd) { & $Mctest server console $Instance $cmd | Out-Null }
function LastPhase() { (Get-Content $Log | Select-String -Pattern 'phase=(NIGHT|DAY|WON|LOST|LOBBY) night=(\d+)' | Select-Object -Last 1).Line }

Console "laststand stop"; Start-Sleep -Seconds 1
Console "laststand reset"; Start-Sleep -Seconds 1
Console "laststand testmap"; Start-Sleep -Seconds 2
foreach ($c in 'AgentView','AgentView2','AgentView3','AgentView4') {
  Console "minecraft:gamemode survival $c"
  & 'C:\Projects\last-stand\test-results\g4\tools\cw.ps1' -Tool chat -ArgsJson "{`"instance`":`"$c`",`"action`":`"command`",`"text`":`"laststand join`"}" | Out-Null
  Start-Sleep -Milliseconds 700
}
Start-Sleep -Seconds 2
Console "laststand start"
$deadline = (Get-Date).AddMinutes(12)
$lastSkip = Get-Date
while ((Get-Date) -lt $deadline) {
  Start-Sleep -Seconds 2
  Console "minecraft:kill @e[type=zombie]"
  if (((Get-Date) - $lastSkip).TotalSeconds -ge 8) { $lastSkip = Get-Date; Console "laststand skip" }
  if ((Get-Content $Log -Tail 40 | Select-String -Pattern 'Night 15: \d+ zombies|You survived|Game over')) { break }
}
"reached: $((Get-Content $Log | Select-String -Pattern 'Night 1[0-9]: \d+ zombies|You survived|Game over' | Select-Object -Last 1).Line)" | Out-File -Append "$Out\g7-night15.log"
"== load window (night 15, 4 clients, kills paused)" | Out-File -Append "$Out\g7-night15.log"
for ($i = 0; $i -lt 10; $i++) {
  Console "mspt"; Console "tps"
  Start-Sleep -Seconds 4
}
$lines = Get-Content $Log
$idx = @(); for ($i = 0; $i -lt $lines.Count; $i++) { if ($lines[$i] -match 'Server tick times|TPS from') { $idx += $i } }
$idx | Select-Object -Last 20 | ForEach-Object { $lines[$_] } | Out-File -Append "$Out\g7-night15.log"
Console "laststand status"
Start-Sleep -Milliseconds 400
Get-Content $Log -Tail 3 | Out-File -Append "$Out\g7-night15.log"
Console "laststand stop"
Get-Content "$Out\g7-night15.log" | Select-Object -Last 24
