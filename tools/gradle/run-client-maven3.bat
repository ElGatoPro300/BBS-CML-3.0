@echo off
cd /d "%~dp0..\.."
call "%~dp0..\..\gradlew.bat" --init-script "%~dp0isp-fabric-mirror.gradle" runClientMaven3 %*
