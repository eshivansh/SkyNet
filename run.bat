@echo off
rem Compiles SkyNet and runs it with the jars in lib (MySQL driver, JLine) on the classpath.
cd /d "%~dp0"
if exist out rmdir /s /q out
powershell -NoProfile -Command "javac --release 11 -encoding UTF-8 -cp lib/* -d out (Get-ChildItem -Recurse src -Filter *.java).FullName"
if errorlevel 1 exit /b 1
rem Windows needs admin rights to start a service, so it asks first; nothing happens if MySQL is already running.
powershell -NoProfile -Command "$s = Get-Service | Where-Object Name -match '^MySQL\d*$'; if ($s -and $s.Status -notcontains 'Running') { Write-Host '  Starting MySQL (choose Yes if Windows asks)...'; try { Start-Process net -ArgumentList 'start', @($s)[-1].Name -Verb RunAs -WindowStyle Hidden -Wait } catch { Write-Host '  MySQL was not started.' } }"
java -cp "out;lib/*" com.skynet.Main
