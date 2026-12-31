@echo off
setlocal enabledelayedexpansion

if "%~1"=="" (
  echo Usage: grant-op.bat ^<playerName^>
  echo Example: grant-op.bat Dev
  exit /b 1
)

set "PLAYER=%~1"
set "ROOT_DIR=%~dp0.."
set "RUN_DIR=%ROOT_DIR%\run-server"
if not exist "%RUN_DIR%\usercache.json" set "RUN_DIR=%ROOT_DIR%\run"
set "USERCACHE=%RUN_DIR%\usercache.json"
set "OPS=%RUN_DIR%\ops.json"

if not exist "%USERCACHE%" (
  echo [grant-op] usercache.json not found: %USERCACHE%
  echo [grant-op] Let the player join once, then retry.
  exit /b 2
)

powershell -NoProfile -ExecutionPolicy Bypass -Command ^
  "$name='%PLAYER%';" ^
  "$userCachePath='%USERCACHE%';" ^
  "$opsPath='%OPS%';" ^
  "$users=Get-Content -Raw -Encoding UTF8 $userCachePath | ConvertFrom-Json;" ^
  "$u=$users | Where-Object { $_.name -eq $name } | Select-Object -First 1;" ^
  "if(-not $u){ Write-Host '[grant-op] player not found in usercache:' $name; exit 3 };" ^
  "$ops=@();" ^
  "if(Test-Path $opsPath){ $raw=Get-Content -Raw -Encoding UTF8 $opsPath; if($raw.Trim().Length -gt 0){ $ops=$raw | ConvertFrom-Json } };" ^
  "if($ops -isnot [System.Collections.IEnumerable] -or $ops -is [string]){ $ops=@($ops) };" ^
  "$ops=@($ops | Where-Object { $_.uuid -ne $u.uuid });" ^
  "$ops += [pscustomobject]@{ uuid=$u.uuid; name=$u.name; level=4; bypassesPlayerLimit=$false };" ^
  "$json=ConvertTo-Json -InputObject @($ops) -Depth 5;" ^
  "Set-Content -Path $opsPath -Value $json -Encoding UTF8;" ^
  "Write-Host '[grant-op] granted OP to' $u.name '(' $u.uuid ')'"

set "EXITCODE=%ERRORLEVEL%"
exit /b %EXITCODE%
