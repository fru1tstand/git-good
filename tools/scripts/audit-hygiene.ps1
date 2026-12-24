param(
  [string]$Path = '.',
  [int]$MaxLines = 300,
  [switch]$StrictLineCap,
  [switch]$StrictDocs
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

  # 4. Deterministic Doc & Prototype Index Freshness Audit
  Write-Output ''
  Write-Output '=== Doc & Prototype Index Freshness Audit ==='
  $docWarnings = @()

  $mapPath = 'docs\CODEBASE_MAP.md'
  $navRoutePath = 'core\contracts\src\main\kotlin\me\fru1t\gitgood\core\contracts\nav\NavRoute.kt'
  if ((Test-Path $mapPath) -and (Test-Path $navRoutePath)) {
    $mapText = Get-Content -Path $mapPath -Raw -Encoding UTF8

    # 4a. Every NavRoute appears in CODEBASE_MAP.md
    $routeMatches = Select-String -Path $navRoutePath -Pattern 'data (object|class)\s+(\w+)'
    foreach ($m in $routeMatches) {
      $routeName = $m.Matches[0].Groups[2].Value
      if ($mapText -notmatch "\b$([regex]::Escape($routeName))\b") {
        $docWarnings += "CODEBASE_MAP.md missing NavRoute '$routeName' (run maintain-codebase-map)."
      }
    }

    # 4b. Every *Screen.kt under feature/*/src/main appears in CODEBASE_MAP.md
    $screens = Get-ChildItem -Path 'feature' -Recurse -File -Filter '*Screen.kt' -ErrorAction SilentlyContinue |
      Where-Object { $_.FullName -match '\\src\\main\\' -and $_.FullName -notmatch '\\(build|\.gradle)\\' }
    foreach ($s in $screens) {
      if ($mapText -notmatch "\b$([regex]::Escape($s.Name))\b") {
        $docWarnings += "CODEBASE_MAP.md missing Screen '$($s.Name)' (run maintain-codebase-map)."
      }
    }

    # 4c. Concrete backtick file paths in CODEBASE_MAP.md exist on disk
    $pathMatches = [regex]::Matches($mapText, '`((?:app|core|engine|infra|feature|tools|docs|design-prototype|\.agents)/[^`\s]+?\.(?:kt|json|md|mjs|ps1))`')
    foreach ($pm in $pathMatches) {
      $ref = $pm.Groups[1].Value
      if ($ref -match '[\*\{\}]' -or $ref -match '\.\.\.') { continue }
      if (-not (Test-Path $ref)) {
        $docWarnings += "CODEBASE_MAP.md broken file reference: '$ref'."
      }
    }
  }

  # 4d. design-prototype/INDEX.md freshness vs index.html
  if (Test-Path 'design-prototype\index.html') {
    if (-not (Test-Path 'design-prototype\INDEX.md')) {
      $docWarnings += 'design-prototype/INDEX.md missing (run node tools/scripts/generate-prototype-index.mjs).'
    } else {
      $htmlTime = (Get-Item 'design-prototype\index.html').LastWriteTimeUtc
      $idxTime = (Get-Item 'design-prototype\INDEX.md').LastWriteTimeUtc
      if ($idxTime -lt $htmlTime) {
        $docWarnings += 'design-prototype/INDEX.md is older than index.html (run node tools/scripts/generate-prototype-index.mjs).'
      }
    }
  }

  # 4e. docs/INDEX.md freshness vs docs/**/*.md
  if (Test-Path 'tools\scripts\docs-index.mjs') {
    if (-not (Test-Path 'docs\INDEX.md')) {
      $docWarnings += 'docs/INDEX.md missing (run node tools/scripts/docs-index.mjs).'
    } elseif (Get-Command node -ErrorAction SilentlyContinue) {
      $null = & node tools\scripts\docs-index.mjs --check 2>&1
      if ($LASTEXITCODE -ne 0) {
        $docWarnings += 'docs/INDEX.md is out of date (run node tools/scripts/docs-index.mjs).'
      }
    }
  }

  # 4f. Keep always-on AGENTS.md lean (<= 130 lines)
  if (Test-Path 'AGENTS.md') {
    $agentsLines = (Get-Content -Path 'AGENTS.md').Count
    if ($agentsLines -gt 130) {
      $docWarnings += "AGENTS.md is $agentsLines lines (> 130 cap); push verbose runbooks into .agents/skills/."
    }
  }

  if ($docWarnings.Count -eq 0) {
    Write-Output 'PASS: CODEBASE_MAP.md routes/screens/links, docs/INDEX.md, design-prototype/INDEX.md, and AGENTS.md size are fresh.'
  } else {
    $docWarnings | ForEach-Object { Write-Output "WARN: $_" }
    if ($StrictDocs) { $hasHardFailure = $true }
  }

  if ($hasHardFailure) { exit 1 }
  exit 0
} finally {
  Pop-Location
}
