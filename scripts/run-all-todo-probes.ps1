param(
    [switch]$SkipCompile,
    [switch]$SkipServerProbes,
    [switch]$SkipVisualProbes,
    [switch]$SkipCocoPipIrisProbe,
    [switch]$SkipCopyRuntimeAssets,
    [switch]$KeepVisualWorlds,
    [int]$ServerTimeoutSeconds = 240,
    [int]$VisualTimeoutSeconds = 300
)

$ErrorActionPreference = "Stop"

$repo = Resolve-Path (Join-Path $PSScriptRoot "..")
$shell = (Get-Process -Id $PID).Path
$startedAt = Get-Date
$results = New-Object System.Collections.Generic.List[object]

function Invoke-NativeStep {
    param(
        [Parameter(Mandatory = $true)][string]$Name,
        [Parameter(Mandatory = $true)][scriptblock]$Action
    )

    $stepStartedAt = Get-Date
    Write-Host ""
    Write-Host "==== $Name ===="
    try {
        & $Action
        $elapsed = (Get-Date) - $stepStartedAt
        $results.Add([pscustomobject]@{
            Name = $Name
            Status = "passed"
            Seconds = [math]::Round($elapsed.TotalSeconds, 1)
        }) | Out-Null
    } catch {
        $elapsed = (Get-Date) - $stepStartedAt
        $results.Add([pscustomobject]@{
            Name = $Name
            Status = "failed"
            Seconds = [math]::Round($elapsed.TotalSeconds, 1)
        }) | Out-Null
        throw
    }
}

function Invoke-ProbeScript {
    param(
        [Parameter(Mandatory = $true)][string]$Name,
        [Parameter(Mandatory = $true)][string]$ScriptName,
        [string[]]$Arguments = @()
    )

    Invoke-NativeStep -Name $Name -Action {
        $scriptPath = Join-Path $PSScriptRoot $ScriptName
        & $shell -NoProfile -ExecutionPolicy Bypass -File $scriptPath @Arguments
        if ($LASTEXITCODE -ne 0) {
            throw "$ScriptName exited with code $LASTEXITCODE."
        }
    }
}

try {
    if (-not $SkipCompile) {
        Invoke-NativeStep -Name "compileJava" -Action {
            Push-Location $repo
            try {
                .\gradlew.bat compileJava
                if ($LASTEXITCODE -ne 0) {
                    throw "compileJava exited with code $LASTEXITCODE."
                }
            } finally {
                Pop-Location
            }
        }
    }

    if (-not $SkipServerProbes) {
        $serverArgs = @("-TimeoutSeconds", "$ServerTimeoutSeconds")
        $serverProbes = @(
            [pscustomobject]@{ Name = "WorldGit and Meruru block rewind"; Script = "run-worldgit-probe.ps1" },
            [pscustomobject]@{ Name = "Meruru heal and cleanse"; Script = "run-meruru-heal-probe.ps1" },
            [pscustomobject]@{ Name = "Hanna bind timing and cost"; Script = "run-hanna-hair-probe.ps1" },
            [pscustomobject]@{ Name = "Hiro rewind witch factor"; Script = "run-hiro-witchfactor-probe.ps1" },
            [pscustomobject]@{ Name = "AnAn chat and input control"; Script = "run-anan-chat-probe.ps1" },
            [pscustomobject]@{ Name = "Coco timeline diff"; Script = "run-coco-timeline-probe.ps1" },
            [pscustomobject]@{ Name = "Ema killer paint geometry"; Script = "run-ema-killer-paint-probe.ps1" },
            [pscustomobject]@{ Name = "Mago sound scope"; Script = "run-mago-sound-probe.ps1" },
            [pscustomobject]@{ Name = "Milia tag swap"; Script = "run-milia-swap-probe.ps1" },
            [pscustomobject]@{ Name = "Nanoka block history"; Script = "run-nanoka-history-probe.ps1" },
            [pscustomobject]@{ Name = "Noa painting hallucination"; Script = "run-noa-painting-hallucination-probe.ps1" },
            [pscustomobject]@{ Name = "Shelly carried structure"; Script = "run-shelly-structure-probe.ps1" },
            [pscustomobject]@{ Name = "RP witch factor settlement"; Script = "run-rp-witch-probe.ps1" },
            [pscustomobject]@{ Name = "RP witch review replay"; Script = "run-rp-witch-replay-probe.ps1"; Arguments = @() }
        )

        foreach ($probe in $serverProbes) {
            $arguments = if ($null -ne $probe.Arguments) { $probe.Arguments } else { $serverArgs }
            Invoke-ProbeScript -Name $probe.Name -ScriptName $probe.Script -Arguments $arguments
        }
    }

    if (-not $SkipVisualProbes) {
        $visualBaseArgs = @("-TimeoutSeconds", "$VisualTimeoutSeconds")
        if ($SkipCopyRuntimeAssets) {
            $visualBaseArgs += "-SkipCopyRuntimeAssets"
        }
        $visualWorldArgs = @($visualBaseArgs)
        if ($KeepVisualWorlds) {
            $visualWorldArgs += "-KeepWorld"
        }

        if (-not $SkipCocoPipIrisProbe) {
            $cocoPipArgs = @()
            if ($SkipCopyRuntimeAssets) {
                $cocoPipArgs += "-SkipCopyRuntimeAssets"
            }
            if ($KeepVisualWorlds) {
                $cocoPipArgs += "-KeepWorld"
            }
            Invoke-ProbeScript -Name "Coco PIP Iris diagnostics" -ScriptName "run-coco-pip-iris-probe.ps1" -Arguments $cocoPipArgs
        }

        $visualProbes = @(
            [pscustomobject]@{ Name = "AnAn puppet line visual"; Script = "run-anan-puppet-visual-probe.ps1"; Arguments = $visualWorldArgs },
            [pscustomobject]@{ Name = "Ema killer paint visual"; Script = "run-ema-killer-paint-visual-probe.ps1"; Arguments = $visualWorldArgs },
            [pscustomobject]@{ Name = "Mago panel visual"; Script = "run-mago-panel-visual-probe.ps1"; Arguments = $visualBaseArgs },
            [pscustomobject]@{ Name = "Milia swap visual"; Script = "run-milia-swap-visual-probe.ps1"; Arguments = $visualWorldArgs },
            [pscustomobject]@{ Name = "Nanoka history visual"; Script = "run-nanoka-history-visual-probe.ps1"; Arguments = $visualWorldArgs },
            [pscustomobject]@{ Name = "Noa painting hallucination visual"; Script = "run-noa-painting-hallucination-visual-probe.ps1"; Arguments = $visualWorldArgs },
            [pscustomobject]@{ Name = "Witch factor delta hint visual"; Script = "run-witchfactor-delta-hint-visual-probe.ps1"; Arguments = $visualWorldArgs }
        )

        foreach ($probe in $visualProbes) {
            Invoke-ProbeScript -Name $probe.Name -ScriptName $probe.Script -Arguments $probe.Arguments
        }
    }
} finally {
    $elapsed = (Get-Date) - $startedAt
    Write-Host ""
    Write-Host "==== Todo probe summary ===="
    $results | Format-Table -AutoSize
    Write-Host ("Total seconds: {0}" -f [math]::Round($elapsed.TotalSeconds, 1))
}
