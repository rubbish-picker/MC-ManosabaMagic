param(
    [int]$TimeoutSeconds = 180
)

$ErrorActionPreference = "Stop"
$repo = Resolve-Path (Join-Path $PSScriptRoot "..")
$runDir = Join-Path $repo "run-server"
$control = Join-Path $runDir "hiro-witchfactor-probe-control.txt"
$done = Join-Path $runDir "hiro-witchfactor-probe-done.txt"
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
    throw "Hiro witch factor probe timed out after $TimeoutSeconds seconds."
}

Remove-Item -LiteralPath $control -ErrorAction SilentlyContinue

if (-not (Test-Path -LiteralPath $done)) {
    if (Test-Path -LiteralPath $log) {
        Get-Content -LiteralPath $log -Encoding UTF8 -Tail 120
    }
    throw "Hiro witch factor probe did not produce $done."
}

$result = Get-Content -LiteralPath $done -Encoding UTF8
$normalTarget = [int](($result | Select-String -Pattern '^normal_target=(\d+)$').Matches.Groups[1].Value)
$suicideTarget = [int](($result | Select-String -Pattern '^suicide_target=(\d+)$').Matches.Groups[1].Value)
$normalBranchScore = [int](($result | Select-String -Pattern '^normal_branch_score=(-?\d+)$').Matches.Groups[1].Value)
$suicideBranchScore = [int](($result | Select-String -Pattern '^suicide_branch_score=(-?\d+)$').Matches.Groups[1].Value)
$genericKillSelf = (($result | Select-String -Pattern '^generic_kill_self=(true|false)$').Matches.Groups[1].Value)
$fallSelf = (($result | Select-String -Pattern '^fall_self=(true|false)$').Matches.Groups[1].Value)
$fallWithKillCreditSelf = (($result | Select-String -Pattern '^fall_with_kill_credit_self=(true|false)$').Matches.Groups[1].Value)
$otherPlayerAttackSelf = (($result | Select-String -Pattern '^other_player_attack_self=(true|false)$').Matches.Groups[1].Value)

if ($normalTarget -ne 45 -or $normalBranchScore -ne $normalTarget) {
    throw "Hiro witch factor probe expected normal carryover 45, got target=$normalTarget branch=$normalBranchScore."
}
if ($suicideTarget -ne 55 -or $suicideBranchScore -ne $suicideTarget) {
    throw "Hiro witch factor probe expected suicide carryover 55, got target=$suicideTarget branch=$suicideBranchScore."
}
if ($genericKillSelf -ne "true" -or $fallSelf -ne "true") {
    throw "Hiro witch factor probe expected generic kill and plain fall to count as self-caused."
}
if ($fallWithKillCreditSelf -ne "false" -or $otherPlayerAttackSelf -ne "false") {
    throw "Hiro witch factor probe expected another player's fall credit and attack to not count as suicide."
}

$result
