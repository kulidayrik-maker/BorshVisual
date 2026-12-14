@echo off
setlocal
cd /d "%~dp0"
set "SCRIPT=%~dp0auth_server\issue_funpay.py"

if not exist "%SCRIPT%" (
  echo ERROR: auth_server\issue_funpay.py was not found.
  echo Put this BAT in the BorshVisual project root, next to the auth_server folder.
  pause
  exit /b 1
)

where py >nul 2>nul
if not errorlevel 1 (
  py -3 "%SCRIPT%"
) else (
  python "%SCRIPT%"
)
set "RESULT=%ERRORLEVEL%"

if not "%RESULT%"=="0" (
  echo.
  echo ERROR: Key generation failed. Check Worker URL, Admin Key and connection.
  pause
  exit /b %RESULT%
)

echo.
echo Done. The file funpay-delivery-items.txt contains keys only.
pause
exit /b 0
