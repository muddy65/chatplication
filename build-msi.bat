@echo off
setlocal
cd /d "%~dp0"

echo [1/3] Compiling client...
if exist build\classes rmdir /s /q build\classes
mkdir build\classes
javac -d build\classes src\ChatClient.java || exit /b 1

echo [2/3] Packaging ChatClient.jar...
jar cfe build\ChatClient.jar ChatClient -C build\classes . || exit /b 1

where candle >nul 2>nul
if errorlevel 1 (
  echo.
  echo WiX Toolset v3 was not found on PATH.
  echo Install it from https://github.com/wixtoolset/wix3/releases and run this script again.
  exit /b 1
)

echo [3/3] Building MSI with WiX...
candle -arch x64 -out installer\client.wixobj installer\client.wxs || exit /b 1
light -out build\ChatplicationClient.msi installer\client.wixobj || exit /b 1

echo.
echo Done: build\ChatplicationClient.msi
echo Install it, open a NEW terminal, and type: chat
