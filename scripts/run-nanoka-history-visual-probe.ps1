param(
    [switch]$SkipCopyRuntimeAssets,
    [switch]$KeepWorld,
    [int]$TimeoutSeconds = 240,
    [int]$TailLines = 160,
    [int]$MinCyanPixels = 180
)

$ErrorActionPreference = "Stop"

$repo = Split-Path -Parent $PSScriptRoot
$runDir = Join-Path $repo "run-nanoka-history-visual-probe"
$sourceRun = Join-Path $repo "run"
$worldName = "Manosaba-Nanoka-History-Visual-Probe"
$doneFile = Join-Path $runDir "nanoka-history-visual-probe.done"
$failedFile = Join-Path $runDir "nanoka-history-visual-probe.failed"
$screenshotFile = Join-Path $runDir "screenshots\nanoka-history-visual-probe.png"
$logFile = Join-Path $runDir "logs\latest.log"

function Copy-DirectoryContents {
    param(
        [Parameter(Mandatory = $true)][string]$From,
        [Parameter(Mandatory = $true)][string]$To
    )

    if (-not (Test-Path -LiteralPath $From)) {
        return
    }

    New-Item -ItemType Directory -Force -Path $To | Out-Null
    Get-ChildItem -LiteralPath $From -Force | ForEach-Object {
        Copy-Item -LiteralPath $_.FullName -Destination $To -Recurse -Force
    }
}

function Count-CyanGhostPixels {
    param(
        [Parameter(Mandatory = $true)][string]$Path
    )

    Add-Type -AssemblyName System.Drawing
    $bitmap = [System.Drawing.Bitmap]::new($Path)
    try {
        $count = 0
        $minX = [int]($bitmap.Width * 0.32)
        $maxX = [int]($bitmap.Width * 0.68)
        $minY = [int]($bitmap.Height * 0.20)
        $maxY = [int]($bitmap.Height * 0.68)
        for ($y = $minY; $y -lt $maxY; $y += 2) {
            for ($x = $minX; $x -lt $maxX; $x += 2) {
                $pixel = $bitmap.GetPixel($x, $y)
                if ($pixel.B -ge 95 -and $pixel.G -ge 95 -and $pixel.R -le 125 -and ($pixel.B - $pixel.R) -ge 25) {
                    $count++
                }
            }
        }
        return $count
    } finally {
        $bitmap.Dispose()
    }
}

New-Item -ItemType Directory -Force -Path $runDir | Out-Null
New-Item -ItemType Directory -Force -Path (Join-Path $runDir "screenshots") | Out-Null
New-Item -ItemType Directory -Force -Path (Join-Path $runDir "logs") | Out-Null

Remove-Item -LiteralPath $doneFile, $failedFile, $screenshotFile -Force -ErrorAction SilentlyContinue
if (-not $KeepWorld) {
    Remove-Item -LiteralPath (Join-Path $runDir "saves\$worldName") -Recurse -Force -ErrorAction SilentlyContinue
}

if (-not $SkipCopyRuntimeAssets) {
    Copy-DirectoryContents -From (Join-Path $sourceRun "mods") -To (Join-Path $runDir "mods")
    Copy-DirectoryContents -From (Join-Path $sourceRun "resourcepacks") -To (Join-Path $runDir "resourcepacks")
    Copy-DirectoryContents -From (Join-Path $sourceRun "config") -To (Join-Path $runDir "config")

    $options = Join-Path $sourceRun "options.txt"
    if (Test-Path -LiteralPath $options) {
        Copy-Item -LiteralPath $options -Destination (Join-Path $runDir "options.txt") -Force
    }
}

$process = Start-Process -FilePath (Join-Path $repo "gradlew.bat") `
    -ArgumentList "runNanokaHistoryVisualProbe" `
    -WorkingDirectory $repo `
    -PassThru `
    -NoNewWindow

$deadline = (Get-Date).AddSeconds($TimeoutSeconds)
while (-not $process.HasExited -and (Get-Date) -lt $deadline) {
    Start-Sleep -Milliseconds 500
    $process.Refresh()
}

if (-not $process.HasExited) {
    Stop-Process -Id $process.Id -Force -ErrorAction SilentlyContinue
    throw "Nanoka history visual probe timed out after $TimeoutSeconds seconds."
}
$gradleExit = $process.ExitCode

Write-Host ""
Write-Host "==== Nanoka history visual probe markers ===="
if (Test-Path -LiteralPath $doneFile) {
    Write-Host "DONE: $doneFile"
} else {
    Write-Host "DONE: missing"
}
if (Test-Path -LiteralPath $failedFile) {
    Write-Host "FAILED: $failedFile"
    Get-Content -LiteralPath $failedFile -Encoding utf8 -Raw
}
if (Test-Path -LiteralPath $screenshotFile) {
    [int]$cyanPixels = [int](Count-CyanGhostPixels -Path $screenshotFile)
    Write-Host "SCREENSHOT: $screenshotFile"
    Write-Host "CYAN_GHOST_PIXELS_SAMPLED: $cyanPixels"
} else {
    Write-Host "SCREENSHOT: missing"
    $cyanPixels = 0
}

Write-Host ""
Write-Host "==== Nanoka visual probe log excerpt ===="
if (Test-Path -LiteralPath $logFile) {
    Select-String -LiteralPath $logFile -Pattern "\[NanokaHistoryVisualProbe" |
        Select-Object -Last $TailLines |
        ForEach-Object { $_.Line }
} else {
    Write-Host "latest.log missing: $logFile"
}

if ($gradleExit -ne 0) {
    exit $gradleExit
}
if (-not (Test-Path -LiteralPath $doneFile)) {
    exit 2
}
if (Test-Path -LiteralPath $failedFile) {
    exit 3
}
if (-not (Test-Path -LiteralPath $screenshotFile)) {
    exit 4
}
if ([int]$cyanPixels -lt [int]$MinCyanPixels) {
    throw "Nanoka visual probe expected at least $MinCyanPixels sampled cyan ghost pixels but got $cyanPixels."
}
