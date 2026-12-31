param(
    [int]$TimeoutSeconds = 180
)

$ErrorActionPreference = "Stop"
$repo = Resolve-Path (Join-Path $PSScriptRoot "..")
$runDir = Join-Path $repo "run-server"
$control = Join-Path $runDir "mago-sound-probe-control.txt"
$done = Join-Path $runDir "mago-sound-probe-done.txt"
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
    throw "Mago sound probe timed out after $TimeoutSeconds seconds."
}

Remove-Item -LiteralPath $control -ErrorAction SilentlyContinue

if (-not (Test-Path -LiteralPath $done)) {
    if (Test-Path -LiteralPath $log) {
        Get-Content -LiteralPath $log -Encoding UTF8 -Tail 120
    }
    throw "Mago sound probe did not produce $done."
}

$result = Get-Content -LiteralPath $done -Encoding UTF8
$regularSeesObserved = (($result | Select-String -Pattern '^regular_sees_observed=(true|false)$').Matches.Groups[1].Value)
$regularSeesHiroVoice = (($result | Select-String -Pattern '^regular_sees_hiro_voice=(true|false)$').Matches.Groups[1].Value)
$witchSeesObserved = (($result | Select-String -Pattern '^witch_sees_observed=(true|false)$').Matches.Groups[1].Value)
$witchSeesHiroVoice = (($result | Select-String -Pattern '^witch_sees_hiro_voice=(true|false)$').Matches.Groups[1].Value)
$witchSeesUnobservedSound = (($result | Select-String -Pattern '^witch_sees_unobserved_sound=(true|false)$').Matches.Groups[1].Value)
$regularCandidateAddedAfterToggle = (($result | Select-String -Pattern '^regular_candidate_added_after_toggle=(true|false)$').Matches.Groups[1].Value)
$regularCandidateFavoriteAfterToggle = (($result | Select-String -Pattern '^regular_candidate_favorite_after_toggle=(true|false)$').Matches.Groups[1].Value)
$witchObservedFavorite = (($result | Select-String -Pattern '^witch_observed_favorite=(true|false)$').Matches.Groups[1].Value)
$witchObservedBlocked = (($result | Select-String -Pattern '^witch_observed_blocked=(true|false)$').Matches.Groups[1].Value)
$witchHiroSelected = (($result | Select-String -Pattern '^witch_hiro_selected=(true|false)$').Matches.Groups[1].Value)
$witchMimicHiro = (($result | Select-String -Pattern '^witch_mimic_hiro=(true|false)$').Matches.Groups[1].Value)
$witchVoiceWrittenAfterSelect = (($result | Select-String -Pattern '^witch_voice_written_after_select=(true|false)$').Matches.Groups[1].Value)
$witchObservedWrittenAfterOps = (($result | Select-String -Pattern '^witch_observed_written_after_ops=(true|false)$').Matches.Groups[1].Value)

if ($regularSeesObserved -ne "false" -or $regularSeesHiroVoice -ne "false") {
    throw "Mago sound probe expected regular Mago not to see unheard global candidates."
}
if ($witchSeesObserved -ne "true" -or $witchSeesHiroVoice -ne "true") {
    throw "Mago sound probe expected witch Mago to see observed sounds and all role voices."
}
if ($witchSeesUnobservedSound -ne "false") {
    throw "Mago sound probe expected witch Mago not to see arbitrary unobserved sounds."
}
if ($regularCandidateAddedAfterToggle -ne "false" -or $regularCandidateFavoriteAfterToggle -ne "false") {
    throw "Mago sound probe expected regular Mago not to operate unheard global candidates."
}
if ($witchObservedFavorite -ne "true" -or $witchObservedBlocked -ne "true") {
    throw "Mago sound probe expected witch Mago to favorite and block an observed candidate."
}
if ($witchHiroSelected -ne "true" -or $witchMimicHiro -ne "true") {
    throw "Mago sound probe expected witch Mago to select and mimic Hiro voice."
}
if ($witchVoiceWrittenAfterSelect -ne "true" -or $witchObservedWrittenAfterOps -ne "true") {
    throw "Mago sound probe expected operated candidates to be written into personal heard data."
}

$result
