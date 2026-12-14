@echo off
setlocal EnableExtensions
chcp 65001 >nul

rem Find generator beside this BAT or in nearby project folder.
set "SCRIPT="
set "PROJECT_ROOT="
if exist "%~dp0auth_server\issue_funpay.py" (
  set "SCRIPT=%~dp0auth_server\issue_funpay.py"
  set "PROJECT_ROOT=%~dp0"
)
if not defined SCRIPT if exist "%~dp0BorshVisual-v24.4\auth_server\issue_funpay.py" (
  set "SCRIPT=%~dp0BorshVisual-v24.4\auth_server\issue_funpay.py"
  set "PROJECT_ROOT=%~dp0BorshVisual-v24.4\"
)
if not defined SCRIPT if exist "%~dp0..\auth_server\issue_funpay.py" (
  set "SCRIPT=%~dp0..\auth_server\issue_funpay.py"
  for %%I in ("%~dp0..") do set "PROJECT_ROOT=%%~fI\"
)
if not defined SCRIPT if exist "%~dp0..\BorshVisual-v24.4\auth_server\issue_funpay.py" (
  set "SCRIPT=%~dp0..\BorshVisual-v24.4\auth_server\issue_funpay.py"
  for %%I in ("%~dp0..\BorshVisual-v24.4") do set "PROJECT_ROOT=%%~fI\"
)
if not defined SCRIPT if exist "%~dp0..\..\auth_server\issue_funpay.py" (
  set "SCRIPT=%~dp0..\..\auth_server\issue_funpay.py"
  for %%I in ("%~dp0..\..") do set "PROJECT_ROOT=%%~fI\"
)
if not defined SCRIPT (
  echo ERROR: auth_server\issue_funpay.py was not found.
  echo.
  echo IMPORTANT: Do NOT run this BAT from inside a ZIP or 7-Zip window.
  echo Copy this BAT into the extracted BorshVisual-v24.4 folder,
  echo next to the auth_server folder, then double-click it there.
  echo BAT location: "%~dp0"
  pause
  exit /b 1
)

pushd "%PROJECT_ROOT%"
set "PYTHONUTF8=1"
set "PYTHONIOENCODING=utf-8"
set "PYEXE="
if defined LOCALAPPDATA if exist "%LOCALAPPDATA%\Python\pythoncore-3.14-64\python.exe" set "PYEXE=%LOCALAPPDATA%\Python\pythoncore-3.14-64\python.exe"
if not defined PYEXE for /f "delims=" %%P in ('where python 2^>nul') do if not defined PYEXE set "PYEXE=%%P"
if not defined PYEXE for /f "delims=" %%P in ('where py 2^>nul') do if not defined PYEXE set "PYEXE=%%P"
if not defined PYEXE (
  echo ERROR: Python was not found.
  popd
  pause
  exit /b 1
)
echo Starting BorshVisual key generator...
"%PYEXE%" -X utf8 "%SCRIPT%"
if errorlevel 1 goto failed
echo.
echo SUCCESS: Check funpay-delivery-items.txt in the BorshVisual folder.
echo Copy ONLY the keys, one per line, into FunPay auto-delivery.
popd
pause
exit /b 0

:failed
echo.
echo ERROR: Key generation failed. Read the message above.
echo Do not use any keys unless the Worker confirmed they were created.
popd
pause
exit /b 1
