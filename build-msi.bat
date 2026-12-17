@echo off
setlocal
cd /d "%~dp0"

where javac >nul 2>nul
if errorlevel 1 (
  if defined JAVA_HOME if exist "%JAVA_HOME%\bin\javac.exe" (
    set "PATH=%JAVA_HOME%\bin;%PATH%"
  ) else if exist "C:\Program Files\Java\jdk-27.0.1.1\bin\javac.exe" (
    set "PATH=C:\Program Files\Java\jdk-27.0.1.1\bin;%PATH%"
  )
)

where javac >nul 2>nul
if errorlevel 1 (
  echo JDK ^(javac^) was not found on PATH or in JAVA_HOME.
  exit /b 1
)

echo [1/3] Compiling client...
if exist build rmdir /s /q build
mkdir build\classes
javac -encoding UTF-8 -d build\classes src\main\java\com\chatplication\common\*.java src\main\java\com\chatplication\client\*.java || exit /b 1

echo [2/3] Packaging ChatClient.jar...
jar cfe build\ChatClient.jar com.chatplication.client.ChatGuiClient -C build\classes . || exit /b 1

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
