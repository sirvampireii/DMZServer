@echo off
rem LM play-test menu (test only; never the live server). See playtest.sh.
rem A copy may sit anywhere: set LM_REPO to the repo folder in that copy.
setlocal
if not defined LM_REPO set "LM_REPO=%~dp0..\.."
set "GITBASH=%ProgramFiles%\Git\bin\bash.exe"
title LM play-test
if not exist "%LM_REPO%\tools\lm-ui-probe\rig.env" (
  echo Cannot find %LM_REPO%\tools\lm-ui-probe\rig.env
  pause
  exit /b 1
)
cd /d "%LM_REPO%"
:menu
echo.
echo   1  Play: start the test server and join it
echo   2  Add a second player (Tester2) for party and fusion
echo   3  Delete the test world, then play in a new one
echo   4  Quit
echo.
choice /c 1234 /n /m "Pick 1-4: "
if errorlevel 4 exit /b 0
if errorlevel 3 (set "FRESH=1" & set "SECOND=0" & goto run)
if errorlevel 2 (set "FRESH=0" & set "SECOND=1" & goto run)
set "FRESH=0"
set "SECOND=0"
:run
"%GITBASH%" -c "set -a; . tools/lm-ui-probe/rig.env; set +a; exec bash tools/lm-ui-probe/playtest.sh"
goto menu
