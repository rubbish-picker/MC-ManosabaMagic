param(
    [switch]$SkipCopyRuntimeAssets,
    [switch]$KeepWorld,
    [int]$TimeoutSeconds = 240,
    [int]$TailLines = 160,
    [int]$MinPuppetPixels = 35
)

$ErrorActionPreference = "Stop"

$repo = Split-Path -Parent $PSScriptRoot
$runDir = Join-Path $repo "run-anan-puppet-visual-probe"
$sourceRun = Join-Path $repo "run"
$worldName = "Manosaba-Anan-Puppet-Visual-Probe"
$doneFile = Join-Path $runDir "anan-puppet-visual-probe.done"
$failedFile = Join-Path $runDir "anan-puppet-visual-probe.failed"
$screenshotFile = Join-Path $runDir "screenshots\anan-puppet-visual-probe.png"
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

function Count-PuppetPixels {
    param(
        [Parameter(Mandatory = $true)][string]$Path
    )

    Add-Type -AssemblyName System.Drawing
    $bitmap = [System.Drawing.Bitmap]::new($Path)
    try {
        $count = 0
        $minX = [int]($bitmap.Width * 0.42)
        $maxX = [int]($bitmap.Width * 0.58)
        $minY = [int]($bitmap.Height * 0.18)
        $maxY = [int]($bitmap.Height * 0.58)
        for ($y = $minY; $y -lt $maxY; $y += 2) {
            for ($x = $minX; $x -lt $maxX; $x += 2) {
                $pixel = $bitmap.GetPixel($x, $y)
                $brightness = [int]$pixel.R + [int]$pixel.G + [int]$pixel.B
                if ($brightness -ge 500 -and $pixel.B -ge 130 -and $pixel.G -ge 120) {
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
    -ArgumentList "runAnanPuppetVisualProbe" `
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
    throw "Anan puppet visual probe timed out after $TimeoutSeconds seconds."
}
$gradleExit = $process.ExitCode

Write-Host ""
Write-Host "==== Anan puppet visual probe markers ===="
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
    [int]$puppetPixels = [int](Count-PuppetPixels -Path $screenshotFile)
    Write-Host "SCREENSHOT: $screenshotFile"
    Write-Host "PUPPET_PIXELS_SAMPLED: $puppetPixels"
} else {
    Write-Host "SCREENSHOT: missing"
    $puppetPixels = 0
}

Write-Host ""
Write-Host "==== Anan puppet visual probe log excerpt ===="
if (Test-Path -LiteralPath $logFile) {
    Select-String -LiteralPath $logFile -Pattern "\[AnanPuppetVisualProbe" |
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
if ([int]$puppetPixels -lt [int]$MinPuppetPixels) {
    throw "Anan puppet visual probe expected at least $MinPuppetPixels sampled puppet pixels but got $puppetPixels."
}
