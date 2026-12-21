$ErrorActionPreference = 'Continue'
$repoRoot = Resolve-Path (Join-Path $PSScriptRoot '..\..')
$gradlew = Join-Path $repoRoot 'gradlew.bat'
$logDir = Join-Path $repoRoot 'build\logs'
if (-not (Test-Path $logDir)) {
  New-Item -ItemType Directory -Path $logDir -Force | Out-Null
}
$logFile = Join-Path $logDir 'gradle-last.log'

# Use raw $args (no param block) so flags like --info, --debug, --warning-mode pass through untouched
$finalArgs = @($args)
if ($finalArgs -notcontains '--console=plain' -and $finalArgs -notcontains '--console=rich' -and $finalArgs -notcontains '--console=auto') {
  $finalArgs = @('--console=plain') + $finalArgs
}

$mutex = New-Object System.Threading.Mutex($false, 'Global\GitGoodGradleLock')
$acquired = $false
try {
  try {
    $acquired = $mutex.WaitOne(0)
    if (-not $acquired) {
      Write-Host '[gradle-safe] Waiting for another Gradle invocation to release Global\GitGoodGradleLock...'
      $acquired = $mutex.WaitOne([TimeSpan]::FromMinutes(10))
    }
  } catch [System.Threading.AbandonedMutexException] {
    $acquired = $true
  }

  if (-not $acquired) {
    Write-Error '[gradle-safe] Timed out after 10 minutes waiting for Gradle lock.'
    exit 1
  }

  Push-Location $repoRoot
  try {
    $skipPattern = '^> Task .* (UP-TO-DATE|SKIPPED|NO-SOURCE|FROM-CACHE)$'
    $suppressed = 0
    & $gradlew @finalArgs 2>&1 | Tee-Object -FilePath $logFile | ForEach-Object {
      $line = "$_"
      if ($line -match $skipPattern) {
        $suppressed++
      } else {
        Write-Output $line
      }
    }
    $exitCode = $LASTEXITCODE
    if ($suppressed -gt 0) {
      Write-Output "[gradle-safe] Filtered $suppressed UP-TO-DATE/SKIPPED/NO-SOURCE/FROM-CACHE task lines. Full log: build/logs/gradle-last.log"
    }
    exit $exitCode
  } finally {
    Pop-Location
  }
} finally {
  if ($acquired) {
    $mutex.ReleaseMutex()
  }
  $mutex.Dispose()
}
