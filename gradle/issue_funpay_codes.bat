@echo off

setlocal EnableExtensions

chcp 65001 >nul

title BorshVisual - FunPay key generator



echo Select the EXTRACTED BorshVisual-v25.0 project folder.

echo The folder must contain the auth_server folder.

echo.



if exist "%TEMP%\bv_project_picker.txt" del /q "%TEMP%\bv_project_picker.txt" >nul 2>nul

powershell.exe -NoProfile -STA -ExecutionPolicy Bypass -Command "Add-Type -AssemblyName System.Windows.Forms; $dlg = New-Object System.Windows.Forms.FolderBrowserDialog; $dlg.Description = 'Select extracted BorshVisual-v25.0 folder'; $dlg.ShowNewFolderButton = $false; if ($dlg.ShowDialog() -eq [System.Windows.Forms.DialogResult]::OK) { [System.IO.File]::WriteAllText((Join-Path $env:TEMP 'bv_project_picker.txt'), $dlg.SelectedPath) }"

if exist "%TEMP%\bv_project_picker.txt" (

    set /p "PROJECT_DIR=" < "%TEMP%\bv_project_picker.txt"

    del /q "%TEMP%\bv_project_picker.txt" >nul 2>nul

)



if not defined PROJECT_DIR (

    echo Folder selection was cancelled.

    echo.

    set /p "PROJECT_DIR=Paste the path to the extracted BorshVisual-v25.0 folder: "

)

set "PROJECT_DIR=%PROJECT_DIR:"=%"



if exist "%PROJECT_DIR%\auth_server\issue_funpay.py" goto project_found

if exist "%PROJECT_DIR%\BorshVisual-v25.0\auth_server\issue_funpay.py" set "PROJECT_DIR=%PROJECT_DIR%\BorshVisual-v25.0"

if exist "%PROJECT_DIR%\auth_server\issue_funpay.py" goto project_found



echo.

echo ERROR: issue_funpay.py was not found in the selected folder.

echo Selected folder: "%PROJECT_DIR%"

echo Choose the extracted BorshVisual-v25.0 folder, not the ZIP file.

pause

exit /b 1



:project_found

pushd "%PROJECT_DIR%"

where python >nul 2>nul

if not errorlevel 1 goto use_python

where py >nul 2>nul

if errorlevel 1 (

    echo.

    echo ERROR: Python was not found in PATH.

    popd

    pause

    exit /b 1

)

py -3 -X utf8 "%PROJECT_DIR%\auth_server\issue_funpay.py"

goto check_result



:use_python

python -X utf8 "%PROJECT_DIR%\auth_server\issue_funpay.py"



:check_result

set "GEN_EXIT=%ERRORLEVEL%"

popd

if not "%GEN_EXIT%"=="0" (

    echo.

    echo ERROR: Key generation failed. Read the message above.

    pause

    exit /b %GEN_EXIT%

)



echo.

echo DONE. Copy ONLY the keys from funpay-delivery-items.txt into FunPay.

echo The file is in the selected BorshVisual project folder.

pause

exit /b 0

