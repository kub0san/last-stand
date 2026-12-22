# run-case.ps1 - drive one G4b1 case from a scenario file and record evidence.
# Usage: .\run-case.ps1 -Scenario ..\scenarios\g44.txt -Log ..\logs\g44-join-start-stop.log
# Scenario verbs:
#   SRV <server command>                 run on the mctest server console, capture log output
#   CLIENT <instance> <tool> <json>      run a Craftwire MCP tool through cw.ps1, capture response
#   SNAP <player> [label]                data-get Pos/Rotation/gamemode/Health/food/slot/Inventory
#   SLEEP <ms>
#   WAITLOG <regex> <timeoutMs>          poll the server log until the regex matches
#   EVERY <intervalMs> <count> <command> repeat a server command
# Lines starting with # are copied to the evidence log.
param(
  [Parameter(Mandatory = $true)][string]$Scenario,
  [Parameter(Mandatory = $true)][string]$Log
)
$ErrorActionPreference = 'Stop'
$serverId = '1fe89678d3323bf9e55fdca7eca6ddeb'
$logPath = Join-Path $env:LOCALAPPDATA "mctest\instances\$serverId\server\logs\latest.log"
$cw = 'C:\Projects\last-stand\test-results\g4\tools\cw.ps1'
$mctest = 'C:\Tools\mctest\mctest.exe'

function Log-Line([string]$s) { Add-Content -LiteralPath $Log -Value $s }
function Read-LogLines {
  for ($i = 0; $i -lt 5; $i++) {
    try { return @(Get-Content -LiteralPath $logPath) } catch { Start-Sleep -Milliseconds 200 }
  }
  throw "cannot read $logPath"
}
$script:logCount = (Read-LogLines).Count

function Drain {
  $lines = Read-LogLines
  if ($lines.Count -lt $script:logCount) { $script:logCount = 0 }  # log rotated/truncated
  $new = @()
  if ($lines.Count -gt $script:logCount) {
    $new = @($lines[$script:logCount..($lines.Count - 1)])
    $script:logCount = $lines.Count
  }
  return $new
}
function Save-New([object[]]$new) {
  if ($new.Count -eq 0) { Log-Line '    (no log output)' }
  else { $new | ForEach-Object { Log-Line "    $_" } }
}

Log-Line "########## SCENARIO $Scenario  $(Get-Date -Format 'yyyy-MM-dd HH:mm:ss')"
$start = Get-Date
foreach ($raw in Get-Content -LiteralPath $Scenario) {
  $line = $raw.TrimEnd()
  if ($line -match '^\s*$' -or $line -match '^\s*#') { Log-Line $line; continue }
  $idx = $line.IndexOf(' ')
  if ($idx -lt 0) { $verb = $line; $rest = '' } else { $verb = $line.Substring(0, $idx); $rest = $line.Substring($idx + 1) }
  switch ($verb.ToUpper()) {
    'SRV' {
      Log-Line ">>> $rest"
      & $mctest server console $serverId $rest | Out-Null
      Start-Sleep -Milliseconds 850
      Save-New (Drain)
    }
    'CLIENT' {
      $parts = $rest -split ' ', 3
      Log-Line ">>> CLIENT $($parts[0]) $($parts[1]) $($parts[2])"
      $out = & $cw -Tool $parts[1] -ArgsJson $parts[2] 2>&1
      Log-Line "    $out"
    }
    'SNAP' {
      $parts = $rest -split ' ', 2
      $player = $parts[0]
      $label = if ($parts.Count -gt 1) { $parts[1] } else { $player }
      Log-Line "----- SNAPSHOT $label ($player) -----"
      foreach ($q in @('Pos', 'Rotation', 'playerGameType', 'Health', 'foodLevel', 'SelectedItemSlot', 'Inventory', 'equipment')) {
        Log-Line ">>> data get entity $player $q"
        & $mctest server console $serverId "data get entity $player $q" | Out-Null
        Start-Sleep -Milliseconds 700
        Save-New (Drain)
      }
    }
    'SLEEP' { Log-Line "--- sleep $rest ms"; Start-Sleep -Milliseconds ([int]$rest) }
    'WAITLOG' {
      $parts = $rest -split ' ', 2
      $timeout = [int]$parts[0]
      $pattern = $parts[1]
      $sw = [System.Diagnostics.Stopwatch]::StartNew()
      $matched = $false
      while ($sw.ElapsedMilliseconds -lt $timeout) {
        foreach ($l in (Drain)) { Log-Line "    $l"; if ($l -match $pattern) { $matched = $true } }
        if ($matched) { break }
        Start-Sleep -Milliseconds 400
      }
      Log-Line "--- WAITLOG '$pattern' matched=$matched after $($sw.ElapsedMilliseconds) ms"
    }
    'EVERY' {
      $parts = $rest -split ' ', 3
      $interval = [int]$parts[0]
      $times = [int]$parts[1]
      $cmd = $parts[2]
      for ($i = 0; $i -lt $times; $i++) {
        & $mctest server console $serverId $cmd | Out-Null
        Start-Sleep -Milliseconds $interval
        (Drain) | Where-Object { $_ -notmatch 'Killed' } | ForEach-Object { Log-Line "    $_" }
      }
      Log-Line "--- EVERY done: $times x '$cmd'"
    }
    default { Log-Line "!!! unknown verb $verb" }
  }
}
Log-Line "########## DONE $Scenario in $([int]((Get-Date) - $start).TotalSeconds)s"

