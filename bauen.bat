@echo off
rem Pfotenfreunde bauen (Windows). Nutzt das JDK 25 aus Desktop\tools, falls vorhanden.
cd /d "%~dp0"
if exist "%USERPROFILE%\Desktop\tools\jdk-25.0.5+8\bin\java.exe" set "JAVA_HOME=%USERPROFILE%\Desktop\tools\jdk-25.0.5+8"
call gradlew.bat build
if errorlevel 1 (pause & exit /b 1)
echo.
echo Fertig: build\libs\
explorer build\libs
