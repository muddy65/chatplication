@echo off
setlocal
cd /d "%~dp0"

echo Compiling server and client...
if exist out rmdir /s /q out
mkdir out
javac -d out src\ChatServer.java src\ChatClient.java || exit /b 1
echo Done. Classes in out\
echo   Server: java -cp out ChatServer 5050
echo   Client: java -cp out ChatClient localhost 5050 Alice
