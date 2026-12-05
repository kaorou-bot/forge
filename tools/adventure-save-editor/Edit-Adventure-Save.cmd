@echo off
setlocal
cd /d "%~dp0"
if not exist "runtime\bin\javaw.exe" goto missing
if not exist "@GAME_JAR@" goto missing
if not exist "tools\save-editor\save-editor.jar" goto missing
if not exist "tools\save-editor\tmp" mkdir "tools\save-editor\tmp"
start "" /b "runtime\bin\javaw.exe" -Xmx2g -Dfile.encoding=UTF-8 "-Djava.io.tmpdir=%~dp0tools\save-editor\tmp" -cp "tools\save-editor\save-editor.jar;@GAME_JAR@" forge.tools.saveeditor.EditorMain "%~dp0." 1>>"tools\save-editor\editor.log" 2>&1
exit /b 0
:missing
echo Extract this editor into the ForgeAdventure game folder with its runtime and game JAR.
pause
exit /b 2
