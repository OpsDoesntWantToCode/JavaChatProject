@echo off
chcp 65001 >nul
if not exist "server.properties" (
    echo [LOI] Chua co tep server.properties canh Server.jar.
    echo Hay sao chep server.properties.example thanh server.properties va dien thong so DB/KEK.
    pause
    exit /b 1
)
java -Dfile.encoding=UTF-8 -jar Server.jar
pause
