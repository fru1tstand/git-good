$ErrorActionPreference = 'Stop'
$repoRoot = Resolve-Path (Join-Path $PSScriptRoot '..\..')
$simBat = Join-Path $repoRoot 'tools\sim\build\install\sim\bin\sim.bat'
$gradleSafe = Join-Path $PSScriptRoot 'gradle-safe.ps1'

# Use raw $args (no param block) so flags like --out, --debug, --verbose pass through untouched
$rebuild = $false
$simArgs = @()
foreach ($a in $args) {
  if ($a -eq '--rebuild' -or $a -eq '-Rebuild') {
    $rebuild = $true
  } else {
    $simArgs += $a
  }
}

function Test-SimDistStale {
  if ($rebuild -or -not (Test-Path $simBat)) { return $true }
  $distTime = (Get-Item $simBat).LastWriteTimeUtc
  $watchRoots = @(
    'tools\sim\src', 'tools\sim\build.gradle.kts',
    'core\model\src', 'core\contracts\src', 'core\domain\src', 'core\testing\src',
    'engine'
  )
  foreach ($rel in $watchRoots) {
    $full = Join-Path $repoRoot $rel
    if (-not (Test-Path $full)) { continue }
    $newer = Get-ChildItem -Path $full -Recurse -File -ErrorAction SilentlyContinue |
      Where-Object { $_.FullName -notmatch '\\(build|\.gradle)\\' -and $_.LastWriteTimeUtc -gt $distTime } |
      Select-Object -First 1
    if ($null -ne $newer) { return $true }
  }
  return $false
}

Push-Location $repoRoot
try {
  if (Test-SimDistStale) {
    Write-Host '[sim] Installing :tools:sim distribution (one-time or after code change)...'
    & $gradleSafe :tools:sim:installDist
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
  }

  $catalogPath = Join-Path $repoRoot 'core\database\src\main\assets\catalog\curated_exercises.json'
  $env:SIM_OPTS = "-Dgitgood.catalog.path=$catalogPath"
  & $simBat @simArgs
  exit $LASTEXITCODE
} finally {
  Pop-Location
}
