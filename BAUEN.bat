@echo off
cd /d "%~dp0"
call gradlew.bat build
if errorlevel 1 (echo FEHLER - bitte die Meldung oben kopieren & pause & exit /b 1)
copy /y build\libs\elytra-scanner-1.0.0.jar . >nul
echo FERTIG: elytra-scanner-1.0.0.jar liegt in diesem Ordner.
pause
