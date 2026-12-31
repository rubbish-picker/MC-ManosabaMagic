param(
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
$listeners = Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue

if (-not $listeners) {
    Write-Host "VS Code debug port $Port is free."
    exit 0
}

foreach ($listener in $listeners) {
    $processId = [int] $listener.OwningProcess
    if ($processId -le 0) {
        continue
    }

    $processInfo = Get-CimInstance Win32_Process -Filter "ProcessId = $processId" -ErrorAction SilentlyContinue
    if ($null -eq $processInfo) {
        continue
    }

    $commandLine = [string] $processInfo.CommandLine
    $isWorkspaceJavaDebug =
        $processInfo.Name -ieq "java.exe" `
        -and $commandLine.IndexOf($workspaceText, [StringComparison]::OrdinalIgnoreCase) -ge 0 `
        -and $commandLine.IndexOf("jdwp", [StringComparison]::OrdinalIgnoreCase) -ge 0

    if (-not $isWorkspaceJavaDebug) {
        throw "Port $Port is busy by PID $processId ($($processInfo.Name)), but it is not this workspace's Java debug process. Close it or change the VS Code debug port."
    }

    Write-Host "Stopping stale VS Code debug Java process PID $processId on port $Port."
    Stop-Process -Id $processId -Force
}

$deadline = (Get-Date).AddSeconds(5)
do {
    Start-Sleep -Milliseconds 100
    $remaining = Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue
} while ($remaining -and (Get-Date) -lt $deadline)

if ($remaining) {
    throw "Port $Port is still busy after stopping stale Java debug processes."
}

Write-Host "VS Code debug port $Port is ready."
