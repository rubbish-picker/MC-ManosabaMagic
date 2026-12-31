@echo off
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0hiro-server-watchdog.ps1"
exit /b %ERRORLEVEL%
