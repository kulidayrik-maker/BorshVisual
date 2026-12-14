@echo off
setlocal EnableExtensions
chcp 65001 >nul

rem Locate the real generator even if this BAT is one folder above the project.
set "SCRIPT="
for /r "%~dp0" %%F in (issue_funpay.py) do (
    if not defined SCRIPT set "SCRIPT=%%~fF"
)
if not defined SCRIPT for /r "%~dp0.." %%F in (issue_funpay.py) do (
    if not defined SCRIPT set "SCRIPT=%%~fF"
)

if not defined SCRIPT (
    echo ERROR: Cannot find auth_server\issue_funpay.py.
    echo Put this BAT in the extracted BorshVisual folder,
    echo or one folder above it. Keep the auth_server folder.
    echo Searched from: "%~dp0"
    pause
    exit /b 1
)

rem Run from project root so the TXT file is created beside the project files.
for %%I in ("%SCRIPT%") do set "AUTH_DIR=%%~dpI"
for %%I in ("%AUTH_DIR%..") do set "PROJECT_ROOT=%%~fI"
pushd "%PROJECT_ROOT%"
set "PYTHONUTF8=1"
set "PYTHONIOENCODING=utf-8"

where py >nul 2>nul
if not errorlevel 1 (
    py -3 -X utf8 "%SCRIPT%"
    if errorlevel 1 goto failed
    goto success
)

where python >nul 2>nul
if not errorlevel 1 (
    python -X utf8 "%SCRIPT%"
    if errorlevel 1 goto failed
    goto success
)

echo ERROR: Python 3 was not found. Install Python 3 and try again.
goto failed

:success
echo.
echo SUCCESS: Check funpay-delivery-items.txt in:
echo "%PROJECT_ROOT%"
echo Copy ONLY the keys into FunPay auto-delivery.
popd
pause
exit /b 0

:failed
echo.
echo ERROR: Key generation failed. Check the message above.
popd
pause
exit /b 1
