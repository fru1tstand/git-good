param(
  [string]$Device = '',
  [string]$Route = '',
  [string]$Scenario = '',
  [string]$ClockDate = '',
  [string]$SnapshotPath = '',
  [string]$WorkoutQueuePath = '',
  [string]$OutDir = '.design-review\shots',
  [string]$Name = '',
  [int]$DelayMs = 1500,
  [switch]$NoCapture
)

$ErrorActionPreference = 'Stop'
$repoRoot = Resolve-Path (Join-Path $PSScriptRoot '..\..')

function Invoke-Adb([string[]]$AdbArgs) {
  $prefix = if ($Device) { @('-s', $Device) } else { @() }
  & adb @($prefix + $AdbArgs)
}

function Get-ActiveDisplayId {
  try {
    $dump = Invoke-Adb @('shell', 'dumpsys', 'display') 2>$null | Out-String
    $blocks = $dump -split '(?m)^\s*Display Device Info'
    foreach ($b in $blocks) {
      if ($b -match 'state\s+ON' -and $b -match 'uniqueId\s+"local:(\d+)"') {
        return $Matches[1]
      }
    }
    $sf = Invoke-Adb @('shell', 'dumpsys', 'SurfaceFlinger', '--display-id') 2>$null
    $first = $sf | Where-Object { $_ -match '^Display\s+(\d+)\s+\(HWC' } | Select-Object -First 1
    if ($first -match '^Display\s+(\d+)') { return $Matches[1] }
  } catch {
    # Fall through to default display
  }
  return ''
}

Push-Location $repoRoot
try {
  $extras = @()
  if ($Scenario) {
    Write-Warning "[adb-snap] Passing debug_scenario='$Scenario' WIPES and reseeds the debug app database."
    $extras += @('--es', 'debug_scenario', $Scenario)
  }
  if ($ClockDate) { $extras += @('--es', 'debug_clock_date', $ClockDate) }
  if ($SnapshotPath) { $extras += @('--es', 'debug_snapshot_path', $SnapshotPath) }
  if ($WorkoutQueuePath) { $extras += @('--es', 'debug_workout_queue_path', $WorkoutQueuePath) }
  if ($Route) { $extras += @('--es', 'debug_route', $Route) }

  if ($extras.Count -gt 0) {
    # Always pass -S -W so MainActivity cold-restarts and processes debug launch extras reliably
    $amArgs = @('shell', 'am', 'start', '-S', '-W', '-n', 'me.fru1t.gitgood/.MainActivity') + $extras
    Invoke-Adb $amArgs | Out-Null
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    if ($DelayMs -gt 0) { Start-Sleep -Milliseconds $DelayMs }
  }

  if ($NoCapture) { exit 0 }

  $outFullDir = Join-Path $repoRoot $OutDir
  if (-not (Test-Path $outFullDir)) {
    New-Item -ItemType Directory -Path $outFullDir -Force | Out-Null
  }
  $stamp = Get-Date -Format 'yyyyMMdd_HHmmss'
  $baseName = if ($Name) { $Name } elseif ($Route) { "${Route}_${stamp}" } else { "snap_${stamp}" }
  $localPng = Join-Path $outFullDir "$baseName.png"
  $remotePng = '/sdcard/gg_snap_tmp.png'

  $displayId = Get-ActiveDisplayId
  $capArgs = if ($displayId) {
    Write-Output "[adb-snap] Capturing active display ID: $displayId"
    @('shell', 'screencap', '-d', $displayId, '-p', $remotePng)
  } else {
    @('shell', 'screencap', '-p', $remotePng)
  }
  Invoke-Adb $capArgs | Out-Null
  if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

  Invoke-Adb @('pull', $remotePng, $localPng) | Out-Null
  Invoke-Adb @('shell', 'rm', '-f', $remotePng) | Out-Null

  $size = (Get-Item $localPng).Length
  Write-Output "[adb-snap] Saved $(Resolve-Path -Relative $localPng) ($size bytes)"
  if ($size -lt 30000) {
    Write-Warning "[adb-snap] PNG is unusually small ($size bytes) — check whether the phone screen is awake/unlocked or on the expected foldable display."
  }
  exit 0
} finally {
  Pop-Location
}
