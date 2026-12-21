param(
  [string]$Path = '.',
  [int]$MaxLines = 300,
  [switch]$StrictLineCap
)

$ErrorActionPreference = 'Stop'
$repoRoot = Resolve-Path (Join-Path $PSScriptRoot '..\..')
Push-Location $repoRoot
try {
  $hasHardFailure = $false

  # 1. File size soft-cap audit (both src/main and src/test, relative paths, zero table truncation)
  $targetRoot = Resolve-Path $Path
  $ktFiles = Get-ChildItem -Path $targetRoot -Recurse -File -Filter *.kt -ErrorAction SilentlyContinue |
    Where-Object { $_.FullName -notmatch '\\(build|\.gradle|\.git)\\' }

  $oversized = @()
  foreach ($f in $ktFiles) {
    $lineCount = (Get-Content -Path $f.FullName).Count
    if ($lineCount -gt $MaxLines) {
      $rel = (Resolve-Path -Relative $f.FullName)
      $oversized += [PSCustomObject]@{ Lines = $lineCount; Path = $rel }
    }
  }

  Write-Output "=== Kotlin File Size Audit (> $MaxLines lines, scanned $($ktFiles.Count) files) ==="
  if ($oversized.Count -eq 0) {
    Write-Output "PASS: 0 files exceed $MaxLines lines."
  } else {
    $oversized | Sort-Object Lines -Descending | ForEach-Object {
      Write-Output ("{0,4}  {1}" -f $_.Lines, $_.Path)
    }
    if ($StrictLineCap) { $hasHardFailure = $true }
  }

  # 2. Pure-JVM zero android.* import check
  $pureJvmRoots = @('core\model', 'core\contracts', 'core\domain', 'core\testing', 'engine', 'tools\sim')
  $androidImports = @()
  foreach ($r in $pureJvmRoots) {
    if (-not (Test-Path $r)) { continue }
    $files = Get-ChildItem -Path $r -Recurse -File -Filter *.kt |
      Where-Object { $_.FullName -notmatch '\\(build|\.gradle)\\' }
    foreach ($f in $files) {
      $hits = Select-String -Path $f.FullName -Pattern '^\s*import\s+android\.'
      foreach ($h in $hits) {
        $rel = (Resolve-Path -Relative $f.FullName)
        $androidImports += "${rel}:$($h.LineNumber): $($h.Line.Trim())"
      }
    }
  }

  Write-Output ''
  Write-Output '=== Pure-JVM Zero android.* Audit ==='
  if ($androidImports.Count -eq 0) {
    Write-Output 'PASS: 0 android.* imports in pure-JVM modules.'
  } else {
    $androidImports | ForEach-Object { Write-Output "FAIL: $_" }
    $hasHardFailure = $true
  }

  # 3. Git PII / secrets / local-artifact hygiene check
  Write-Output ''
  Write-Output '=== Git PII & Secrets Hygiene ==='
  $statusLines = git status --short 2>&1
  $protectedMatches = @($statusLines | Where-Object {
    $_ -match '(?i)(training_data/|secrets\.properties|local\.properties|\.design-review/|build/sim-reports/|\.fitnotes$)'
  })
  if ($protectedMatches.Count -eq 0) {
    Write-Output 'PASS: No protected PII, secrets, or local artifact paths in git status.'
  } else {
    $protectedMatches | ForEach-Object { Write-Output "FAIL: $_" }
    $hasHardFailure = $true
  }

  if ($hasHardFailure) { exit 1 }
  exit 0
} finally {
  Pop-Location
}
