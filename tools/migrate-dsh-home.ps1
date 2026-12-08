# Migrate DSH data from C: to D: (safe, idempotent).
#
# Design:
#   1. Backup first (D:\DSH\backup\*). The C originals are NEVER deleted, so rollback
#      is just removing the two user env vars below and restarting DSH.
#   2. Copy with robocopy (incremental, safe while DSH is running; locked files are skipped
#      and reported at the end).
#   3. DSH_HOME / GRADLE_USER_HOME are written as *user* env vars: only future processes see them.
#   4. Memory store path is pinned explicitly in <new home>\memory.json (memoryDir).
#
# Usage (from repo root):
#   powershell -NoProfile -ExecutionPolicy Bypass -File tools/migrate-dsh-home.ps1
#   ... -SkipGradle    # skip the 3.4 GB gradle cache
#   ... -NoBackup      # rerun without a new backup
#   ... -NoEnv         # copy only, do not touch env vars
param(
    [string]$SourceHome = "$env:USERPROFILE\.dsh",
    [string]$TargetHome = "D:\DSH\home",
    [string]$SourceMemory = "$env:USERPROFILE\.memory",
    [string]$TargetMemory = "D:\DSH\memory",
    [string]$SourceGradle = "$env:USERPROFILE\.gradle",
    [string]$TargetGradle = "D:\DSH\gradle",
    [string]$BackupRoot = "D:\DSH\backup",
    [switch]$SkipGradle,
    [switch]$NoBackup,
    [switch]$NoEnv
)

$ErrorActionPreference = 'Stop'
$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'

function Invoke-Robocopy([string]$src, [string]$dst, [string]$label) {
    if (-not (Test-Path $src)) {
        Write-Host "[$label] source missing, skipped: $src"
        return $true
    }
    New-Item -ItemType Directory -Path $dst -Force | Out-Null
    $roboArgs = @($src, $dst, '/E', '/COPY:DAT', '/R:1', '/W:1', '/NFL', '/NDL', '/NP', '/NJH', '/NJS')
    Write-Host "[$label] $src -> $dst"
    & robocopy @roboArgs | Out-Null
    $code = $LASTEXITCODE
    # robocopy: 0 nothing to do, 1 copied, 2 extra items, 3 = 1+2; >= 8 means failures
    if ($code -ge 8) {
        Write-Warning "[$label] robocopy returned $code (some files failed, likely locked)"
        return $false
    }
    Write-Host "[$label] robocopy ok (code=$code)"
    return $true
}

if (-not (Test-Path "D:\")) { throw "D: drive not found" }
$freeGB = [math]::Round(([System.IO.DriveInfo]::new('D:\')).AvailableFreeSpace / 1GB, 1)
Write-Host "D: free ${freeGB} GB"

$ok = $true

# ---- 1. backup ----
if (-not $NoBackup) {
    $dshBackup = Join-Path $BackupRoot "dsh-home-$stamp"
    $memBackup = Join-Path $BackupRoot "memory-$stamp"
    $ok = (Invoke-Robocopy $SourceHome $dshBackup 'backup .dsh') -and $ok
    $ok = (Invoke-Robocopy $SourceMemory $memBackup 'backup .memory') -and $ok
    Write-Host "backup root: $BackupRoot"
}

# ---- 2. copy to D: ----
$ok = (Invoke-Robocopy $SourceHome $TargetHome 'migrate .dsh') -and $ok
$ok = (Invoke-Robocopy $SourceMemory $TargetMemory 'migrate .memory') -and $ok
if (-not $SkipGradle) {
    $ok = (Invoke-Robocopy $SourceGradle $TargetGradle 'migrate .gradle') -and $ok
}

# ---- 3. pin memory store path in memory.json ----
$memoryJson = Join-Path $TargetHome 'memory.json'
$cfg = $null
if (Test-Path $memoryJson) {
    try { $cfg = Get-Content $memoryJson -Raw -Encoding UTF8 | ConvertFrom-Json } catch { $cfg = $null }
}
if ($null -eq $cfg) { $cfg = [pscustomobject]@{} }
$memoryValue = $TargetMemory -replace '\\', '/'
$cfg | Add-Member -NotePropertyName memoryDir -NotePropertyValue $memoryValue -Force
# IMPORTANT: write UTF-8 WITHOUT BOM. The memory plugin JSON.parse()s this file with Node;
# PowerShell 5.1's `Set-Content -Encoding UTF8` adds a BOM, which makes Node throw
# "Unexpected token" and the plugin silently falls back to ~/.memory (this bit us once).
$jsonText = $cfg | ConvertTo-Json -Depth 8
[System.IO.File]::WriteAllText($memoryJson, $jsonText, (New-Object System.Text.UTF8Encoding($false)))
Write-Host "memory.json: memoryDir = $memoryValue"

# ---- 4. user env vars (future processes only) ----
if (-not $NoEnv) {
    [Environment]::SetEnvironmentVariable('DSH_HOME', $TargetHome, 'User')
    if (-not $SkipGradle) {
        [Environment]::SetEnvironmentVariable('GRADLE_USER_HOME', $TargetGradle, 'User')
    }
    $msg = "user env set: DSH_HOME=$TargetHome"
    if (-not $SkipGradle) { $msg += "  GRADLE_USER_HOME=$TargetGradle" }
    Write-Host $msg
    Write-Host "(the running DSH instance is unaffected; restart DSH to use the new dirs)"
}

# ---- 5. summary ----
function Show-Size([string]$p) {
    if (-not (Test-Path $p)) { return 'missing' }
    $s = Get-ChildItem $p -Recurse -File -Force -ErrorAction SilentlyContinue | Measure-Object Length -Sum
    return ('{0:N1} MB / {1} files' -f ($s.Sum / 1MB), $s.Count)
}
Write-Host ""
Write-Host "result:"
Write-Host ("  new home  : {0}  ({1})" -f $TargetHome, (Show-Size $TargetHome))
Write-Host ("  new memory: {0}  ({1})" -f $TargetMemory, (Show-Size $TargetMemory))
if (-not $SkipGradle) { Write-Host ("  new gradle: {0}  ({1})" -f $TargetGradle, (Show-Size $TargetGradle)) }
Write-Host ("  C originals kept: {0}" -f $SourceHome)

if (-not $ok) { Write-Warning "Some files were not synced (DSH holds them). Close DSH, rerun this script, then launch."; exit 2 }
Write-Host ""
Write-Host "done. rollback: remove DSH_HOME / GRADLE_USER_HOME user env vars and restart DSH."
