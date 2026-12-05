[CmdletBinding()]
param(
    [string]$JavaHome = 'C:/Program Files/Java/jdk-21.0.10',
    [Parameter(Mandatory)][string]$GameDirectory,
    [ValidatePattern('^[a-zA-Z0-9-]+$')][string]$TestId = 'test01'
)
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..')).Path
$GameDirectory = (Resolve-Path -LiteralPath $GameDirectory).Path
$gameJars = @(Get-ChildItem -LiteralPath $GameDirectory -Filter 'forge-gui-mobile-dev-*-jar-with-dependencies.jar' -File)
if ($gameJars.Count -ne 1) { throw 'Exactly one Adventure game JAR is required.' }
$gameJar = $gameJars[0].FullName
$gameJarName = $gameJars[0].Name
if ($gameJarName -notmatch '^forge-gui-mobile-dev-([a-zA-Z0-9.-]+)-jar-with-dependencies\.jar$') { throw 'Unsupported game JAR filename.' }
$gameVersion = $Matches[1]
$output = Join-Path $root "dist/adventure-save-editor/$TestId"
if (Test-Path -LiteralPath $output) { throw "Output already exists: $output" }
$classes = Join-Path $output 'classes'
$package = Join-Path $output 'package'
$tool = Join-Path $package 'tools/save-editor'
New-Item -ItemType Directory -Path $classes,$tool -Force | Out-Null
$sources = @(Get-ChildItem -LiteralPath (Join-Path $root 'tools/adventure-save-editor/src/forge/tools/saveeditor') -Filter '*.java' -File | ForEach-Object FullName)
& (Join-Path $JavaHome 'bin/javac.exe') --release 17 -encoding UTF-8 -cp $gameJar -d $classes $sources
if ($LASTEXITCODE -ne 0) { throw 'Editor compilation failed.' }
& (Join-Path $JavaHome 'bin/jar.exe') --create --file (Join-Path $tool 'save-editor.jar') --main-class forge.tools.saveeditor.EditorMain -C $classes .
if ($LASTEXITCODE -ne 0) { throw 'Editor JAR creation failed.' }
Copy-Item -LiteralPath (Join-Path $root 'tools/adventure-save-editor/Edit-Adventure-Save.cmd') -Destination $package
$cmd = Join-Path $package 'Edit-Adventure-Save.cmd'
$content = ((Get-Content -LiteralPath $cmd -Raw).Replace('@GAME_JAR@', $gameJarName)) -replace '\r?\n', "`r`n"
[IO.File]::WriteAllText($cmd, $content, [Text.Encoding]::ASCII)
Copy-Item -LiteralPath (Join-Path $root 'tools/adventure-save-editor/使用说明.txt') -Destination (Join-Path $package '存档修改器使用说明.txt')
Copy-Item -LiteralPath (Join-Path $root 'LICENSE') -Destination (Join-Path $tool 'LICENSE.txt')
$metadata = [ordered]@{
    tool='Adventure Save Editor'; version="0.2-$TestId"; sourceCommit=(& git -C $root rev-parse HEAD)
    supportedGame=$gameVersion; gameJar=$gameJarName; testedGameJarSha256=(Get-FileHash -LiteralPath $gameJar).Hash.ToLowerInvariant()
    editorJarSha256=(Get-FileHash -LiteralPath (Join-Path $tool 'save-editor.jar')).Hash.ToLowerInvariant()
    runtime='Uses the installed portable game runtime'; savesModifiedByBuild=$false; formalRelease=$false
}
$metadata | ConvertTo-Json | Set-Content -LiteralPath (Join-Path $tool 'package-info.json') -Encoding utf8
$zip = Join-Path $output "ForgeAdventure-SaveEditor-$TestId.zip"
Push-Location $package
try {
    & 'C:/Program Files/7-Zip/7z.exe' a -tzip -mx=6 $zip 'Edit-Adventure-Save.cmd' '存档修改器使用说明.txt' 'tools'
    if ($LASTEXITCODE -ne 0) { throw 'Editor ZIP creation failed.' }
} finally { Pop-Location }
$hash = (Get-FileHash -LiteralPath $zip).Hash.ToLowerInvariant()
[IO.File]::WriteAllText("$zip.sha256", "$hash  $([IO.Path]::GetFileName($zip))`n", [Text.UTF8Encoding]::new($false))
Write-Output "ZIP: $zip"
Write-Output "SHA256: $hash"
