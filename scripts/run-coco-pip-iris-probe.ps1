param(
    [switch]$SkipCopyRuntimeAssets,
    [switch]$KeepWorld,
    [int]$TailLines = 220,
    [int]$MinPipVividPixels = 4000,
    [int]$MinPipEdgePixels = 1500
)

$ErrorActionPreference = "Stop"

$repo = Split-Path -Parent $PSScriptRoot
$runDir = Join-Path $repo "run-coco-pip-iris-probe"
$sourceRun = Join-Path $repo "run"
$worldName = "Manosaba-Coco-PIP-Iris-Probe"
$doneFile = Join-Path $runDir "coco-pip-iris-probe.done"
$failedFile = Join-Path $runDir "coco-pip-iris-probe.failed"
$screenshotFiles = @(
    (Join-Path $runDir "screenshots\coco-pip-iris-probe.png"),
    (Join-Path $runDir "screenshots\coco-pip-iris-probe-2.png"),
    (Join-Path $runDir "screenshots\coco-pip-iris-probe-3.png")
)
$logFile = Join-Path $runDir "logs\latest.log"
$expectedShaderPack = "ComplementaryReimagined_r5.7.1.zip"
$expectedProbeFramebufferSize = "1280x720"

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

function Enable-IrisShadersForProbe {
    param(
        [Parameter(Mandatory = $true)][string]$ConfigPath
    )

    $configDir = Split-Path -Parent $ConfigPath
    New-Item -ItemType Directory -Force -Path $configDir | Out-Null

    $values = [ordered]@{
        allowUnknownShaders = "false"
        colorSpace = "SRGB"
        disableUpdateMessage = "true"
        enableDebugOptions = "false"
        enableShaders = "true"
        maxShadowRenderDistance = "32"
        shaderPack = $expectedShaderPack
    }

    if (Test-Path -LiteralPath $ConfigPath) {
        foreach ($line in Get-Content -LiteralPath $ConfigPath -Encoding utf8) {
            if ($line -match '^\s*([^#=]+?)\s*=(.*)$') {
                $key = $matches[1].Trim()
                if ($values.Contains($key)) {
                    $values[$key] = $matches[2].Trim()
                }
            }
        }
    }

    $values["disableUpdateMessage"] = "true"
    $values["enableShaders"] = "true"

    $lines = @(
        "#This file stores configuration options for Iris, such as the currently active shaderpack"
        "#Written by scripts/run-coco-pip-iris-probe.ps1"
    )
    foreach ($entry in $values.GetEnumerator()) {
        $lines += "$($entry.Key)=$($entry.Value)"
    }

    Set-Content -LiteralPath $ConfigPath -Encoding utf8 -Value $lines
}

function Count-CocoPipPixels {
    param(
        [Parameter(Mandatory = $true)][string]$Path
    )

    Add-Type -AssemblyName System.Drawing
    $bitmap = [System.Drawing.Bitmap]::new($Path)
    try {
        $width = $bitmap.Width
        $height = $bitmap.Height

        # Probe defaults render the PIP in the top-right quadrant. Sample the inner PIP area,
        # away from the decorative frame noise and eye icon.
        $x1 = [Math]::Max(0, [int]($width * 0.62))
        $x2 = [Math]::Min($width - 3, [int]($width * 0.96))
        $y1 = [Math]::Max(0, [int]($height * 0.13))
        $y2 = [Math]::Min($height - 3, [int]($height * 0.50))

        $samples = 0
        $nonDark = 0
        $vivid = 0
        $edges = 0
        for ($y = $y1; $y -lt $y2; $y += 2) {
            for ($x = $x1; $x -lt $x2; $x += 2) {
                $pixel = $bitmap.GetPixel($x, $y)
                $r = [int]$pixel.R
                $g = [int]$pixel.G
                $b = [int]$pixel.B
                $max = [Math]::Max($r, [Math]::Max($g, $b))
                $min = [Math]::Min($r, [Math]::Min($g, $b))
                $luma = 0.2126 * $r + 0.7152 * $g + 0.0722 * $b

                if ($luma -gt 45) {
                    $nonDark++
                }
                if (($max - $min) -gt 45 -and $luma -gt 65) {
                    $vivid++
                }

                $right = $bitmap.GetPixel($x + 2, $y)
                $down = $bitmap.GetPixel($x, $y + 2)
                $rightDelta = [Math]::Abs($r - [int]$right.R) + [Math]::Abs($g - [int]$right.G) + [Math]::Abs($b - [int]$right.B)
                $downDelta = [Math]::Abs($r - [int]$down.R) + [Math]::Abs($g - [int]$down.G) + [Math]::Abs($b - [int]$down.B)
                if ($rightDelta -gt 70 -or $downDelta -gt 70) {
                    $edges++
                }
                $samples++
            }
        }

        [pscustomobject]@{
            Width = $width
            Height = $height
            Samples = $samples
            NonDarkPixels = $nonDark
            VividPixels = $vivid
            EdgePixels = $edges
        }
    } finally {
        $bitmap.Dispose()
    }
}

New-Item -ItemType Directory -Force -Path $runDir | Out-Null
New-Item -ItemType Directory -Force -Path (Join-Path $runDir "screenshots") | Out-Null
New-Item -ItemType Directory -Force -Path (Join-Path $runDir "logs") | Out-Null

Remove-Item -LiteralPath $doneFile, $failedFile -Force -ErrorAction SilentlyContinue
foreach ($screenshotFile in $screenshotFiles) {
    Remove-Item -LiteralPath $screenshotFile -Force -ErrorAction SilentlyContinue
}
if (-not $KeepWorld) {
    Remove-Item -LiteralPath (Join-Path $runDir "saves\$worldName") -Recurse -Force -ErrorAction SilentlyContinue
}

if (-not $SkipCopyRuntimeAssets) {
    Copy-DirectoryContents -From (Join-Path $sourceRun "mods") -To (Join-Path $runDir "mods")
    Copy-DirectoryContents -From (Join-Path $sourceRun "shaderpacks") -To (Join-Path $runDir "shaderpacks")
    Copy-DirectoryContents -From (Join-Path $sourceRun "resourcepacks") -To (Join-Path $runDir "resourcepacks")
    Copy-DirectoryContents -From (Join-Path $sourceRun "config") -To (Join-Path $runDir "config")

    $options = Join-Path $sourceRun "options.txt"
    if (Test-Path -LiteralPath $options) {
        Copy-Item -LiteralPath $options -Destination (Join-Path $runDir "options.txt") -Force
    }
}

Enable-IrisShadersForProbe -ConfigPath (Join-Path $runDir "config\iris.properties")

Push-Location $repo
try {
    .\gradlew.bat runCocoPipIrisProbe
    $gradleExit = $LASTEXITCODE
} finally {
    Pop-Location
}

Write-Host ""
Write-Host "==== Coco PIP Iris probe markers ===="
if (Test-Path -LiteralPath $doneFile) {
    Write-Host "DONE: $doneFile"
} else {
    Write-Host "DONE: missing"
}
if (Test-Path -LiteralPath $failedFile) {
    Write-Host "FAILED: $failedFile"
    Get-Content -LiteralPath $failedFile -Encoding utf8 -Raw
}
$frameCounts = @()
for ($i = 0; $i -lt $screenshotFiles.Count; $i++) {
    $screenshotFile = $screenshotFiles[$i]
    $frame = $i + 1
    if (Test-Path -LiteralPath $screenshotFile) {
        Write-Host "SCREENSHOT[$frame]: $screenshotFile"
        $counts = Count-CocoPipPixels -Path $screenshotFile
        $frameCounts += $counts
        Write-Host "PIP_SCREENSHOT_SIZE[$frame]: $($counts.Width)x$($counts.Height)"
        Write-Host "PIP_PIXELS_SAMPLED[$frame]: $($counts.Samples)"
        Write-Host "PIP_NONDARK_PIXELS[$frame]: $($counts.NonDarkPixels)"
        Write-Host "PIP_VIVID_PIXELS[$frame]: $($counts.VividPixels)"
        Write-Host "PIP_EDGE_PIXELS[$frame]: $($counts.EdgePixels)"
    } else {
        Write-Host "SCREENSHOT[$frame]: missing"
    }
}

Write-Host ""
Write-Host "==== Coco/Iris log excerpt ===="
if (Test-Path -LiteralPath $logFile) {
    $shaderpackLoaded = [bool](Select-String -LiteralPath $logFile -Pattern "Using shaderpack: $expectedShaderPack" -SimpleMatch -Quiet)
    $irisPipelineCreated = [bool](Select-String -LiteralPath $logFile -Pattern "Creating pipeline for dimension minecraft:overworld" -SimpleMatch -Quiet)
    $probeSawIrisEnabled = [bool](Select-String -LiteralPath $logFile -Pattern "irisShaderpackEnabled=true" -SimpleMatch -Quiet)
    $pipTargetUsesMainSize = [bool](Select-String -LiteralPath $logFile -Pattern "pip=TextureTarget.*size=$expectedProbeFramebufferSize" -Quiet)
    $expectedSizeRegex = [regex]::Escape($expectedProbeFramebufferSize)
    $unexpectedPipelineSize = Select-String -LiteralPath $logFile -Pattern "cachedSize=(?!$expectedSizeRegex)\d+x\d+" -ErrorAction SilentlyContinue |
        Select-Object -First 1
    Write-Host "IRIS_SHADERPACK_LOADED: $shaderpackLoaded"
    Write-Host "IRIS_PIPELINE_CREATED: $irisPipelineCreated"
    Write-Host "IRIS_PROBE_ENABLED_MARKER: $probeSawIrisEnabled"
    Write-Host "IRIS_PIP_TARGET_MAIN_SIZE: $pipTargetUsesMainSize"
    Write-Host "IRIS_PIPELINE_UNEXPECTED_SIZE: $([bool]$unexpectedPipelineSize)"
    Select-String -LiteralPath $logFile -Pattern "\[CocoPIP/Iris", "\[CocoPIP/IrisProbe" |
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
for ($i = 0; $i -lt $screenshotFiles.Count; $i++) {
    $screenshotFile = $screenshotFiles[$i]
    $frame = $i + 1
    if (-not (Test-Path -LiteralPath $screenshotFile)) {
        throw "Coco PIP Iris probe did not produce screenshot frame $frame at $screenshotFile."
    }
    $counts = $frameCounts[$i]
    if ($counts.VividPixels -lt $MinPipVividPixels) {
        throw "Coco PIP Iris probe frame $frame expected at least $MinPipVividPixels vivid PIP pixels but got $($counts.VividPixels)."
    }
    if ($counts.EdgePixels -lt $MinPipEdgePixels) {
        throw "Coco PIP Iris probe frame $frame expected at least $MinPipEdgePixels detailed edge pixels in PIP area but got $($counts.EdgePixels)."
    }
}
if (Test-Path -LiteralPath $logFile) {
    if (-not $shaderpackLoaded) {
        throw "Coco PIP Iris probe expected Iris to load shaderpack $expectedShaderPack."
    }
    if (-not $irisPipelineCreated) {
        throw "Coco PIP Iris probe expected Iris to create an overworld rendering pipeline."
    }
    if (-not $probeSawIrisEnabled) {
        throw "Coco PIP Iris probe expected client marker irisShaderpackEnabled=true."
    }
    if (-not $pipTargetUsesMainSize) {
        throw "Coco PIP Iris probe expected PIP target to use main framebuffer size $expectedProbeFramebufferSize while shaders are active."
    }
    if ($unexpectedPipelineSize) {
        throw "Coco PIP Iris probe found Iris pipeline resized away from ${expectedProbeFramebufferSize}: $($unexpectedPipelineSize.Line)"
    }
    $badLog = Select-String -LiteralPath $logFile -Pattern "GL_INVALID", "OpenGL Error", "Unhandled game exception" -SimpleMatch -ErrorAction SilentlyContinue |
        Select-Object -First 1
    if ($badLog) {
        throw "Coco PIP Iris probe found render error in log: $($badLog.Line)"
    }
} else {
    throw "Coco PIP Iris probe expected latest.log for Iris verification."
}
