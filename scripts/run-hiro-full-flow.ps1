param(
    [int] $JoinTimeoutSec = 180,
    [int] $ServerTimeoutSec = 180
)

$ErrorActionPreference = "Stop"

$root = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$serverDir = Join-Path $root "run-server"
$client1Dir = Join-Path $root "run"
$client2Dir = Join-Path $root "run-client2"
$fullLogDir = Join-Path $root "run-full-hiro-test"
$controlFile = Join-Path $serverDir "hiro-full-flow-control.txt"
$doneFile = Join-Path $serverDir "hiro-full-flow-done.txt"

New-Item -ItemType Directory -Force -Path $serverDir | Out-Null
New-Item -ItemType Directory -Force -Path $fullLogDir | Out-Null

function Start-ServerRun {
    param([int] $Index)

    Remove-Item -Force -ErrorAction SilentlyContinue (Join-Path $serverDir "logs\latest.log")

    $psi = New-Object System.Diagnostics.ProcessStartInfo
    $psi.FileName = Join-Path $root "gradlew.bat"
    $psi.WorkingDirectory = $root
    $psi.Arguments = "--no-daemon --no-configuration-cache --console=plain runServer"
    $psi.UseShellExecute = $false
    $psi.RedirectStandardInput = $true
    $psi.RedirectStandardOutput = $true
    $psi.RedirectStandardError = $true

    $process = New-Object System.Diagnostics.Process
    $process.StartInfo = $psi

    $outPath = Join-Path $fullLogDir "server-$Index.out.log"
    $errPath = Join-Path $fullLogDir "server-$Index.err.log"
    $outWriter = [System.IO.StreamWriter]::new($outPath, $false, [System.Text.UTF8Encoding]::new($false))
    $errWriter = [System.IO.StreamWriter]::new($errPath, $false, [System.Text.UTF8Encoding]::new($false))

    Register-ObjectEvent -InputObject $process -EventName OutputDataReceived -MessageData $outWriter -Action {
        if ($EventArgs.Data) {
            $Event.MessageData.WriteLine($EventArgs.Data)
            $Event.MessageData.Flush()
        }
    } | Out-Null
    Register-ObjectEvent -InputObject $process -EventName ErrorDataReceived -MessageData $errWriter -Action {
        if ($EventArgs.Data) {
            $Event.MessageData.WriteLine($EventArgs.Data)
            $Event.MessageData.Flush()
        }
    } | Out-Null

    [void] $process.Start()
    $process.BeginOutputReadLine()
    $process.BeginErrorReadLine()
    Write-Host "[full-hiro] server#$Index pid=$($process.Id)"
    return [PSCustomObject]@{
        Process = $process
        OutWriter = $outWriter
        ErrWriter = $errWriter
    }
}

function Start-ClientRun {
    param(
        [string] $Name,
        [string] $TaskName
    )

    $outPath = Join-Path $fullLogDir "$Name.out.log"
    $errPath = Join-Path $fullLogDir "$Name.err.log"
    $process = Start-Process `
        -FilePath (Join-Path $root "gradlew.bat") `
        -ArgumentList "--no-daemon --no-configuration-cache --console=plain $TaskName" `
        -WorkingDirectory $root `
        -RedirectStandardOutput $outPath `
        -RedirectStandardError $errPath `
        -PassThru `
        -WindowStyle Hidden
    Write-Host "[full-hiro] $Name pid=$($process.Id)"
    return $process
}

function Get-TextFile {
    param([string] $Path)
    if (!(Test-Path $Path)) {
        return ""
    }
    try {
        return Get-Content -LiteralPath $Path -Encoding UTF8 -Raw -ErrorAction Stop
    } catch {
        return ""
    }
}

function Wait-ServerReady {
    param([int] $TimeoutSec)

    $deadline = (Get-Date).AddSeconds($TimeoutSec)
    $latest = Join-Path $serverDir "logs\latest.log"
    while ((Get-Date) -lt $deadline) {
        $text = Get-TextFile $latest
        if ($text -match "Done \(" -or $text -match "For help, type") {
            return $true
        }
        Start-Sleep -Seconds 1
    }
    return $false
}

function Wait-PlayersJoined {
    param(
        [string[]] $Players,
        [int] $TimeoutSec
    )

    $deadline = (Get-Date).AddSeconds($TimeoutSec)
    $latest = Join-Path $serverDir "logs\latest.log"
    while ((Get-Date) -lt $deadline) {
        $text = Get-TextFile $latest
        $ok = $true
        foreach ($player in $Players) {
            if ($text -notmatch [regex]::Escape("$player joined the game")) {
                $ok = $false
                break
            }
        }
        if ($ok) {
            return $true
        }
        Start-Sleep -Seconds 1
    }
    return $false
}

function Wait-LogPattern {
    param(
        [string] $Pattern,
        [int] $TimeoutSec
    )

    $deadline = (Get-Date).AddSeconds($TimeoutSec)
    $latest = Join-Path $serverDir "logs\latest.log"
    while ((Get-Date) -lt $deadline) {
        $text = Get-TextFile $latest
        if ($text -match $Pattern) {
            return $true
        }
        Start-Sleep -Seconds 1
    }
    return $false
}

function Wait-DoneFile {
    param([int] $TimeoutSec)

    $deadline = (Get-Date).AddSeconds($TimeoutSec)
    while ((Get-Date) -lt $deadline) {
        if (Test-Path $doneFile) {
            return $true
        }
        Start-Sleep -Seconds 1
    }
    return $false
}

function Stop-TrackedProcess {
    param(
        [System.Diagnostics.Process] $Process,
        [string] $Name
    )

    if ($null -eq $Process) {
        return
    }
    try {
        $Process.Refresh()
        if (!$Process.HasExited) {
            Write-Host "[full-hiro] stopping $Name pid=$($Process.Id)"
            Stop-Process -Id $Process.Id -Force -ErrorAction SilentlyContinue
        }
    } catch {
    }
}

Set-Content -LiteralPath (Join-Path $serverDir "eula.txt") -Encoding UTF8 -Value @(
    "# Accepted for local dev full-flow test.",
    "eula=true"
)
Set-Content -LiteralPath $controlFile -Encoding UTF8 -Value "start"
Remove-Item -Force -ErrorAction SilentlyContinue (Join-Path $serverDir ".hiro_timeline_restart.flag")
Remove-Item -Force -ErrorAction SilentlyContinue (Join-Path $serverDir "world\.hiro_timeline_restart.flag")
Remove-Item -Force -ErrorAction SilentlyContinue $doneFile

$server = $null
$server2 = $null
$client1 = $null
$client2 = $null

try {
    $server = Start-ServerRun 1
    if (!(Wait-ServerReady $ServerTimeoutSec)) {
        throw "server did not become ready before timeout"
    }
    Write-Host "[full-hiro] server ready"

    $client1 = Start-ClientRun -Name "client1" -TaskName "runHiroFullClient1"
    Start-Sleep -Seconds 4
    $client2 = Start-ClientRun -Name "client2" -TaskName "runHiroFullClient2"

    if (!(Wait-PlayersJoined @("DevClient1", "DevClient2") $JoinTimeoutSec)) {
        throw "both clients did not join before timeout"
    }
    Write-Host "[full-hiro] both clients joined"

    if (!(Wait-LogPattern "Hiro full-flow automation rollback requested=true" 120)) {
        throw "server automation did not request rollback before timeout"
    }
    Write-Host "[full-hiro] rollback requested by server automation"

    $exited = $server.Process.WaitForExit(180000)
    if (!$exited) {
        throw "server did not exit for rollback before timeout"
    }
    Write-Host "[full-hiro] server#1 exited code=$($server.Process.ExitCode)"
    $flagRoot = Test-Path (Join-Path $serverDir ".hiro_timeline_restart.flag")
    $flagWorld = Test-Path (Join-Path $serverDir "world\.hiro_timeline_restart.flag")
    if ($server.Process.ExitCode -ne 42 -and !$flagRoot -and !$flagWorld) {
        throw "rollback did not produce restart signal; exit=$($server.Process.ExitCode)"
    }

    Set-Content -LiteralPath $controlFile -Encoding UTF8 -Value "verify"
    Remove-Item -Force -ErrorAction SilentlyContinue (Join-Path $serverDir ".hiro_timeline_restart.flag")
    Remove-Item -Force -ErrorAction SilentlyContinue (Join-Path $serverDir "world\.hiro_timeline_restart.flag")
    $server2 = Start-ServerRun 2
    if (!(Wait-ServerReady $ServerTimeoutSec)) {
        throw "restarted server did not become ready before timeout"
    }
    Write-Host "[full-hiro] restarted server ready"

    if (!(Wait-DoneFile $JoinTimeoutSec)) {
        throw "clients did not rejoin after restart before timeout"
    }
    Write-Host "[full-hiro] both clients rejoined after rollback restart"

    $timelineRoot = Join-Path $serverDir "world\manosaba_timeline"
    $current = (Get-TextFile (Join-Path $timelineRoot "current_snapshot.txt")).Trim()
    $snapshots = @(Get-ChildItem -LiteralPath (Join-Path $timelineRoot "snapshots") -Directory -ErrorAction SilentlyContinue)
    $branches = @(Get-ChildItem -LiteralPath (Join-Path $timelineRoot "branches") -Directory -ErrorAction SilentlyContinue)
    Write-Host "[full-hiro] current_snapshot=$current snapshots=$($snapshots.Count) branches=$($branches.Count)"

    [void] $server2.Process.WaitForExit(60000)
    Write-Host "[full-hiro] server#2 exited code=$($server2.Process.ExitCode)"
} finally {
    Remove-Item -Force -ErrorAction SilentlyContinue $controlFile
    Stop-TrackedProcess $client1 "client1"
    Stop-TrackedProcess $client2 "client2"
    if ($server) {
        Stop-TrackedProcess $server.Process "server#1"
        $server.OutWriter.Dispose()
        $server.ErrWriter.Dispose()
    }
    if ($server2) {
        Stop-TrackedProcess $server2.Process "server#2"
        $server2.OutWriter.Dispose()
        $server2.ErrWriter.Dispose()
    }
}
