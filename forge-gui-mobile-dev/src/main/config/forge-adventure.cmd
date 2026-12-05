@echo off
setlocal
pushd "%~dp0" || exit /b 1
if not exist "runtime\bin\java.exe" (
  echo Bundled Java runtime is missing. Extract the complete portable ZIP first.
  popd
  exit /b 2
)
"runtime\bin\java.exe" -Xmx4096m $mandatory.java.args$ -jar "$project.build.finalName$" %*
set "forgeExit=%ERRORLEVEL%"
popd
exit /b %forgeExit%
