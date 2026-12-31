$ErrorActionPreference = 'Stop'

$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$rootDir = (Resolve-Path (Join-Path $scriptDir '..')).Path
$runServerDir = Join-Path $rootDir 'run-server'
$runServerWorldDir = Join-Path $runServerDir 'world'
$rootFlag = Join-Path $runServerDir '.hiro_timeline_restart.flag'
$worldFlag = Join-Path $runServerWorldDir '.hiro_timeline_restart.flag'
$logDir = Join-Path $runServerDir 'logs'
$logFile = Join-Path $logDir 'hiro-watchdog.log'

New-Item -ItemType Directory -Force -Path $logDir | Out-Null

function Write-WatchdogLog {
    param([string]$Message)

    $line = "[hiro-watchdog] $Message"
    $timestamped = "$(Get-Date -Format 'yyyy-MM-dd HH:mm:ss.fff') $line"
    Write-Host $line
    Add-Content -Path $logFile -Value $timestamped
}

function Clear-RestartFlags {
    Remove-Item -Force -ErrorAction SilentlyContinue $rootFlag
    Remove-Item -Force -ErrorAction SilentlyContinue $worldFlag
}

function Test-RestartFlag {
    if (Test-Path $rootFlag) {
        Write-WatchdogLog 'detected hiro timeline restart flag at run-server root, forcing exit code 42'
        Remove-Item -Force -ErrorAction SilentlyContinue $rootFlag
        Remove-Item -Force -ErrorAction SilentlyContinue $worldFlag
        return $true
    }
    if (Test-Path $worldFlag) {
        Write-WatchdogLog 'detected hiro timeline restart flag in world folder, forcing exit code 42'
        Remove-Item -Force -ErrorAction SilentlyContinue $worldFlag
        return $true
    }
    return $false
}

function Start-ServerProcess {
    $dedicatedRunBat = Join-Path $scriptDir 'dedicated\run.bat'
    if (Test-Path $dedicatedRunBat) {
        Write-WatchdogLog "starting dedicated server via $dedicatedRunBat"
        $proc = Start-Process -FilePath 'cmd.exe' -ArgumentList @('/d', '/c', "call `"$dedicatedRunBat`"") -WorkingDirectory (Split-Path -Parent $dedicatedRunBat) -NoNewWindow -PassThru
        return $proc
    }

    $gradleBat = Join-Path $rootDir 'gradlew.bat'
    Write-WatchdogLog 'starting dev server via gradlew runServer'
    $proc = Start-Process -FilePath 'cmd.exe' -ArgumentList @('/d', '/c', "call `"$gradleBat`" --no-daemon --console=plain runServer") -WorkingDirectory $rootDir -NoNewWindow -PassThru
    return $proc
}

function Stop-ProcessTree {
    param([int]$ProcessId)

    if ($ProcessId -le 0) {
        return
    }

    try {
        & taskkill /PID $ProcessId /T /F | Out-Null
    }
    catch {
    }
}

Write-WatchdogLog 'killing any existing java processes before start'
Get-Process -Name java -ErrorAction SilentlyContinue | ForEach-Object {
    Write-WatchdogLog "killing java PID $($_.Id)"
    $_ | Stop-Process -Force -ErrorAction SilentlyContinue
}

while ($true) {
    Clear-RestartFlags

    $process = Start-ServerProcess
    $exitCode = $null

    while ($true) {
        Start-Sleep -Milliseconds 100

        if (Test-RestartFlag) {
            Stop-ProcessTree -ProcessId $process.Id
            try {
                $null = $process.WaitForExit(1000)
            }
            catch {
            }
            $exitCode = 42
            break
        }

        if ($null -eq $process) { break }
        $process.Refresh()
        if ($process.HasExited) {
            $exitCode = $process.ExitCode
            if (Test-RestartFlag) {
                $exitCode = 42
            }
            break
        }
    }

    if ($null -eq $exitCode) {
        $exitCode = 1
    }

    Write-WatchdogLog "server exited with code $exitCode"

    if ($exitCode -eq 42) {
        Write-WatchdogLog 'timeline switch detected, restarting server immediately'
        continue
    }

    Write-WatchdogLog "server stopped (exit $exitCode), not restarting."
    exit $exitCode
}