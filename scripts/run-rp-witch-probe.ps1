param(
    [int]$TimeoutSeconds = 180
)

$ErrorActionPreference = "Stop"
$repo = Resolve-Path (Join-Path $PSScriptRoot "..")
$runDir = Join-Path $repo "run-server"
$control = Join-Path $runDir "rp-witch-probe-control.txt"
$done = Join-Path $runDir "rp-witch-probe-done.txt"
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
    throw "RP witch probe timed out after $TimeoutSeconds seconds."
}

Remove-Item -LiteralPath $control -ErrorAction SilentlyContinue

if (-not (Test-Path -LiteralPath $done)) {
    if (Test-Path -LiteralPath $log) {
        Get-Content -LiteralPath $log -Encoding UTF8 -Tail 120
    }
    throw "RP witch probe did not produce $done."
}

$result = Get-Content -LiteralPath $done -Encoding UTF8
$listenerUnsettledTwenty = (($result | Select-String -Pattern '^listener_unsettled_twenty=(true|false)$').Matches.Groups[1].Value)
$speakerCountsAsListener = (($result | Select-String -Pattern '^speaker_counts_as_listener=(true|false)$').Matches.Groups[1].Value)
$highConfidenceAppliesAndClears = (($result | Select-String -Pattern '^high_confidence_applies_and_clears=(true|false)$').Matches.Groups[1].Value)
$lowConfidenceClearsWithoutDelta = (($result | Select-String -Pattern '^low_confidence_clears_without_delta=(true|false)$').Matches.Groups[1].Value)
$payloadSeparatesHistoryAndNew = (($result | Select-String -Pattern '^payload_separates_history_and_new=(true|false)$').Matches.Groups[1].Value)
$payloadKeepsSceneSnapshot = (($result | Select-String -Pattern '^payload_keeps_scene_snapshot=(true|false)$').Matches.Groups[1].Value)
$payloadKeepsConversationTranscript = (($result | Select-String -Pattern '^payload_keeps_conversation_transcript=(true|false)$').Matches.Groups[1].Value)
$payloadKeepsSafeRequestLog = (($result | Select-String -Pattern '^payload_keeps_safe_request_log=(true|false)$').Matches.Groups[1].Value)
$payloadCorrelatesRequestAndSettlement = (($result | Select-String -Pattern '^payload_correlates_request_and_settlement=(true|false)$').Matches.Groups[1].Value)
$payloadCorrelatesRequestAndError = (($result | Select-String -Pattern '^payload_correlates_request_and_error=(true|false)$').Matches.Groups[1].Value)

if ($listenerUnsettledTwenty -ne "true" -or $speakerCountsAsListener -ne "true") {
    throw "RP witch probe expected listener windows to collect 20 messages and include the speaker."
}
if ($highConfidenceAppliesAndClears -ne "true") {
    throw "RP witch probe expected high-confidence synthetic review to apply delta and clear pending messages."
}
if ($lowConfidenceClearsWithoutDelta -ne "true") {
    throw "RP witch probe expected low-confidence synthetic review to clear without changing score."
}
if ($payloadSeparatesHistoryAndNew -ne "true") {
    throw "RP witch probe expected LLM payload to separate context-only history from new settlement messages."
}
if ($payloadKeepsSceneSnapshot -ne "true") {
    throw "RP witch probe expected LLM payload to keep timestamp, dimension, position, heard text, and settlement flags."
}
if ($payloadKeepsConversationTranscript -ne "true") {
    throw "RP witch probe expected LLM payload to include a chronological conversation transcript for story understanding."
}
if ($payloadKeepsSafeRequestLog -ne "true") {
    throw "RP witch probe expected review request diagnostics to keep replayable payload data without llm_api_key."
}
if ($payloadCorrelatesRequestAndSettlement -ne "true") {
    throw "RP witch probe expected review request and settlement diagnostics to share the same review_request_id."
}
if ($payloadCorrelatesRequestAndError -ne "true") {
    throw "RP witch probe expected review request and error diagnostics to share the same review_request_id."
}

$result
