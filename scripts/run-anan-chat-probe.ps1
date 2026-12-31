param(
    [int]$TimeoutSeconds = 180
)

$ErrorActionPreference = "Stop"
$repo = Resolve-Path (Join-Path $PSScriptRoot "..")
$runDir = Join-Path $repo "run-server"
$control = Join-Path $runDir "anan-chat-probe-control.txt"
$done = Join-Path $runDir "anan-chat-probe-done.txt"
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
    throw "Anan chat probe timed out after $TimeoutSeconds seconds."
}

Remove-Item -LiteralPath $control -ErrorAction SilentlyContinue

if (-not (Test-Path -LiteralPath $done)) {
    if (Test-Path -LiteralPath $log) {
        Get-Content -LiteralPath $log -Encoding UTF8 -Tail 120
    }
    throw "Anan chat probe did not produce $done."
}

$result = Get-Content -LiteralPath $done -Encoding UTF8
$bracketSentenceResolves = (($result | Select-String -Pattern '^bracket_sentence_resolves=(true|false)$').Matches.Groups[1].Value)
$middleBracketResolves = (($result | Select-String -Pattern '^middle_bracket_resolves=(true|false)$').Matches.Groups[1].Value)
$plainSentenceResolves = (($result | Select-String -Pattern '^plain_sentence_resolves=(true|false)$').Matches.Groups[1].Value)
$blankResolves = (($result | Select-String -Pattern '^blank_resolves=(true|false)$').Matches.Groups[1].Value)
$configuredRadius = [double](($result | Select-String -Pattern '^configured_radius=([0-9.]+)$').Matches.Groups[1].Value)
$defaultCallRadius = [double](($result | Select-String -Pattern '^default_call_radius=([0-9.]+)$').Matches.Groups[1].Value)
$walkDroppedUnknownArg = (($result | Select-String -Pattern '^walk_dropped_unknown_arg=(true|false)$').Matches.Groups[1].Value)
$walkIsContinuous = (($result | Select-String -Pattern '^walk_is_continuous=(true|false)$').Matches.Groups[1].Value)
$preventAttackIsOneShot = (($result | Select-String -Pattern '^prevent_attack_is_one_shot=(true|false)$').Matches.Groups[1].Value)
$stopClearsHorizontalMotion = (($result | Select-String -Pattern '^stop_clears_horizontal_motion=(true|false)$').Matches.Groups[1].Value)
$walkMovesForward = (($result | Select-String -Pattern '^walk_moves_forward=(true|false)$').Matches.Groups[1].Value)
$lookDirectionApplied = (($result | Select-String -Pattern '^look_direction_applied=(true|false)$').Matches.Groups[1].Value)
$jumpAddsUpwardMotion = (($result | Select-String -Pattern '^jump_adds_upward_motion=(true|false)$').Matches.Groups[1].Value)
$attackPrevented = (($result | Select-String -Pattern '^attack_prevented=(true|false)$').Matches.Groups[1].Value)
$interactionPrevented = (($result | Select-String -Pattern '^interaction_prevented=(true|false)$').Matches.Groups[1].Value)
$creativeAttackPrevented = (($result | Select-String -Pattern '^creative_attack_prevented=(true|false)$').Matches.Groups[1].Value)
$inputControlVisualEligible = (($result | Select-String -Pattern '^input_control_visual_eligible=(true|false)$').Matches.Groups[1].Value)
$slowFieldVisualEligible = (($result | Select-String -Pattern '^slow_field_visual_eligible=(true|false)$').Matches.Groups[1].Value)
$puppetStringPointCount = [int](($result | Select-String -Pattern '^puppet_string_point_count=(\d+)$').Matches.Groups[1].Value)

if ($bracketSentenceResolves -ne "false" -or $middleBracketResolves -ne "false") {
    throw "Anan chat probe expected writing-board marker sentences not to resolve."
}
if ($plainSentenceResolves -ne "true" -or $blankResolves -ne "false") {
    throw "Anan chat probe expected plain nonblank chat to resolve and blank chat to skip."
}
if ([Math]::Abs($configuredRadius - 8.0) -gt 0.001 -or [Math]::Abs($defaultCallRadius - 8.0) -gt 0.001) {
    throw "Anan chat probe expected default radius 8.0, got config=$configuredRadius call=$defaultCallRadius."
}
if ($walkDroppedUnknownArg -ne "true" -or $walkIsContinuous -ne "true" -or $preventAttackIsOneShot -ne "true") {
    throw "Anan chat probe expected input-control function metadata/sanitization to be correct."
}
if ($stopClearsHorizontalMotion -ne "true" -or $walkMovesForward -ne "true" -or $lookDirectionApplied -ne "true" -or $jumpAddsUpwardMotion -ne "true") {
    throw "Anan chat probe expected movement/look/jump input controls to apply."
}
if ($attackPrevented -ne "true" -or $interactionPrevented -ne "true" -or $creativeAttackPrevented -ne "false") {
    throw "Anan chat probe expected attack/interaction prevention to apply only to non-creative targets."
}
if ($inputControlVisualEligible -ne "true" -or $slowFieldVisualEligible -ne "false" -or $puppetStringPointCount -lt 10) {
    throw "Anan chat probe expected puppet-line visual path for input-control functions only."
}

$result
