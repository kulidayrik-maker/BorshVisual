@echo off
chcp 65001 >nul
cd /d "%~dp0"
py -3 -m auth_server.issue_funpay
if errorlevel 1 (
  echo.
  echo Не удалось подготовить выдачу. Проверь URL, Admin Key и подключение.
  pause
  exit /b 1
)
echo.
echo Файл funpay-delivery-items.txt готов. Скопируй его содержимое в FunPay.
pause
