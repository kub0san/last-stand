# cw.ps1 - call a Craftwire MCP tool over HTTP (for headless G4/G5 test agents).
# Usage: .\cw.ps1 -Tool list_instances
#        .\cw.ps1 -Tool chat -ArgsJson '{"instance":"client-1","action":"command","text":"laststand join"}'
# Reuses one MCP session (cached in %TEMP%\opencode\cw-session.txt) so repeated calls
# do not exhaust the hub's session limit (craftwire serve keeps sessions until idle timeout).
param(
  [Parameter(Mandatory = $true)][string]$Tool,
  [string]$ArgsJson = '{}'
)
$ErrorActionPreference = 'Stop'
$cfg = Get-Content 'C:\Projects\.opencode\opencode.json' -Raw | ConvertFrom-Json
$auth = $cfg.mcp.servers.craftwire.headers.Authorization
$url = $cfg.mcp.servers.craftwire.url
$headers = @{ 'Accept' = 'application/json, text/event-stream'; 'Authorization' = $auth; 'Content-Type' = 'application/json' }
$sessionFile = Join-Path $env:TEMP 'opencode\cw-session.txt'
function Post($obj, $sid) {
  $h = $headers.Clone()
  if ($sid) { $h['Mcp-Session-Id'] = $sid }
  $tmp = Join-Path $env:TEMP 'opencode\cw-req.json'
  ($obj | ConvertTo-Json -Depth 20 -Compress) | Set-Content -Path $tmp -NoNewline -Encoding UTF8
  $res = curl.exe -s -i -X POST $url -H "Accept: $($h['Accept'])" -H "Authorization: $($h['Authorization'])" -H 'Content-Type: application/json' $(if ($sid) { @('-H', "Mcp-Session-Id: $sid") }) --data-binary "@$tmp"
  $sidMatch = $res | Select-String -Pattern '(?i)^mcp-session-id:\s*(\S+)' | Select-Object -First 1
  $sidOut = if ($sidMatch) { $sidMatch.Matches[0].Groups[1].Value } else { '' }
  $data = ($res | Where-Object { $_ -like 'data: *' } | Select-Object -First 1) -replace '^data:\s*', ''
  return @{ sid = $sidOut; data = $data }
}
function New-Session {
  $init = Post @{ jsonrpc = '2.0'; id = 1; method = 'initialize'; params = @{ protocolVersion = '2025-03-26'; capabilities = @{}; clientInfo = @{ name = 'ls-tester'; version = '1' } } } $null
  if (-not $init.sid) { throw "initialize failed: $($init.data)" }
  $init.sid | Set-Content -Path $sessionFile -NoNewline
  # complete the handshake
  Post @{ jsonrpc = '2.0'; method = 'notifications/initialized' } $init.sid | Out-Null
  return $init.sid
}
$sid = if (Test-Path $sessionFile) { (Get-Content $sessionFile -Raw).Trim() } else { '' }
if (-not $sid) { $sid = New-Session }
$callArgs = @{ jsonrpc = '2.0'; id = 2; method = 'tools/call'; params = @{ name = $Tool; arguments = ($ArgsJson | ConvertFrom-Json) } }
$call = Post $callArgs $sid
if (-not $call.data) {
  # cached session may have expired: start a fresh one and retry once
  $sid = New-Session
  $call = Post $callArgs $sid
}
if (-not $call.data) { throw "tools/call failed: $($call)" }
$parsed = $call.data | ConvertFrom-Json
if ($parsed.error) { throw ($parsed.error | ConvertTo-Json -Compress) }
if ($parsed.result.isError) { throw ($parsed.result.content | ConvertTo-Json -Compress) }
$parsed.result.content | ForEach-Object { if ($_.text) { $_.text } else { $_ | ConvertTo-Json -Compress } }
