@echo off
setlocal
cd /d "%~dp0"

if not exist node_modules (
  echo [ETrace] Installing dependencies...
  call npm install
  if errorlevel 1 (
    echo [ETrace] npm install failed.
    pause
    exit /b 1
  )
)

echo [ETrace] Building and starting at http://127.0.0.1:8080 ...
call npm run demo
pause
