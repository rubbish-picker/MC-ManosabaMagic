param(
    [int]$TimeoutSeconds = 180
)

$ErrorActionPreference = "Stop"
$repo = Resolve-Path (Join-Path $PSScriptRoot "..")
$runDir = Join-Path $repo "run-server"
$control = Join-Path $runDir "worldgit-probe-control.txt"
$done = Join-Path $runDir "worldgit-probe-done.txt"
$log = Join-Path $runDir "logs\latest.log"

New-Item -ItemType Directory -Force -Path $runDir | Out-Null
Remove-Item -LiteralPath $done -ErrorAction SilentlyContinue
$utf8NoBom = New-Object System.Text.UTF8Encoding($false)
[System.IO.File]::WriteAllText($control, "start", $utf8NoBom)

$process = Start-Process -FilePath (Join-Path $repo "gradlew.bat") `
    -ArgumentList "runServer" `
    -WorkingDirectory $repo `
    -PassThru `
    -NoNewWindow

$deadline = (Get-Date).AddSeconds($TimeoutSeconds)
while (-not $process.HasExited -and (Get-Date) -lt $deadline) {
    Start-Sleep -Milliseconds 500
    $process.Refresh()
}

if (-not $process.HasExited) {
    Stop-Process -Id $process.Id -Force
    throw "WorldGit probe timed out after $TimeoutSeconds seconds."
}

Remove-Item -LiteralPath $control -ErrorAction SilentlyContinue

if (-not (Test-Path -LiteralPath $done)) {
    if (Test-Path -LiteralPath $log) {
        Get-Content -LiteralPath $log -Encoding UTF8 -Tail 120
    }
    throw "WorldGit probe did not produce $done."
}

$result = Get-Content -LiteralPath $done -Encoding UTF8
$rewindApplied = ($result | Select-String -Pattern '^rewind_applied=(true|false)$').Matches.Groups[1].Value
$pendingAfter = ($result | Select-String -Pattern '^pending_after_rewind=(\d+)$').Matches.Groups[1].Value
$finalState = ($result | Select-String -Pattern '^final_state=(.+)$').Matches.Groups[1].Value
$chestRewindApplied = ($result | Select-String -Pattern '^chest_rewind_applied=(true|false)$').Matches.Groups[1].Value
$chestDiamondCommit = ($result | Select-String -Pattern '^chest_diamond_commit=(.+)$').Matches.Groups[1].Value
$chestGoldCommit = ($result | Select-String -Pattern '^chest_gold_commit=(.+)$').Matches.Groups[1].Value
$chestItem = ($result | Select-String -Pattern '^chest_item=(.+)$').Matches.Groups[1].Value
$chestCount = [int](($result | Select-String -Pattern '^chest_count=(\d+)$').Matches.Groups[1].Value)
$chestRestoredDiamond = ($result | Select-String -Pattern '^chest_restored_diamond=(true|false)$').Matches.Groups[1].Value

if ($rewindApplied -ne "true") {
    throw "WorldGit probe expected Meruru rewind to apply, got $rewindApplied."
}
if ([int]$pendingAfter -lt 1) {
    throw "WorldGit probe expected rewind to create a working change, got $pendingAfter."
}
if ($finalState -notlike "*minecraft:stone*") {
    throw "WorldGit probe expected final state to be stone after Meruru rewind, got $finalState."
}
if ($chestRewindApplied -ne "true") {
    throw "WorldGit probe expected Meruru chest rewind to apply, got $chestRewindApplied."
}
if ($chestDiamondCommit -eq $chestGoldCommit) {
    throw "WorldGit probe expected consecutive commit IDs to be unique, got $chestDiamondCommit."
}
if ($chestItem -ne "minecraft:diamond" -or $chestCount -ne 7 -or $chestRestoredDiamond -ne "true") {
    throw "WorldGit probe expected chest NBT to restore 7 diamonds, got item=$chestItem count=$chestCount restored=$chestRestoredDiamond."
}

$result
