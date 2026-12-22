# sample.ps1 - console-driven sampling for G6 zombie cases on the mctest instance.
# Sends setup commands, then `laststand status` every IntervalSec and appends the new
# latest.log lines with a [t+..s] stamp to the evidence file.
# Optional early stop: -StopWhenPlacedBelow N (breach: placed count drops below N)
#                      -StopWhenLogMatches 'regex'
param(
  [string]$Instance = "1fe89678d3323bf9e55fdca7eca6ddeb",
  [string[]]$Setup = @(),
  [int]$Samples = 36,
  [int]$IntervalSec = 5,
  [string]$Out = "$env:TEMP\opencode\samples.log",
  [int]$StopWhenPlacedBelow = -1,
  [string]$StopWhenLogMatches = '',
  [string[]]$Console = @('laststand status')
)
$Mctest = "C:\Tools\mctest\mctest.exe"
$Log = "$env:LOCALAPPDATA\mctest\instances\$Instance\server\logs\latest.log"
function Send([string]$c) { & $Mctest server console $Instance $c | Out-Null }
$offset = (Get-Content $Log).Count
"# sample.ps1 at $(Get-Date -Format 'yyyy-MM-dd HH:mm:ss') instance=$Instance" | Out-File -Append $Out
foreach ($c in (($Setup -join ';') -split ';' | Where-Object { $_ })) {
  "# setup $(Get-Date -Format 'HH:mm:ss'): $c" | Out-File -Append $Out
  Send $c
  Start-Sleep -Milliseconds 800
}
$sw = [System.Diagnostics.Stopwatch]::StartNew()
$all = New-Object System.Collections.Generic.List[string]
for ($i = 0; $i -lt $Samples; $i++) {
  foreach ($c in (($Console -join ';') -split ';' | Where-Object { $_ })) { Send $c }
  Start-Sleep -Seconds $IntervalSec
  $lines = Get-Content $Log
  $new = if ($lines.Count -gt $offset) { $lines[$offset..($lines.Count - 1)] } else { @() }
  $offset = $lines.Count
  $new | Where-Object { $_ -notmatch '^\s*$' } | ForEach-Object {
    $stamp = "[t+{0,5:n1}s] {1}" -f $sw.Elapsed.TotalSeconds, $_
    $stamp | Out-File -Append $Out
    $all.Add($_)
  }
  if ($StopWhenLogMatches -and $all.Count -gt 0 -and (($all -join "`n") -match $StopWhenLogMatches)) {
    "# early stop: log matched '$StopWhenLogMatches' at t+$([math]::Round($sw.Elapsed.TotalSeconds,1))s" | Out-File -Append $Out
    break
  }
  if ($StopWhenPlacedBelow -ge 0) {
    $placed = $all | Where-Object { $_ -match 'placed=(\d+) zombies=' } | Select-Object -Last 1
    if ($placed -and ([int]($placed -replace '.*placed=(\d+) zombies=.*', '$1')) -lt $StopWhenPlacedBelow) {
      "# early stop: placed dropped below $StopWhenPlacedBelow at t+$([math]::Round($sw.Elapsed.TotalSeconds,1))s" | Out-File -Append $Out
      break
    }
  }
}
"# end at $(Get-Date -Format 'yyyy-MM-dd HH:mm:ss') after t+$([math]::Round($sw.Elapsed.TotalSeconds,1))s" | Out-File -Append $Out
