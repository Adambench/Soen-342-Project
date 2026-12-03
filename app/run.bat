@echo off
rem Builds the program the first time and starts it (after a code change run: mvnw.cmd package). Options: --db=FILE --today=YYYY-MM-DD
cd /d "%~dp0"
chcp 65001 >nul
if not exist target\ats.jar call mvnw.cmd -q -B -DskipTests package || exit /b 1
java -jar target\ats.jar %*
