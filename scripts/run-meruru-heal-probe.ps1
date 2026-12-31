param(
    [int]$TimeoutSeconds = 180
)

$ErrorActionPreference = "Stop"
$repo = Resolve-Path (Join-Path $PSScriptRoot "..")
$runDir = Join-Path $repo "run-server"
$control = Join-Path $runDir "meruru-heal-probe-control.txt"
$done = Join-Path $runDir "meruru-heal-probe-done.txt"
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
    throw "Meruru heal probe timed out after $TimeoutSeconds seconds."
}

Remove-Item -LiteralPath $control -ErrorAction SilentlyContinue

if (-not (Test-Path -LiteralPath $done)) {
    if (Test-Path -LiteralPath $log) {
        Get-Content -LiteralPath $log -Encoding UTF8 -Tail 120
    }
    throw "Meruru heal probe did not produce $done."
}

$result = Get-Content -LiteralPath $done -Encoding UTF8
$activeAfterStart = ($result | Select-String -Pattern '^active_after_start=(true|false)$').Matches.Groups[1].Value
$activeAfterExpiry = ($result | Select-String -Pattern '^active_after_expiry=(true|false)$').Matches.Groups[1].Value
$healthBefore = [float](($result | Select-String -Pattern '^health_before=([0-9.]+)$').Matches.Groups[1].Value)
$healthAfterPulse = [float](($result | Select-String -Pattern '^health_after_pulse=([0-9.]+)$').Matches.Groups[1].Value)
$harmfulBefore = [int](($result | Select-String -Pattern '^harmful_before=(\d+)$').Matches.Groups[1].Value)
$harmfulAfterPulse = [int](($result | Select-String -Pattern '^harmful_after_pulse=(\d+)$').Matches.Groups[1].Value)

if ($activeAfterStart -ne "true") {
    throw "Meruru heal probe expected AOE to start active, got $activeAfterStart."
}
if ($activeAfterExpiry -ne "false") {
    throw "Meruru heal probe expected AOE to expire server-side, got $activeAfterExpiry."
}
if ($healthAfterPulse -le $healthBefore) {
    throw "Meruru heal probe expected one pulse to heal, got before=$healthBefore after=$healthAfterPulse."
}
if ($harmfulBefore -ne 2 -or $harmfulAfterPulse -ne 1) {
    throw "Meruru heal probe expected exactly one harmful effect to be cleared, got before=$harmfulBefore after=$harmfulAfterPulse."
}

$result
