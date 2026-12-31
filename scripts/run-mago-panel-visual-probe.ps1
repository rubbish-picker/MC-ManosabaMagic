param(
    [switch]$SkipCopyRuntimeAssets,
    [int]$TimeoutSeconds = 180,
    [int]$TailLines = 120,
    [int]$MinPanelPixels = 12000,
    [int]$MinAccentPixels = 80
)

$ErrorActionPreference = "Stop"

$repo = Split-Path -Parent $PSScriptRoot
$runDir = Join-Path $repo "run-mago-preview"
$sourceRun = Join-Path $repo "run"
$screenshotFile = Join-Path $runDir "screenshots\mago-preview.png"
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

function Count-MagoPanelPixels {
    param(
        [Parameter(Mandatory = $true)][string]$Path
    )

    Add-Type -AssemblyName System.Drawing
    $bitmap = [System.Drawing.Bitmap]::new($Path)
    try {
        $panelPixels = 0
        $accentPixels = 0
        $minX = [int]($bitmap.Width * 0.15)
        $maxX = [int]($bitmap.Width * 0.85)
        $minY = [int]($bitmap.Height * 0.08)
        $maxY = [int]($bitmap.Height * 0.92)
        for ($y = $minY; $y -lt $maxY; $y += 2) {
            for ($x = $minX; $x -lt $maxX; $x += 2) {
                $pixel = $bitmap.GetPixel($x, $y)
                $brightness = [int]$pixel.R + [int]$pixel.G + [int]$pixel.B
                if ($brightness -ge 55 -and $brightness -le 620) {
                    $panelPixels++
                }
                if ($pixel.R -ge 130 -and $pixel.G -ge 80 -and $pixel.B -le 130) {
                    $accentPixels++
                }
            }
        }
        return [pscustomobject]@{
            PanelPixels = $panelPixels
            AccentPixels = $accentPixels
        }
    } finally {
        $bitmap.Dispose()
    }
}

New-Item -ItemType Directory -Force -Path $runDir | Out-Null
New-Item -ItemType Directory -Force -Path (Join-Path $runDir "screenshots") | Out-Null
New-Item -ItemType Directory -Force -Path (Join-Path $runDir "logs") | Out-Null
Remove-Item -LiteralPath $screenshotFile -Force -ErrorAction SilentlyContinue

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
    -ArgumentList "runMagoPreview" `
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
    throw "Mago panel visual probe timed out after $TimeoutSeconds seconds."
}
$gradleExit = $process.ExitCode

Write-Host ""
Write-Host "==== Mago panel visual probe markers ===="
if (Test-Path -LiteralPath $screenshotFile) {
    $counts = Count-MagoPanelPixels -Path $screenshotFile
    Write-Host "SCREENSHOT: $screenshotFile"
    Write-Host "PANEL_PIXELS_SAMPLED: $($counts.PanelPixels)"
    Write-Host "ACCENT_PIXELS_SAMPLED: $($counts.AccentPixels)"
} else {
    Write-Host "SCREENSHOT: missing"
    $counts = [pscustomobject]@{ PanelPixels = 0; AccentPixels = 0 }
}

Write-Host ""
Write-Host "==== Mago panel visual probe log excerpt ===="
if (Test-Path -LiteralPath $logFile) {
    Select-String -LiteralPath $logFile -Pattern "Mago preview|MagoSoundPanel|ERROR|Exception" |
        Select-Object -Last $TailLines |
        ForEach-Object { $_.Line }
} else {
    Write-Host "latest.log missing: $logFile"
}

if ($gradleExit -ne 0) {
    exit $gradleExit
}
if (-not (Test-Path -LiteralPath $screenshotFile)) {
    exit 2
}
if ([int]$counts.PanelPixels -lt [int]$MinPanelPixels) {
    throw "Mago panel visual probe expected at least $MinPanelPixels sampled panel pixels but got $($counts.PanelPixels)."
}
if ([int]$counts.AccentPixels -lt [int]$MinAccentPixels) {
    throw "Mago panel visual probe expected at least $MinAccentPixels sampled accent pixels but got $($counts.AccentPixels)."
}
