@echo off
setlocal
cd /d "%~dp0"
set PYTHONUTF8=1
set PYTHONIOENCODING=utf-8
where py >nul 2>nul
if not errorlevel 1 goto use_py
where python >nul 2>nul
if not errorlevel 1 goto use_python
echo Python 3 was not found. Install Python 3 and try again.
goto failed
:use_py
py -3 -X utf8 -m auth_server.issue_funpay
if errorlevel 1 goto failed
goto success
:use_python
python -X utf8 -m auth_server.issue_funpay
if errorlevel 1 goto failed
:success
echo.
echo SUCCESS: funpay-delivery-items.txt has been created.
echo Copy ONLY the keys from that file into FunPay auto-delivery.
pause
exit /b 0
:failed
echo.
echo ERROR: Key generation failed. Check Python, Worker URL and Admin Key.
pause
exit /b 1
