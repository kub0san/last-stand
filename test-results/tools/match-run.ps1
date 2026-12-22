# match-run.ps1 - drive one LastStand match on the mctest instance and record evidence.
# Usage:
#   .\match-run.ps1 -Clients AgentView,AgentView2,AgentView3,AgentView4 -Tag g51 -MaxMinutes 45
#   .\match-run.ps1 -Clients ... -Tag g51-assisted -Assist -MaxMinutes 60
# -Assist: admin kills zombies and skips days so all 15 nights run (coverage run, not a real playthrough).
param(
  [string]$Instance = "1fe89678d3323bf9e55fdca7eca6ddeb",
  [string[]]$Clients = @(),
  [string]$Tag = "run",
  [int]$MaxMinutes = 45,
  [switch]$Assist
)
$ErrorActionPreference = 'Stop'
$Mctest = 'C:\Tools\mctest\mctest.exe'
$Base = "$env:LOCALAPPDATA\mctest\instances\$Instance"
$Log = Join-Path $Base 'server\logs\latest.log'
$Out = "C:\Projects\last-stand\test-results\g5\$Tag"
New-Item -ItemType Directory -Force -Path $Out | Out-Null
$Cw = "C:\Projects\last-stand\test-results\g4\tools\cw.ps1"

function Console([string]$cmd) { & $Mctest server console $Instance $cmd | Out-Null }
function Cw([string]$tool, [string]$json) { & $Cw -Tool $tool -ArgsJson $json }
function Tail([int]$n) { Get-Content $Log -Tail $n -ErrorAction SilentlyContinue }

# Fresh state
Console "laststand stop"
Start-Sleep -Seconds 1
Console "laststand reset"
Start-Sleep -Seconds 1
Console "laststand testmap"
Start-Sleep -Seconds 2

# Clients: survival + join (verify each join landed in the log, retry once)
foreach ($c in $Clients) {
  Console "minecraft:gamemode survival $c"
  Start-Sleep -Milliseconds 300
  $joined = $false
  for ($try = 1; $try -le 2 -and -not $joined; $try++) {
    try { Cw 'chat' ("{`"instance`":`"$c`",`"action`":`"command`",`"text`":`"laststand join`"}") | Out-Null } catch { "cw join error ${c}: $_" | Out-File -Append "$Out\run.log" }
    Start-Sleep -Milliseconds 900
    if (Tail 8 | Select-String -SimpleMatch "$c issued server command: /laststand join") { $joined = $true }
  }
  "join $c = $joined" | Tee-Object -Append "$Out\run.log"
}
Start-Sleep -Seconds 2

# Open the match
Console "laststand start"
$started = Get-Date
"START $($started.ToString('HH:mm:ss')) tag=$Tag clients=$($Clients -join ',') assist=$Assist" | Tee-Object -Append "$Out\run.log"

$logPos = (Get-Item $Log).Length
$lastSample = Get-Date
$lastKill = Get-Date
$lastSkip = Get-Date
$ended = $false
$deadline = $started.AddMinutes($MaxMinutes)

while ((Get-Date) -lt $deadline -and -not $ended) {
  Start-Sleep -Seconds 5
  $fs = [System.IO.File]::Open($Log, 'Open', 'Read', 'ReadWrite')
  try {
    $fs.Seek($logPos, 'Begin') | Out-Null
    $reader = New-Object System.IO.StreamReader($fs)
    $chunk = $reader.ReadToEnd()
    $logPos = $fs.Position
    $reader.Dispose()
  } finally { $fs.Dispose() }
  if ($chunk) { $chunk | Out-File -Append -Encoding utf8 "$Out\night.log" }
  foreach ($line in ($chunk -split "`n")) {
    if ($line -match 'Game over|You survived') { $ended = $true }
  }
  if (((Get-Date) - $lastSample).TotalSeconds -ge 10) {
    $lastSample = Get-Date
    Console "laststand status"
    Console "mspt"
    Start-Sleep -Milliseconds 500
    "[$((Get-Date).ToString('HH:mm:ss'))] $((Tail 6 | Where-Object { $_ -match 'phase=|placed=|Server tick times|avg' } | ForEach-Object { $_.Trim() }) -join ' | ')" | Out-File -Append "$Out\samples.log"
  }
  if ($Assist) {
    if (((Get-Date) - $lastKill).TotalSeconds -ge 4) { $lastKill = Get-Date; Console "minecraft:kill @e[type=zombie]" }
    if (((Get-Date) - $lastSkip).TotalSeconds -ge 12) { $lastSkip = Get-Date; Console "laststand skip" }
  }
}

"END $((Get-Date).ToString('HH:mm:ss')) elapsed=$([int]((Get-Date) - $started).TotalSeconds)s ended=$ended" | Tee-Object -Append "$Out\run.log"
Console "laststand status"
Start-Sleep -Milliseconds 500
Tail 4 | Out-File -Append "$Out\samples.log"

# --- summary from the night log ---
$summary = New-Object System.Collections.Generic.List[string]
$nightStart = $null
foreach ($l in (Get-Content "$Out\night.log" -ErrorAction SilentlyContinue)) {
  $ts = if ($l -match '^\[(\d\d:\d\d:\d\d)\]') { $Matches[1] } else { '' }
  if ($l -match 'Night (\d+): (\d+) zombies') {
    $nightStart = @{ n = [int]$Matches[1]; t = $ts }
    $summary.Add("NIGHT $($Matches[1]) zombies=$($Matches[2]) at $ts")
  } elseif ($l -match 'Dawn' -and $nightStart) {
    $secs = [int](([datetime]::ParseExact($ts, 'HH:mm:ss', $null)) - ([datetime]::ParseExact($nightStart.t, 'HH:mm:ss', $null))).TotalSeconds
    $summary.Add("DAWN after night $($nightStart.n): ${secs}s")
    $nightStart = $null
  } elseif ($l -match 'is down\.') { $summary.Add("DOWN $($l.Trim())") }
  elseif ($l -match 'straggler|Straggler|removed') { $summary.Add("STRAGGLER $($l.Trim())") }
  elseif ($l -match 'Game over|You survived') { $summary.Add("MATCH END $($l.Trim())") }
}
$summary | Out-File "$Out\summary.txt"
$summary | Select-Object -First 80