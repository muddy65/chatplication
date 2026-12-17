@echo off
where javaw >nul 2>nul
if %errorlevel%==0 (
  start "" javaw -jar "%~dp0ChatClient.jar" %*
) else (
  java -jar "%~dp0ChatClient.jar" %*
)
