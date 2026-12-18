@echo off
rem Compiles SkyNet and runs it with the jars in lib (MySQL driver, JLine) on the classpath.
cd /d "%~dp0"
if exist out rmdir /s /q out
powershell -NoProfile -Command "javac --release 11 -encoding UTF-8 -cp lib/* -d out (Get-ChildItem -Recurse src -Filter *.java).FullName"
if errorlevel 1 exit /b 1
java -cp "out;lib/*" com.skynet.Main
