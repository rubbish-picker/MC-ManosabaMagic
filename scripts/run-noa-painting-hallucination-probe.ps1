param(
    [int]$TimeoutSeconds = 180
)

$ErrorActionPreference = "Stop"
$repo = Resolve-Path (Join-Path $PSScriptRoot "..")
$runDir = Join-Path $repo "run-server"
$control = Join-Path $runDir "noa-painting-hallucination-probe-control.txt"
$done = Join-Path $runDir "noa-painting-hallucination-probe-done.txt"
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
    throw "Noa painting hallucination probe timed out after $TimeoutSeconds seconds."
}

Remove-Item -LiteralPath $control -ErrorAction SilentlyContinue

if (-not (Test-Path -LiteralPath $done)) {
    if (Test-Path -LiteralPath $log) {
        Get-Content -LiteralPath $log -Encoding UTF8 -Tail 120
    }
    throw "Noa painting hallucination probe did not produce $done."
}

$result = Get-Content -LiteralPath $done -Encoding UTF8
$keys = @(
    "witch_eligible",
    "regular_rejected",
    "selection_total",
    "cycles_own_paintings",
    "excludes_other_owner",
    "cast_success",
    "cast_motive_matches",
    "regular_cast_rejected"
)

foreach ($key in $keys) {
    $value = (($result | Select-String -Pattern "^$key=(true|false)$").Matches.Groups[1].Value)
    if ($value -ne "true") {
        throw "Noa painting hallucination probe expected $key=true but got '$value'."
    }
}

$result
