param(
    [switch]$SkipCopyRuntimeAssets,
    [switch]$KeepWorld,
    [int]$TimeoutSeconds = 240,
    [int]$TailLines = 160,
    [int]$MinArrowPixels = 20,
    [int]$MinHudPixels = 30
)

$ErrorActionPreference = "Stop"

$repo = Split-Path -Parent $PSScriptRoot
$runDir = Join-Path $repo "run-witchfactor-delta-hint-visual-probe"
$sourceRun = Join-Path $repo "run"
$worldName = "Manosaba-WitchFactor-DeltaHint-Visual-Probe"
$doneFile = Join-Path $runDir "witchfactor-delta-hint-visual-probe.done"
$failedFile = Join-Path $runDir "witchfactor-delta-hint-visual-probe.failed"
$screenshotFile = Join-Path $runDir "screenshots\witchfactor-delta-hint-visual-probe.png"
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

function Count-HudPixels {
    param(
        [Parameter(Mandatory = $true)][string]$Path
    )

    Add-Type -AssemblyName System.Drawing
    $bitmap = [System.Drawing.Bitmap]::new($Path)
    try {
        $arrowPixels = 0
        $hudPixels = 0
        $minX = [int]($bitmap.Width * 0.74)
        $maxX = [int]($bitmap.Width * 0.99)
        $minY = [int]($bitmap.Height * 0.86)
        $maxY = [int]($bitmap.Height * 0.99)
        for ($y = $minY; $y -lt $maxY; $y++) {
            for ($x = $minX; $x -lt $maxX; $x++) {
                $pixel = $bitmap.GetPixel($x, $y)
                if ($pixel.R -ge 180 -and $pixel.G -ge 70 -and $pixel.G -le 180 -and $pixel.B -le 150) {
                    $arrowPixels++
                }
                if ($pixel.B -ge 150 -and $pixel.G -ge 120 -and $pixel.R -le 150) {
                    $hudPixels++
                }
            }
        }
        return [pscustomobject]@{
            ArrowPixels = $arrowPixels
            HudPixels = $hudPixels
        }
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
    -ArgumentList "runWitchFactorDeltaHintVisualProbe" `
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
    throw "Witch factor delta hint visual probe timed out after $TimeoutSeconds seconds."
}
$gradleExit = $process.ExitCode

Write-Host ""
Write-Host "==== Witch factor delta hint visual probe markers ===="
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
    $counts = Count-HudPixels -Path $screenshotFile
    Write-Host "SCREENSHOT: $screenshotFile"
    Write-Host "ARROW_PIXELS_SAMPLED: $($counts.ArrowPixels)"
    Write-Host "HUD_PIXELS_SAMPLED: $($counts.HudPixels)"
} else {
    Write-Host "SCREENSHOT: missing"
    $counts = [pscustomobject]@{ ArrowPixels = 0; HudPixels = 0 }
}

Write-Host ""
Write-Host "==== Witch factor delta hint visual probe log excerpt ===="
if (Test-Path -LiteralPath $logFile) {
    Select-String -LiteralPath $logFile -Pattern "\[WitchDeltaHintVisualProbe" |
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
if ([int]$counts.ArrowPixels -lt [int]$MinArrowPixels) {
    throw "Witch factor delta hint visual probe expected at least $MinArrowPixels sampled arrow pixels but got $($counts.ArrowPixels)."
}
if ([int]$counts.HudPixels -lt [int]$MinHudPixels) {
    throw "Witch factor delta hint visual probe expected at least $MinHudPixels sampled HUD pixels but got $($counts.HudPixels)."
}
