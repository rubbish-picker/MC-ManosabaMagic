@echo off
setlocal enabledelayedexpansion

REM Preferred layout for packaged dedicated server:
REM   server\
REM     run.bat                (this file)
REM     dedicated\run.bat      (NeoForge installer script)
REM
REM If dedicated\run.bat does not exist, fallback to dev server:
REM   ..\gradlew.bat runServer

set "SERVER_DIR=%~dp0"
set "ROOT_DIR=%SERVER_DIR%.."
set "EXITCODE=1"

if exist "%SERVER_DIR%dedicated\run.bat" (
  echo [manosabamagic] starting dedicated server via "%SERVER_DIR%dedicated\run.bat"
  pushd "%SERVER_DIR%dedicated"
  call run.bat
  set "EXITCODE=%ERRORLEVEL%"
  popd
  exit /b %EXITCODE%
)

if exist "%ROOT_DIR%\gradlew.bat" (
  echo [manosabamagic] dedicated\run.bat not found, fallback to dev server (gradlew runServer, interactive mode)
  pushd "%ROOT_DIR%"
  del /f /q "run-server\.hiro_timeline_restart.flag" >nul 2>nul
  del /f /q "run-server\world\.hiro_timeline_restart.flag" >nul 2>nul
  call gradlew.bat --no-daemon --console=plain runServer
  set "EXITCODE=%ERRORLEVEL%"
  if exist "run-server\.hiro_timeline_restart.flag" (
    echo [manosabamagic] detected hiro timeline restart flag at run-server root, remapping server exit to 42
    del /f /q "run-server\.hiro_timeline_restart.flag" >nul 2>nul
    set "EXITCODE=42"
  ) else if exist "run-server\world\.hiro_timeline_restart.flag" (
    echo [manosabamagic] detected hiro timeline restart flag in world folder, remapping server exit to 42
    del /f /q "run-server\world\.hiro_timeline_restart.flag" >nul 2>nul
    set "EXITCODE=42"
  )
  popd
  exit /b %EXITCODE%
)

echo [manosabamagic] ERROR: no launcher found.
echo [manosabamagic] expected one of:
echo [manosabamagic]   1) %SERVER_DIR%dedicated\run.bat
echo [manosabamagic]   2) %ROOT_DIR%\gradlew.bat
exit /b 1
