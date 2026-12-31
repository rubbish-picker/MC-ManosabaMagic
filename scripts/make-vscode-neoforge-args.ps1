$ErrorActionPreference = "Stop"

$repoRoot = Resolve-Path (Join-Path $PSScriptRoot "..")
$moddev = Join-Path $repoRoot "build\moddev"

if (-not (Test-Path $moddev)) {
    throw "Missing build\moddev. Run a prepare*Run task first."
}

Get-ChildItem -LiteralPath $moddev -Filter "*RunProgramArgs.txt" | ForEach-Object {
    $source = $_.FullName
    $target = Join-Path $moddev ($_.BaseName + ".vscode.txt")
    $lines = Get-Content -LiteralPath $source -Encoding UTF8
    $output = New-Object System.Collections.Generic.List[string]
    $skipNextNonEmpty = $false

    foreach ($line in $lines) {
        if ($line -eq "# Main Class") {
            $skipNextNonEmpty = $true
            continue
        }
        if ($skipNextNonEmpty) {
            if (-not [string]::IsNullOrWhiteSpace($line)) {
                $skipNextNonEmpty = $false
            }
            continue
        }
        if ($line.StartsWith("#")) {
            continue
        }
        $output.Add($line)
    }

    Set-Content -LiteralPath $target -Value $output -Encoding UTF8
}
