@echo off
setlocal
cd /d "%~dp0"
set "staging=%TEMP%\ReservationSalles-%RANDOM%-%RANDOM%"
mkdir "%staging%" || exit /b 1
javac --release 17 -encoding UTF-8 -cp lib\h2.jar -d "%staging%" src\*.java
if errorlevel 1 exit /b 1
copy /y src\*.sql "%staging%\" >nul
jar --create --file ReservationSalles.jar --manifest manifest.mf -C "%staging%" .
if errorlevel 1 exit /b 1
echo ReservationSalles.jar construit.
