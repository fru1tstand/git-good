param(
  [string]$PluginTargetDir = (Join-Path $env:USERPROFILE '.gemini\config\plugins\gitgood-lab'),
  [switch]$SkipBuild
)

$ErrorActionPreference = 'Stop'
$reviewerRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$repoRoot = (Resolve-Path (Join-Path $reviewerRoot '..\..')).Path

if (-not $SkipBuild) {
  Push-Location $reviewerRoot
  try {
    & node 'scripts/build-app.mjs'
    if ($LASTEXITCODE -ne 0) {
      throw "build-app.mjs failed with exit code $LASTEXITCODE"
    }
  } finally {
    Pop-Location
  }
}

$distHtml = Join-Path $reviewerRoot 'dist\app.html'
if (-not (Test-Path $distHtml)) {
  throw "Expected built MCP App HTML at $distHtml"
}

$assetsDir = Join-Path $PluginTargetDir 'assets'
$skillDir = Join-Path $PluginTargetDir 'skills\gitgood-beta-loop'
New-Item -ItemType Directory -Force -Path $PluginTargetDir, $assetsDir, $skillDir | Out-Null

Copy-Item -Force (Join-Path $reviewerRoot 'plugin\plugin.json') (Join-Path $PluginTargetDir 'plugin.json')
Copy-Item -Force (Join-Path $reviewerRoot 'plugin\assets\logo.svg') (Join-Path $assetsDir 'logo.svg')
Copy-Item -Force (Join-Path $reviewerRoot 'plugin\skills\gitgood-beta-loop\SKILL.md') (Join-Path $skillDir 'SKILL.md')

$repoForward = $repoRoot.Replace('\', '/')
$serverForward = (Join-Path $reviewerRoot 'mcp-server.mjs').Replace('\', '/')

$mcpConfig = [ordered]@{
  mcpServers = [ordered]@{
    'gitgood-lab' = [ordered]@{
      command = 'node'
      args    = @($serverForward)
      env     = [ordered]@{
        GITGOOD_REPO_ROOT = $repoForward
      }
    }
  }
}

$mcpConfigJson = ($mcpConfig | ConvertTo-Json -Depth 5) + "`n"
$mcpConfigPath = Join-Path $PluginTargetDir 'mcp_config.json'
$utf8NoBom = [System.Text.UTF8Encoding]::new($false)
[System.IO.File]::WriteAllText($mcpConfigPath, $mcpConfigJson, $utf8NoBom)

Write-Output "Installed Git Good Lab plugin bundle to: $PluginTargetDir"
Write-Output "  - plugin.json"
Write-Output "  - mcp_config.json (server: $serverForward)"
Write-Output "  - assets/logo.svg"
Write-Output "  - skills/gitgood-beta-loop/SKILL.md"
