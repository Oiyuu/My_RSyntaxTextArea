@echo off
rem Launch the AI editor with the correct JDK (project requires JDK 25).
rem System default JAVA_HOME points to JDK 17 and will fail the build assert.

set "JAVA_HOME=C:\Users\86198\.workbuddy\binaries\jdk\jdk-25.0.4.1+1"
set "PATH=%JAVA_HOME%\bin;%PATH%"

cd /d "%~dp0"
echo Starting AI Editor (first launch takes 30-60s while Gradle checks)...
call gradlew.bat ai-editor:run
pause
