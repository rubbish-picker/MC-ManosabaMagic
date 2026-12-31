param(
    [int]$TimeoutSeconds = 180
)

$ErrorActionPreference = "Stop"
$repo = Resolve-Path (Join-Path $PSScriptRoot "..")
$runDir = Join-Path $repo "run-server"
$control = Join-Path $runDir "coco-timeline-probe-control.txt"
$done = Join-Path $runDir "coco-timeline-probe-done.txt"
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
    throw "Coco timeline probe timed out after $TimeoutSeconds seconds."
}

Remove-Item -LiteralPath $control -ErrorAction SilentlyContinue

if (-not (Test-Path -LiteralPath $done)) {
    if (Test-Path -LiteralPath $log) {
        Get-Content -LiteralPath $log -Encoding UTF8 -Tail 120
    }
    throw "Coco timeline probe did not produce $done."
}

$result = Get-Content -LiteralPath $done -Encoding UTF8
$diffSuccess = (($result | Select-String -Pattern '^diff_success=(true|false)$').Matches.Groups[1].Value)
$diffCount = [int](($result | Select-String -Pattern '^diff_count=(\d+)$').Matches.Groups[1].Value)
$hasAdded = (($result | Select-String -Pattern '^has_added=(true|false)$').Matches.Groups[1].Value)
$hasRemoved = (($result | Select-String -Pattern '^has_removed=(true|false)$').Matches.Groups[1].Value)
$hasModified = (($result | Select-String -Pattern '^has_modified=(true|false)$').Matches.Groups[1].Value)
$radiusExcludesFar = (($result | Select-String -Pattern '^radius_excludes_far=(true|false)$').Matches.Groups[1].Value)
$currentIdMatches = (($result | Select-String -Pattern '^current_id_matches=(true|false)$').Matches.Groups[1].Value)
$selectedIdMatches = (($result | Select-String -Pattern '^selected_id_matches=(true|false)$').Matches.Groups[1].Value)
$regularCocoEligible = (($result | Select-String -Pattern '^regular_coco_eligible=(true|false)$').Matches.Groups[1].Value)
$witchCocoEligible = (($result | Select-String -Pattern '^witch_coco_eligible=(true|false)$').Matches.Groups[1].Value)
$witchHiroEligible = (($result | Select-String -Pattern '^witch_hiro_eligible=(true|false)$').Matches.Groups[1].Value)

if ($diffSuccess -ne "true" -or $diffCount -lt 3) {
    throw "Coco timeline probe expected a successful diff with at least three entries."
}
if ($hasAdded -ne "true" -or $hasRemoved -ne "true" -or $hasModified -ne "true") {
    throw "Coco timeline probe expected added, removed, and modified block diffs."
}
if ($radiusExcludesFar -ne "true") {
    throw "Coco timeline probe expected out-of-range changes to be excluded."
}
if ($currentIdMatches -ne "true" -or $selectedIdMatches -ne "true") {
    throw "Coco timeline probe expected current and selected commit ids to match."
}
if ($regularCocoEligible -ne "false" -or $witchCocoEligible -ne "true" -or $witchHiroEligible -ne "false") {
    throw "Coco timeline probe expected only witch-stage Coco to be eligible."
}

$result
