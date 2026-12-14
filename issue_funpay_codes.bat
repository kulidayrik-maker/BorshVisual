@echo off
setlocal EnableExtensions
chcp 65001 >nul
set "PROJECT_ROOT=%~dp0"
if exist "%PROJECT_ROOT%auth_server\issue_funpay.py" goto project_ok

echo BorshVisual project folder was not found beside this BAT.
echo Select the EXTRACTED BorshVisual-v24.4 folder in the next window.
echo.
set "PROJECT_ROOT="
for /f "usebackq delims=" %%P in (`powershell -NoProfile -STA -Command "Add-Type -AssemblyName System.Windows.Forms; $d=New-Object System.Windows.Forms.FolderBrowserDialog; $d.Description='Select the extracted BorshVisual-v24.4 project folder'; $d.ShowNewFolderButton=$false; if($d.ShowDialog() -eq [System.Windows.Forms.DialogResult]::OK){[Console]::Write($d.SelectedPath)}" 2^>nul`) do set "PROJECT_ROOT=%%P"
if not defined PROJECT_ROOT (
  echo Folder selection was cancelled or PowerShell is unavailable.
  echo You can paste the full path to the extracted BorshVisual-v24.4 folder below.
  set /p "PROJECT_ROOT=Project folder: "
)
if not exist "%PROJECT_ROOT%\auth_server\issue_funpay.py" (
  echo.
  echo ERROR: issue_funpay.py was not found in the selected folder.
  echo Select the folder that directly contains the auth_server folder.
  pause
  exit /b 1
)

:project_ok
for %%I in ("%PROJECT_ROOT%") do set "PROJECT_ROOT=%%~fI"
cd /d "%PROJECT_ROOT%"
set "PYTHONUTF8=1"
set "PYTHONIOENCODING=utf-8"

where py >nul 2>nul
if not errorlevel 1 goto use_py
where python >nul 2>nul
if not errorlevel 1 goto use_python

echo ERROR: Python 3 was not found. Install Python 3 and try again.
pause
exit /b 1

:use_py
py -3 -X utf8 -m auth_server.issue_funpay
if errorlevel 1 goto failed
goto success

:use_python
python -X utf8 -m auth_server.issue_funpay
if errorlevel 1 goto failed
goto success

:success
echo.
echo SUCCESS: funpay-delivery-items.txt is in:
echo %PROJECT_ROOT%
echo Copy ONLY the keys from that file into FunPay auto-delivery.
pause
exit /b 0

:failed
echo.
echo ERROR: Key generation failed. Read the message above.
pause
exit /b 1
