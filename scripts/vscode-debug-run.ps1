param(
    [Parameter(Mandatory = $true)]
    [ValidateSet("client", "client2", "server")]
    [string] $Mode,

    [Parameter(Mandatory = $true)]
    [ValidateRange(1, 65535)]
    [int] $Port,

    [string] $WorkspaceRoot = ""
)

$ErrorActionPreference = "Stop"

if ([string]::IsNullOrWhiteSpace($WorkspaceRoot)) {
    $WorkspaceRoot = Resolve-Path (Join-Path $PSScriptRoot "..")
} else {
    $WorkspaceRoot = Resolve-Path $WorkspaceRoot
}

$workspaceText = [string] $WorkspaceRoot
if ($env:JAVA_HOME) {
    $env:Path = (Join-Path $env:JAVA_HOME "bin") + ";" + $env:Path
}

function Get-WorkspaceDebugParentIds {
    param(
        [Parameter(Mandatory = $true)]
        [int[]] $ChildProcessIds
    )

    $parentIds = New-Object System.Collections.Generic.List[int]
    foreach ($childProcessId in $ChildProcessIds) {
        $child = Get-CimInstance Win32_Process -Filter "ProcessId = $childProcessId" -ErrorAction SilentlyContinue
        if ($null -eq $child) {
            continue
        }

        $parentId = [int] $child.ParentProcessId
        if ($parentId -le 0 -or $parentId -eq $PID) {
            continue
        }

        $parent = Get-CimInstance Win32_Process -Filter "ProcessId = $parentId" -ErrorAction SilentlyContinue
        if ($null -eq $parent) {
            continue
        }

        $parentCommandLine = [string] $parent.CommandLine
        $isWorkspaceLauncher =
            ($parent.Name -ieq "cmd.exe" -or $parent.Name -ieq "java.exe") `
            -and $parentCommandLine.IndexOf($workspaceText, [StringComparison]::OrdinalIgnoreCase) -ge 0 `
            -and ($parentCommandLine.IndexOf("gradlew", [StringComparison]::OrdinalIgnoreCase) -ge 0 `
                -or $parentCommandLine.IndexOf("GradleDaemon", [StringComparison]::OrdinalIgnoreCase) -ge 0 `
                -or $parentCommandLine.IndexOf("org.gradle.launcher", [StringComparison]::OrdinalIgnoreCase) -ge 0)

        if ($isWorkspaceLauncher) {
            $parentIds.Add($parentId)
        }
    }

    return @($parentIds | Sort-Object -Unique)
}

$listenersBefore = Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue
$oldProcessIds = @($listenersBefore | ForEach-Object { [int] $_.OwningProcess } | Where-Object { $_ -gt 0 } | Sort-Object -Unique)
$oldParentIds = @()
if ($oldProcessIds.Count -gt 0) {
    $oldParentIds = @(Get-WorkspaceDebugParentIds -ChildProcessIds $oldProcessIds)
}

& (Join-Path $PSScriptRoot "clear-vscode-debug-port.ps1") -Port $Port -WorkspaceRoot $workspaceText
foreach ($oldParentId in $oldParentIds) {
    Write-Host "Stopping stale VS Code debug launcher PID $oldParentId."
    Stop-Process -Id $oldParentId -Force -ErrorAction SilentlyContinue
}

Set-Location $WorkspaceRoot

switch ($Mode) {
    "client" {
        $gradleTask = "runClient"
        break
    }
    "client2" {
        $gradleTask = "runClient2"
        break
    }
    "server" {
        $gradleTask = "runServer"
        break
    }
}

Write-Host "VS Code debug launcher starting $gradleTask on port $Port."
$logDir = Join-Path $WorkspaceRoot ".vscode\debug-logs"
New-Item -ItemType Directory -Force -Path $logDir | Out-Null

$timestamp = Get-Date -Format "yyyyMMdd-HHmmss"
$stdoutLog = Join-Path $logDir "$Mode-$timestamp.out.log"
$stderrLog = Join-Path $logDir "$Mode-$timestamp.err.log"

$gradleProcess = Start-Process `
    -FilePath (Join-Path $WorkspaceRoot "gradlew.bat") `
    -ArgumentList @($gradleTask, "--debug-jvm", "--console=plain", "--no-configuration-cache") `
    -WorkingDirectory $WorkspaceRoot `
    -RedirectStandardOutput $stdoutLog `
    -RedirectStandardError $stderrLog `
    -PassThru `
    -WindowStyle Hidden

$deadline = (Get-Date).AddSeconds(120)
do {
    Start-Sleep -Milliseconds 250

    $listener = Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue |
        Where-Object { [int] $_.OwningProcess -gt 0 } |
        Select-Object -First 1

    if ($listener) {
        Write-Host "VS Code debug port $Port is listening. Logs:"
        Write-Host "  stdout: $stdoutLog"
        Write-Host "  stderr: $stderrLog"
        exit 0
    }

    if ($gradleProcess.HasExited) {
        Write-Host "Gradle exited before debug port $Port started. stdout:"
        Get-Content -LiteralPath $stdoutLog -Tail 80 -ErrorAction SilentlyContinue
        Write-Host "stderr:"
        Get-Content -LiteralPath $stderrLog -Tail 80 -ErrorAction SilentlyContinue
        exit 1
    }
} while ((Get-Date) -lt $deadline)

Write-Host "Timed out waiting for VS Code debug port $Port. stdout:"
Get-Content -LiteralPath $stdoutLog -Tail 80 -ErrorAction SilentlyContinue
Write-Host "stderr:"
Get-Content -LiteralPath $stderrLog -Tail 80 -ErrorAction SilentlyContinue
Stop-Process -Id $gradleProcess.Id -Force -ErrorAction SilentlyContinue
exit 1
