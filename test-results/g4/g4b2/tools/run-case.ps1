# run-case.ps1 (G4b2) - drive one case from a scenario file and record evidence.
# Usage: .\run-case.ps1 -Scenario ..\scenarios\g408.txt -Log ..\logs\g408.log
# Appends to -Log, so several scenario parts can share one case log.
# Scenario verbs:
#   SRV <server command>                 run on the mctest server console, capture log output
#   CLIENT <instance> <tool> <json>      run a Craftwire MCP tool through cw.ps1
#   SNAP <player> [label]                data-get Pos/Rotation/gamemode/Health/food/slot/Inventory/equipment
#   SNAPF <player> [label]               data-get Pos/Health/playerGameType/attributes
#   GET <player> <nbt...>                data-get one or more NBT queries (300 ms apart)
#   HUD <instance>                      hud_read
#   STATE <instance>                    player_state
#   GUI <instance>                      gui_read
#   GUIACT <instance> <json>             gui_action
#   JS <instance> <jsfile>               client_eval a JS file (prepends ls-helper when first line is //@helper)
#   SHOT <instance> <path> [hud] [chat]  screenshot to savePath (hud/chat default true)
#   CHATREAD <instance> [limit]          chat read
#   CHATCMD <instance> <command>         chat command (no leading slash needed)
#   LOG <text>                          append a note to the evidence log
#   SLEEP <ms>
#   WAITLOG <timeoutMs> <regex>          poll the server log until the regex matches
#   EVERY <intervalMs> <count> <command> repeat a server command
param(
  [Parameter(Mandatory = $true)][string]$Scenario,
  [Parameter(Mandatory = $true)][string]$Log
)
$ErrorActionPreference = 'Stop'
$serverId = '1fe89678d3323bf9e55fdca7eca6ddeb'
$logPath = Join-Path $env:LOCALAPPDATA "mctest\instances\$serverId\server\logs\latest.log"
$cw = 'C:\Projects\last-stand\test-results\g4\tools\cw.ps1'
$mctest = 'C:\Tools\mctest\mctest.exe'
$helper = 'C:\Projects\last-stand\test-results\g4\g4a\js\ls-helper.js'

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
function Srv([string]$cmd) {
  Log-Line ">>> $cmd"
  & $mctest server console $serverId $cmd | Out-Null
  Start-Sleep -Milliseconds 850
  Save-New (Drain)
}
function Get-Data([string[]]$queries) {
  foreach ($q in $queries) {
    Log-Line ">>> data get entity $q"
    & $mctest server console $serverId "data get entity $q" | Out-Null
    Start-Sleep -Milliseconds 500
    Save-New (Drain)
  }
}
function Cw([string]$instance, [string]$tool, [string]$argsJson) {
  Log-Line ">>> CLIENT $instance $tool $argsJson"
  $out = & $cw -Tool $tool -ArgsJson $argsJson 2>&1
  Log-Line "    $out"
}

Log-Line "########## SCENARIO $Scenario  $(Get-Date -Format 'yyyy-MM-dd HH:mm:ss')"
$start = Get-Date
foreach ($raw in Get-Content -LiteralPath $Scenario) {
  $line = $raw.TrimEnd()
  if ($line -match '^\s*$' -or $line -match '^\s*#') { Log-Line $line; continue }
  $idx = $line.IndexOf(' ')
  if ($idx -lt 0) { $verb = $line; $rest = '' } else { $verb = $line.Substring(0, $idx); $rest = $line.Substring($idx + 1) }
  switch ($verb.ToUpper()) {
    'SRV' { Srv $rest }
    'CLIENT' {
      $parts = $rest -split ' ', 3
      Cw $parts[0] $parts[1] $parts[2]
    }
    'SNAP' {
      $parts = $rest -split ' ', 2
      $player = $parts[0]
      $label = if ($parts.Count -gt 1) { $parts[1] } else { $player }
      Log-Line "----- SNAPSHOT $label ($player) -----"
      Get-Data @('Pos', 'Rotation', 'playerGameType', 'Health', 'foodLevel', 'SelectedItemSlot', 'Inventory', 'equipment' | ForEach-Object { "$player $_" })
    }
    'SNAPF' {
      $parts = $rest -split ' ', 2
      $player = $parts[0]
      $label = if ($parts.Count -gt 1) { $parts[1] } else { $player }
      Log-Line "----- SNAPSHOT $label ($player) -----"
      Get-Data @('Pos', 'Health', 'playerGameType', 'attributes' | ForEach-Object { "$player $_" })
    }
    'GET' {
      $parts = $rest -split ' ', 2
      Get-Data @($parts[1] -split ' \| ' | ForEach-Object { "$($parts[0]) $_" })
    }
    'HUD' { Cw $rest 'hud_read' (@{ instance = $rest } | ConvertTo-Json -Compress) }
    'STATE' { Cw $rest 'player_state' (@{ instance = $rest } | ConvertTo-Json -Compress) }
    'GUI' { Cw $rest 'gui_read' (@{ instance = $rest } | ConvertTo-Json -Compress) }
    'GUIACT' {
      $parts = $rest -split ' ', 2
      $obj = $parts[1] | ConvertFrom-Json
      $obj | Add-Member -NotePropertyName instance -NotePropertyValue $parts[0] -Force
      Cw $parts[0] 'gui_action' ($obj | ConvertTo-Json -Compress -Depth 10)
    }
    'JS' {
      $parts = $rest -split ' ', 2
      $code = [string](Get-Content -LiteralPath $parts[1] -Raw)
      if ($code -match '^//@helper') { $code = [string](Get-Content -LiteralPath $helper -Raw) + "`n" + $code }
      Cw $parts[0] 'client_eval' (@{ instance = $parts[0]; code = $code } | ConvertTo-Json -Compress)
    }
    'SHOT' {
      $parts = $rest -split ' '
      $hud = if ($parts.Count -gt 2) { $parts[2] -ne 'nohud' } else { $true }
      $chat = if ($parts.Count -gt 3) { $parts[3] -ne 'nochat' } else { $true }
      Log-Line ">>> SCREENSHOT $($parts[1]) hud=$hud chat=$chat"
      $shotOut = & $cw -Tool screenshot -ArgsJson (@{ instance = $parts[0]; savePath = $parts[1]; hud = $hud; chat = $chat; maxSize = 1280 } | ConvertTo-Json -Compress) 2>&1
      $saved = [regex]::Match([string]$shotOut, '"savedPath":"([^"]+)"')
      $meta = [regex]::Match([string]$shotOut, '\{"width":\d+,"height":\d+,"fullWidth":\d+,"fullHeight":\d+\}')
      if ($saved.Success) { Log-Line "    saved: $($saved.Groups[1].Value) $($meta.Value)" }
      else { Log-Line "    FAILED: $shotOut" }
    }
    'CHATREAD' {
      $parts = $rest -split ' ', 2
      $limit = if ($parts.Count -gt 1) { [int]$parts[1] } else { 20 }
      Cw $parts[0] 'chat' (@{ instance = $parts[0]; action = 'read'; limit = $limit } | ConvertTo-Json -Compress)
    }
    'CHATCMD' {
      $parts = $rest -split ' ', 2
      Cw $parts[0] 'chat' (@{ instance = $parts[0]; action = 'command'; text = ('/' + $parts[1]) } | ConvertTo-Json -Compress)
    }
    'LOG' { Log-Line "--- NOTE: $rest" }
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
        (Drain) | Where-Object { $_ -notmatch 'Killed|No entity was found' } | ForEach-Object { Log-Line "    $_" }
      }
      Log-Line "--- EVERY done: $times x '$cmd'"
    }
    default { Log-Line "!!! unknown verb $verb" }
  }
}
Log-Line "########## DONE $Scenario in $([int]((Get-Date) - $start).TotalSeconds)s"
