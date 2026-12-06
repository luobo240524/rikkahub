@echo off
rem Close DSH first, then run this file to sync the last session tail / memory edits to D:,
rem then launch DSH again. Safe to run multiple times.
cd /d "%~dp0.."
powershell -NoProfile -ExecutionPolicy Bypass -File "tools\migrate-dsh-home.ps1" -NoBackup -SkipGradle -NoEnv
pause
