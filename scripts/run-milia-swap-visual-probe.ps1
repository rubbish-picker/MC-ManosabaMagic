param(
    [switch]$SkipCopyRuntimeAssets,
    [switch]$KeepWorld,
    [int]$TimeoutSeconds = 240,
    [int]$TailLines = 180,
    [int]$MinEffectPixels = 15
)

$ErrorActionPreference = "Stop"

$repo = Split-Path -Parent $PSScriptRoot
$runDir = Join-Path $repo "run-milia-swap-visual-probe"
$sourceRun = Join-Path $repo "run"
$worldName = "Manosaba-Milia-Swap-Visual-Probe"
$doneFile = Join-Path $runDir "milia-swap-visual-probe.done"
$failedFile = Join-Path $runDir "milia-swap-visual-probe.failed"
$screenshotFile = Join-Path $runDir "screenshots\milia-swap-visual-probe.png"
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

function Count-SwapEffectPixels {
    param(
        [Parameter(Mandatory = $true)][string]$Path
    )

    Add-Type -AssemblyName System.Drawing
    $bitmap = [System.Drawing.Bitmap]::new($Path)
    try {
        $count = 0
        $minX = [int]($bitmap.Width * 0.36)
        $maxX = [int]($bitmap.Width * 0.64)
        $minY = [int]($bitmap.Height * 0.20)
        $maxY = [int]($bitmap.Height * 0.72)
        for ($y = $minY; $y -lt $maxY; $y += 2) {
            for ($x = $minX; $x -lt $maxX; $x += 2) {
                $pixel = $bitmap.GetPixel($x, $y)
                $purple = $pixel.R -ge 95 -and $pixel.B -ge 95 -and $pixel.G -le 120
                $gold = $pixel.R -ge 150 -and $pixel.G -ge 95 -and $pixel.B -le 140
                $white = $pixel.R -ge 190 -and $pixel.G -ge 180 -and $pixel.B -ge 160
                if ($purple -or $gold -or $white) {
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
    -ArgumentList "runMiliaSwapVisualProbe" `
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
    throw "Milia swap visual probe timed out after $TimeoutSeconds seconds."
}
$gradleExit = $process.ExitCode

Write-Host ""
Write-Host "==== Milia swap visual probe markers ===="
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
    [int]$effectPixels = [int](Count-SwapEffectPixels -Path $screenshotFile)
    Write-Host "SCREENSHOT: $screenshotFile"
    Write-Host "SWAP_EFFECT_PIXELS_SAMPLED: $effectPixels"
    Write-Host "MIN_SWAP_EFFECT_PIXELS: $MinEffectPixels"
} else {
    Write-Host "SCREENSHOT: missing"
    $effectPixels = 0
}

Write-Host ""
Write-Host "==== Milia swap visual probe log excerpt ===="
if (Test-Path -LiteralPath $logFile) {
    Select-String -LiteralPath $logFile -Pattern "\[MiliaSwapVisualProbe|GL_INVALID|ERROR|Exception" |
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
if ([int]$effectPixels -lt [int]$MinEffectPixels) {
    throw "Milia swap visual probe expected at least $MinEffectPixels sampled effect pixels but got $effectPixels."
}
