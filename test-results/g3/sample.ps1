# sample.ps1 - send console commands to the mctest LastStand instance and capture
# timestamped new lines from the server's latest.log (evidence for G2).
# Usage:
#   .\sample.ps1 -Instance <id> -Setup "laststand spawn walker 3" -Samples 30 -IntervalSec 2 -Out 01-g2.1.log
param(
  [string]$Instance = "1fe89678d3323bf9e55fdca7eca6ddeb",
  [string[]]$Setup = @(),
  [string[]]$Console = @("laststand status"),
  [int]$Samples = 1,
  [int]$IntervalSec = 2,
  [string]$Out = "$env:TEMP\opencode\samples.log"
)
$Mctest = "C:\Tools\mctest\mctest.exe"
$Log = "$env:LOCALAPPDATA\mctest\instances\$Instance\server\logs\latest.log"
function Send([string]$c) { & $Mctest server console $Instance $c | Out-Null }
$offset = (Get-Content $Log).Count
"# sample.ps1 at $(Get-Date -Format 'yyyy-MM-dd HH:mm:ss') instance=$Instance" | Out-File -Append $Out
foreach ($c in (($Setup -join ';') -split ';' | Where-Object { $_ })) {
  "# setup: $c" | Out-File -Append $Out
  Send $c
  Start-Sleep -Milliseconds 500
}
$sw = [System.Diagnostics.Stopwatch]::StartNew()
for ($i = 0; $i -lt $Samples; $i++) {
  foreach ($c in (($Console -join ';') -split ';' | Where-Object { $_ })) { Send $c }
  Start-Sleep -Seconds $IntervalSec
  $lines = Get-Content $Log
  $new = if ($lines.Count -gt $offset) { $lines[$offset..($lines.Count - 1)] } else { @() }
  $offset = $lines.Count
  $new | Where-Object { $_ -notmatch '^\s*$' } | ForEach-Object {
    "[t+{0,5:n1}s] {1}" -f $sw.Elapsed.TotalSeconds, $_
  } | Out-File -Append $Out
}
"# end at $(Get-Date -Format 'yyyy-MM-dd HH:mm:ss')" | Out-File -Append $Out
Get-Content $Out
