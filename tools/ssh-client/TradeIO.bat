@echo off
if not exist "%~dp0app\install.ps1" goto nozip
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0app\install.ps1"
exit /b
:nozip
echo Extrais d'abord tout le zip : clic droit sur le zip, puis "Extraire tout".
pause
