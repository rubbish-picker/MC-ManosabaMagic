$ErrorActionPreference = "Stop"

$repo = Resolve-Path (Join-Path $PSScriptRoot "..")
$sample = Join-Path $env:TEMP "manosaba-rp-review-replay-probe.jsonl"
$utf8NoBom = [System.Text.UTF8Encoding]::new($false)

$rows = @()
foreach ($index in 1..2) {
    $entry = [ordered]@{
        type = "rp_witch_review_request"
        review_schema_version = "rp_witch_review_v2"
        review_request_id = "sample-review-$index"
        time = "2026-07-02T00:00:00Z"
        listener_uuid = "00000000-0000-0000-0000-00000000000$index"
        listener_name = "RpProbeListener$index"
        listener_role = "hanna"
        settlement_message_ids = @($index)
        payload = [ordered]@{
            witch_factor_review = $true
            review_schema_version = "rp_witch_review_v2"
            listener = [ordered]@{
                name = "RpProbeListener$index"
                role = "hanna"
            }
            settlement_message_ids = @($index)
            context_messages = @(
                [ordered]@{ id = 1; to_settle = $false },
                [ordered]@{ id = $index; to_settle = $true }
            )
            context_only_messages = @(
                [ordered]@{ id = 1; to_settle = $false }
            )
            new_messages_to_settle = @(
                [ordered]@{ id = $index; to_settle = $true }
            )
            conversation_transcript_for_model = [ordered]@{
                order = "chronological"
                listener_scope = "only messages this listener heard"
                history_context = @("[context id=1] old $index")
                new_settlement = @("[settle id=$index] new $index")
            }
        }
    }
    $rows += ($entry | ConvertTo-Json -Depth 100 -Compress)
}

[System.IO.File]::WriteAllText($sample, (($rows -join [Environment]::NewLine) + [Environment]::NewLine), $utf8NoBom)

$replayScript = Join-Path $repo "scripts\replay-rp-witch-review.ps1"

$listOutput = @(& $replayScript -LogPath $sample -List -Recent 2 6>&1)
if (-not $?) {
    throw "replay-rp-witch-review.ps1 list mode failed."
}

$latestOutput = @(& $replayScript -LogPath $sample -Latest 6>&1)
if (-not $?) {
    throw "replay-rp-witch-review.ps1 latest mode failed."
}

$idOutput = @(& $replayScript -LogPath $sample -ReviewRequestId "sample-review-1" 6>&1)
if (-not $?) {
    throw "replay-rp-witch-review.ps1 id mode failed."
}

$listHasBoth = (($listOutput -join "`n") -match "sample-review-1") -and (($listOutput -join "`n") -match "sample-review-2")
$latestSelectsSecond = (($latestOutput -join "`n") -match "REVIEW_REQUEST_ID: sample-review-2")
$idSelectsFirst = (($idOutput -join "`n") -match "REVIEW_REQUEST_ID: sample-review-1")
$dryRunKeepsKeyOut = (($latestOutput -join "`n") -match "LOG_PAYLOAD_HAS_KEY: false")
$doesNotCallLlm = (($latestOutput -join "`n") -match "MODE: dry-run")

if (-not $listHasBoth) {
    throw "RP witch replay probe expected list mode to show both sample review ids."
}
if (-not $latestSelectsSecond) {
    throw "RP witch replay probe expected latest mode to select sample-review-2."
}
if (-not $idSelectsFirst) {
    throw "RP witch replay probe expected id mode to select sample-review-1."
}
if (-not $dryRunKeepsKeyOut -or -not $doesNotCallLlm) {
    throw "RP witch replay probe expected dry-run mode to keep llm_api_key out and avoid LLM replay."
}

$pythonTest = Join-Path $repo "src\main\python\test_anan_spell_service.py"
$pythonConfig = Join-Path $repo "run\config\manosabamagic-server.toml"
$pythonOutput = @(& python $pythonTest --config $pythonConfig --test witch-review 6>&1)
if (-not $?) {
    throw "RP witch Python sidecar witch-review test failed: $($pythonOutput -join "`n")"
}
$pythonJson = ($pythonOutput -join "`n") | ConvertFrom-Json
$witchReviewResult = $pythonJson.results.PSObject.Properties["witch-review"].Value
$pythonWitchReviewPass = [bool]$witchReviewResult.pass
if (-not $pythonWitchReviewPass) {
    throw "RP witch Python sidecar witch-review test did not pass: $($pythonOutput -join "`n")"
}

Write-Host "list_has_both=$listHasBoth"
Write-Host "latest_selects_second=$latestSelectsSecond"
Write-Host "id_selects_first=$idSelectsFirst"
Write-Host "dry_run_keeps_key_out=$dryRunKeepsKeyOut"
Write-Host "does_not_call_llm=$doesNotCallLlm"
Write-Host "python_witch_review_pass=$pythonWitchReviewPass"
