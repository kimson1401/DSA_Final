@echo off
rem Usage: run.bat [gui ^| test ^| benchmark]   (default: gui)
chcp 65001 >nul
cd /d "%~dp0"
if not exist bin mkdir bin
dir /s /b src\*.java test\*.java > bin\sources.txt
rem javac needs forward slashes and quotes in the list file
powershell -NoProfile -Command "$f = (Get-Content bin\sources.txt) | ForEach-Object { '\"' + $_.Replace('\','/') + '\"' }; [IO.File]::WriteAllLines((Join-Path (Get-Location) 'bin\sources.txt'), $f)"
javac --release 17 -encoding UTF-8 -d bin @bin\sources.txt || exit /b 1
set MAIN=gui.CacheLabFrame
if /i "%~1"=="test" set MAIN=CacheCorrectnessTest
if /i "%~1"=="benchmark" set MAIN=benchmark.BenchmarkRunner
java -Dstdout.encoding=UTF-8 -cp bin %MAIN%
