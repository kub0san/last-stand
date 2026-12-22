# list-tools.ps1 - dump Craftwire MCP tool schemas (tools/list) through the cached session.
param([string]$Filter = '')
$ErrorActionPreference = 'Stop'
$cfg = Get-Content 'C:\Projects\.opencode\opencode.json' -Raw | ConvertFrom-Json
$auth = $cfg.mcp.servers.craftwire.headers.Authorization
$url = $cfg.mcp.servers.craftwire.url
$sessionFile = Join-Path $env:TEMP 'opencode\cw-session.txt'
function Post($obj, $sid) {
  $h = @{ 'Accept' = 'application/json, text/event-stream'; 'Authorization' = $auth; 'Content-Type' = 'application/json' }
  $tmp = Join-Path $env:TEMP 'opencode\cw-req.json'
  ($obj | ConvertTo-Json -Depth 20 -Compress) | Set-Content -Path $tmp -NoNewline -Encoding UTF8
  $res = curl.exe -s -i -X POST $url -H "Accept: $($h['Accept'])" -H "Authorization: $($h['Authorization'])" -H 'Content-Type: application/json' $(if ($sid) { @('-H', "Mcp-Session-Id: $sid") }) --data-binary "@$tmp"
  $sidMatch = $res | Select-String -Pattern '(?i)^mcp-session-id:\s*(\S+)' | Select-Object -First 1
  $sidOut = if ($sidMatch) { $sidMatch.Matches[0].Groups[1].Value } else { '' }
  $data = ($res | Where-Object { $_ -like 'data: *' } | Select-Object -First 1) -replace '^data:\s*', ''
  return @{ sid = $sidOut; data = $data }
}
$sid = if (Test-Path $sessionFile) { (Get-Content $sessionFile -Raw).Trim() } else { '' }
if (-not $sid) { throw 'no cached session; run cw.ps1 once first' }
$res = Post @{ jsonrpc = '2.0'; id = 3; method = 'tools/list'; params = @{} } $sid
$parsed = $res.data | ConvertFrom-Json
$tools = $parsed.result.tools
if ($Filter) { $tools = $tools | Where-Object { $_.name -match $Filter } }
foreach ($t in $tools) {
  "### $($t.name)"
  "desc: $($t.description)"
  "schema: $($t.inputSchema | ConvertTo-Json -Depth 20 -Compress)"
  ''
}
