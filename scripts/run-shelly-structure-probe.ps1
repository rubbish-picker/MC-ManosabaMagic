param(
    [int]$TimeoutSeconds = 180
)

$ErrorActionPreference = "Stop"
$repo = Resolve-Path (Join-Path $PSScriptRoot "..")
$runDir = Join-Path $repo "run-server"
$control = Join-Path $runDir "shelly-structure-probe-control.txt"
$done = Join-Path $runDir "shelly-structure-probe-done.txt"
$log = Join-Path $runDir "logs\latest.log"

New-Item -ItemType Directory -Force -Path $runDir | Out-Null
Remove-Item -LiteralPath $done -ErrorAction SilentlyContinue
$utf8NoBom = New-Object System.Text.UTF8Encoding($false)
[System.IO.File]::WriteAllText($control, "start", $utf8NoBom)

$process = Start-Process -FilePath (Join-Path $repo "gradlew.bat") `
    -ArgumentList "runServer" `
    -WorkingDirectory $repo `
    -PassThru `
    -NoNewWindow

$deadline = (Get-Date).AddSeconds($TimeoutSeconds)
while (-not $process.HasExited -and (Get-Date) -lt $deadline) {
    Start-Sleep -Milliseconds 500
    $process.Refresh()
}

if (-not $process.HasExited) {
    Stop-Process -Id $process.Id -Force
    throw "Shelly structure probe timed out after $TimeoutSeconds seconds."
}

Remove-Item -LiteralPath $control -ErrorAction SilentlyContinue

if (-not (Test-Path -LiteralPath $done)) {
    if (Test-Path -LiteralPath $log) {
        Get-Content -LiteralPath $log -Encoding UTF8 -Tail 120
    }
    throw "Shelly structure probe did not produce $done."
}

$result = Get-Content -LiteralPath $done -Encoding UTF8
$pickupStarted = (($result | Select-String -Pattern '^pickup_started=(true|false)$').Matches.Groups[1].Value)
$originCleared = (($result | Select-String -Pattern '^origin_cleared=(true|false)$').Matches.Groups[1].Value)
$released = (($result | Select-String -Pattern '^released=(true|false)$').Matches.Groups[1].Value)
$entityCleared = (($result | Select-String -Pattern '^carried_entity_cleared=(true|false)$').Matches.Groups[1].Value)
$landed = (($result | Select-String -Pattern '^landed_as_block=(true|false)$').Matches.Groups[1].Value)
$replaceable = (($result | Select-String -Pattern '^replaceable_overwritten=(true|false)$').Matches.Groups[1].Value)
$nbt = (($result | Select-String -Pattern '^block_entity_nbt_restored=(true|false)$').Matches.Groups[1].Value)
$createCompat = (($result | Select-String -Pattern '^create_compat_available=(true|false)$').Matches.Groups[1].Value)
$originalGlue = (($result | Select-String -Pattern '^original_glue_spawned=(true|false)$').Matches.Groups[1].Value)
$pickupSource = (($result | Select-String -Pattern '^pickup_source=(.*)$').Matches.Groups[1].Value)
$pickupGlueBoxes = (($result | Select-String -Pattern '^pickup_glue_boxes=([0-9]+)$').Matches.Groups[1].Value)
$glueRestored = (($result | Select-String -Pattern '^glue_restored=(true|false)$').Matches.Groups[1].Value)

if ($pickupStarted -ne "true" -or $originCleared -ne "true" -or $released -ne "true") {
    throw "Shelly structure probe expected pickup, origin clearing, and release."
}
if ($entityCleared -ne "true" -or $landed -ne "true") {
    throw "Shelly structure probe expected the released structure entity to settle as blocks."
}
if ($replaceable -ne "true") {
    throw "Shelly structure probe expected replaceable grass at the landing cell to be overwritten."
}
if ($nbt -ne "true") {
    throw "Shelly structure probe expected chest BlockEntity contents to survive carry and landing."
}
if ($createCompat -eq "true") {
    if ($originalGlue -ne "true") {
        throw "Shelly structure probe expected the Create Super Glue entity to be spawned."
    }
    if ($pickupSource -ne "create-super-glue") {
        throw "Shelly structure probe expected create-super-glue pickup source, got '$pickupSource'."
    }
    if ([int]$pickupGlueBoxes -lt 1) {
        throw "Shelly structure probe expected at least one carried glue box."
    }
    if ($glueRestored -ne "true") {
        throw "Shelly structure probe expected Create Super Glue to be restored after landing."
    }
}

$result
