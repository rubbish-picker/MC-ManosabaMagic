param(
    [int]$TimeoutSeconds = 180
)

$ErrorActionPreference = "Stop"
$repo = Resolve-Path (Join-Path $PSScriptRoot "..")
$runDir = Join-Path $repo "run-server"
$control = Join-Path $runDir "hanna-hair-probe-control.txt"
$done = Join-Path $runDir "hanna-hair-probe-done.txt"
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
    throw "Hanna hair probe timed out after $TimeoutSeconds seconds."
}

Remove-Item -LiteralPath $control -ErrorAction SilentlyContinue

if (-not (Test-Path -LiteralPath $done)) {
    if (Test-Path -LiteralPath $log) {
        Get-Content -LiteralPath $log -Encoding UTF8 -Tail 160
    }
    throw "Hanna hair probe did not produce $done."
}

$result = Get-Content -LiteralPath $done -Encoding UTF8
$blockPendingBeforeComplete = ($result | Select-String -Pattern '^block_pending_before_complete=(true|false)$').Matches.Groups[1].Value
$blockActiveBeforeComplete = ($result | Select-String -Pattern '^block_active_before_complete=(true|false)$').Matches.Groups[1].Value
$blockActiveAfterComplete = ($result | Select-String -Pattern '^block_active_after_complete=(true|false)$').Matches.Groups[1].Value
$blockResourceAfterSuccess = [int](($result | Select-String -Pattern '^block_resource_after_success=(\d+)$').Matches.Groups[1].Value)
$movedEntityPendingAfterMove = ($result | Select-String -Pattern '^moved_entity_pending_after_move=(true|false)$').Matches.Groups[1].Value
$movedEntityResourceAfterCancel = [int](($result | Select-String -Pattern '^moved_entity_resource_after_cancel=(\d+)$').Matches.Groups[1].Value)
$offTargetPendingWithinGrace = ($result | Select-String -Pattern '^off_target_pending_within_grace=(true|false)$').Matches.Groups[1].Value
$offTargetPendingAfterGrace = ($result | Select-String -Pattern '^off_target_pending_after_grace=(true|false)$').Matches.Groups[1].Value
$offTargetResourceAfterCancel = [int](($result | Select-String -Pattern '^off_target_resource_after_cancel=(\d+)$').Matches.Groups[1].Value)
$stillEntityActiveAfterComplete = ($result | Select-String -Pattern '^still_entity_active_after_complete=(true|false)$').Matches.Groups[1].Value
$stillEntityResourceAfterSuccess = [int](($result | Select-String -Pattern '^still_entity_resource_after_success=(\d+)$').Matches.Groups[1].Value)
$maxResource = [int](($result | Select-String -Pattern '^max_resource=(\d+)$').Matches.Groups[1].Value)
$bindCost = [int](($result | Select-String -Pattern '^bind_cost=(\d+)$').Matches.Groups[1].Value)
$expectedAfterSuccess = $maxResource - $bindCost

if ($blockPendingBeforeComplete -ne "true" -or $blockActiveBeforeComplete -ne "false") {
    throw "Hanna hair probe expected block bind to stay pending before completion."
}
if ($blockActiveAfterComplete -ne "true") {
    throw "Hanna hair probe expected block bind to become active after configured duration."
}
if ($blockResourceAfterSuccess -ne $expectedAfterSuccess) {
    throw "Hanna hair probe expected block bind success cost $bindCost, got remaining=$blockResourceAfterSuccess."
}
if ($movedEntityPendingAfterMove -ne "false") {
    throw "Hanna hair probe expected moving entity bind to cancel during stillness window."
}
if ($movedEntityResourceAfterCancel -ne $maxResource) {
    throw "Hanna hair probe expected failed entity bind not to consume, got remaining=$movedEntityResourceAfterCancel."
}
if ($offTargetPendingWithinGrace -ne "true" -or $offTargetPendingAfterGrace -ne "false") {
    throw "Hanna hair probe expected off-target bind to survive grace then cancel, got within=$offTargetPendingWithinGrace after=$offTargetPendingAfterGrace."
}
if ($offTargetResourceAfterCancel -ne $maxResource) {
    throw "Hanna hair probe expected off-target failed bind not to consume, got remaining=$offTargetResourceAfterCancel."
}
if ($stillEntityActiveAfterComplete -ne "true") {
    throw "Hanna hair probe expected still entity bind to become active after configured duration."
}
if ($stillEntityResourceAfterSuccess -ne $expectedAfterSuccess) {
    throw "Hanna hair probe expected entity bind success cost $bindCost, got remaining=$stillEntityResourceAfterSuccess."
}

$result
