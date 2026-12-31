param(
    [string]$LogPath,
    [string]$ReviewRequestId = "",
    [switch]$Latest,
    [switch]$List,
    [int]$Recent = 10,
    [switch]$RunLlm,
    [string]$ApiKey = $env:ANAN_LLM_API_KEY,
    [string]$PythonExe = "python",
    [string]$ServicePath
)

$ErrorActionPreference = "Stop"
$repo = Resolve-Path (Join-Path $PSScriptRoot "..")

if ([string]::IsNullOrWhiteSpace($LogPath)) {
    $LogPath = Join-Path $repo "run-server\manosabamagic-rp\rp-witch-review-requests.jsonl"
}
if ([string]::IsNullOrWhiteSpace($ServicePath)) {
    $ServicePath = Join-Path $repo "src\main\python\anan_spell_service.py"
}

if (-not (Test-Path -LiteralPath $LogPath)) {
    throw "RP witch review request log not found: $LogPath"
}
if ($RunLlm -and -not (Test-Path -LiteralPath $ServicePath)) {
    throw "AnAn python sidecar not found: $ServicePath"
}

$records = New-Object System.Collections.Generic.List[object]
Get-Content -LiteralPath $LogPath -Encoding UTF8 | ForEach-Object {
    $line = $_
    if ([string]::IsNullOrWhiteSpace($line)) {
        return
    }
    $json = $line | ConvertFrom-Json
    if ($json.type -eq "rp_witch_review_request" -and $null -ne $json.payload) {
        $records.Add($json)
    }
}

if ($records.Count -eq 0) {
    throw "No rp_witch_review_request entries found in $LogPath"
}

if ($List) {
    $count = [Math]::Max(1, $Recent)
    $start = [Math]::Max(0, $records.Count - $count)
    for ($i = $start; $i -lt $records.Count; $i++) {
        $item = $records[$i]
        $payloadForList = $item.payload
        $listSettlementIds = @($item.settlement_message_ids)
        $listHistory = @($payloadForList.conversation_transcript_for_model.history_context)
        $listNew = @($payloadForList.conversation_transcript_for_model.new_settlement)
        Write-Host ("{0}`t{1}`t{2}`tsettle={3}`thistoryLines={4}`tnewLines={5}" -f `
                $item.review_request_id, $item.listener_name, $item.listener_role, `
                $listSettlementIds.Count, $listHistory.Count, $listNew.Count)
    }
    Write-Host "MODE: list"
    return
}

$record = $null
if (-not [string]::IsNullOrWhiteSpace($ReviewRequestId)) {
    $record = $records | Where-Object { $_.review_request_id -eq $ReviewRequestId } | Select-Object -First 1
    if ($null -eq $record) {
        throw "Review request id not found: $ReviewRequestId"
    }
} elseif ($Latest -or [string]::IsNullOrWhiteSpace($ReviewRequestId)) {
    $record = $records[$records.Count - 1]
}

$payload = $record.payload
$payload.PSObject.Properties.Remove("llm_api_key")

$settlementIds = @($record.settlement_message_ids)
$contextMessages = @($payload.context_messages)
$newMessages = @($payload.new_messages_to_settle)
$contextOnly = @($payload.context_only_messages)
$historyLines = @($payload.conversation_transcript_for_model.history_context)
$newLines = @($payload.conversation_transcript_for_model.new_settlement)

Write-Host "REVIEW_REQUEST_ID: $($record.review_request_id)"
Write-Host "LISTENER: $($record.listener_name)"
Write-Host "LISTENER_ROLE: $($record.listener_role)"
Write-Host "SETTLEMENT_MESSAGE_IDS: $($settlementIds -join ',')"
Write-Host "CONTEXT_MESSAGES: $($contextMessages.Count)"
Write-Host "NEW_MESSAGES_TO_SETTLE: $($newMessages.Count)"
Write-Host "CONTEXT_ONLY_MESSAGES: $($contextOnly.Count)"
Write-Host "TRANSCRIPT_HISTORY_LINES: $($historyLines.Count)"
Write-Host "TRANSCRIPT_NEW_LINES: $($newLines.Count)"
Write-Host "LOG_PAYLOAD_HAS_KEY: false"

if (-not $RunLlm) {
    Write-Host "MODE: dry-run"
    return
}

if ([string]::IsNullOrWhiteSpace($ApiKey)) {
    throw "RunLlm requires -ApiKey or ANAN_LLM_API_KEY."
}

$payload | Add-Member -NotePropertyName "llm_api_key" -NotePropertyValue $ApiKey -Force
$requestJson = $payload | ConvertTo-Json -Depth 100 -Compress
$output = $requestJson | & $PythonExe $ServicePath
if ($LASTEXITCODE -ne 0) {
    throw "Python sidecar exited with code $LASTEXITCODE"
}

Write-Host "MODE: replay"
$output
