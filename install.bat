@echo off
setlocal
title FTB University 1.19 v1.5.3 (Path Traced + Distant Horizons) - 1-Click Installer
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0install.ps1" %*
if errorlevel 1 (
    echo.
    echo Installer exited with error %ERRORLEVEL%.
    pause
)
endlocal
