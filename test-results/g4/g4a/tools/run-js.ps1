# run-js.ps1 - send a JS file to Craftwire client_eval via cw.ps1
# Usage: .\run-js.ps1 -Instance client-1 -File ..\js\probe.js
param(
  [Parameter(Mandatory = $true)][string]$Instance,
  [Parameter(Mandatory = $true)][string]$File
)
$ErrorActionPreference = 'Stop'
$code = [string](Get-Content -LiteralPath $File -Raw)
$argsJson = @{ instance = $Instance; code = $code } | ConvertTo-Json -Compress
& 'C:\Projects\last-stand\test-results\g4\tools\cw.ps1' -Tool client_eval -ArgsJson $argsJson
