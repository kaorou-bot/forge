[CmdletBinding()]
param(
    [string]$JavaHome = 'C:\Program Files\Java\jdk-21.0.10',
    [Parameter(Mandatory)][string]$Maven,
    [string]$SevenZip = 'C:\Program Files\7-Zip\7z.exe',
    [string]$OutputDirectory,
    [ValidatePattern('^[a-zA-Z0-9-]+$')][string]$TestId = 'test01'
)

$ErrorActionPreference = 'Stop'
$repositoryRoot = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..')).Path
if (-not $OutputDirectory) { $OutputDirectory = Join-Path $repositoryRoot 'dist/adventure-portable' }
$OutputDirectory = [IO.Path]::GetFullPath($OutputDirectory)
[xml]$pom = Get-Content -LiteralPath (Join-Path $repositoryRoot 'pom.xml') -Raw
$revision = [string]$pom.project.properties.versionCode + [string]$pom.project.properties.snapshotName
$displayVersion = [string]$pom.project.properties.displayVersion
$packageName = "Forge-Adventure-$revision-Windows-x64-$TestId"
$stagingDirectory = Join-Path $OutputDirectory $TestId
$packageDirectory = Join-Path $stagingDirectory 'ForgeAdventure'
$archiveName = "ForgeAdventure-$TestId.zip"
$packageZip = Join-Path $OutputDirectory $archiveName
$utf8 = [Text.UTF8Encoding]::new($false)

function Invoke-Checked([string]$FilePath, [string[]]$Arguments) {
    & $FilePath @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$FilePath failed with exit code $LASTEXITCODE" }
}

foreach ($toolPath in @($Maven, $SevenZip, (Join-Path $JavaHome 'bin/java.exe'), (Join-Path $JavaHome 'bin/jlink.exe'))) {
    if (-not (Test-Path -LiteralPath $toolPath -PathType Leaf)) { throw "Missing tool: $toolPath" }
}
$jdkRelease = Get-Content -LiteralPath (Join-Path $JavaHome 'release') -Raw
if ($jdkRelease -notmatch 'OS_ARCH="(amd64|x86_64)"' -or $jdkRelease -notmatch 'JAVA_VERSION="21\.') {
    throw 'This package requires a Windows x64 Java 21 JDK.'
}
if ($jdkRelease -notmatch 'OS_NAME="Windows"') { throw 'Use a Windows JDK.' }
foreach ($outputPath in @($packageDirectory, $packageZip)) {
    if (Test-Path -LiteralPath $outputPath) { throw "Output already exists; use a new TestId: $outputPath" }
}
New-Item -ItemType Directory -Force -Path $OutputDirectory | Out-Null
$previousJavaHome = $env:JAVA_HOME
$previousMavenOpts = $env:MAVEN_OPTS
$previousTemp = $env:TEMP
$previousTmp = $env:TMP
$driveMapping = $null
try {
    # Launch4j's native tools need an ASCII path; reuse the fixed tree and Maven cache.
    foreach ($candidate in @('W:', 'V:', 'U:', 'T:')) {
        if (Test-Path "$candidate\") { continue }
        & subst.exe $candidate $repositoryRoot
        if ($LASTEXITCODE -eq 0) { $driveMapping = $candidate; break }
    }
    if (-not $driveMapping) { throw 'No free drive letter for the build mapping.' }
    $buildTemp = "$driveMapping\dist\adventure-portable\build-temp"
    New-Item -ItemType Directory -Force -Path $buildTemp | Out-Null
    $env:JAVA_HOME = $JavaHome
    $env:TEMP = $buildTemp
    $env:TMP = $buildTemp
    $env:MAVEN_OPTS = "-Xmx4g -Dfile.encoding=UTF-8 -Djava.io.tmpdir=$buildTemp"
    Push-Location "$driveMapping\"
    try {
        Invoke-Checked $Maven @('-B', '-DskipTests', '-Dcheckstyle.skip=false',
            '-pl', 'forge-gui-mobile-dev', '-am', 'package')
    } finally { Pop-Location }

    $target = Join-Path $repositoryRoot 'forge-gui-mobile-dev/target'
    $jarName = "forge-gui-mobile-dev-$revision-jar-with-dependencies.jar"
    foreach ($fileName in @($jarName, 'forge-adventure.exe', 'forge-adventure.cmd')) {
        if (-not (Test-Path -LiteralPath (Join-Path $target $fileName))) { throw "Missing build output: $fileName" }
    }
    New-Item -ItemType Directory -Path $packageDirectory -Force | Out-Null
    foreach ($fileName in @($jarName, 'forge-adventure.exe', 'forge-adventure.cmd')) {
        Copy-Item -LiteralPath (Join-Path $target $fileName) -Destination $packageDirectory
    }
    # Preserve Windows batch line endings, including after builds on other hosts.
    $commandPath = Join-Path $packageDirectory 'forge-adventure.cmd'
    $command = (Get-Content -LiteralPath $commandPath -Raw) -replace '\r?\n', "`r`n"
    [IO.File]::WriteAllText($commandPath, $command, [Text.Encoding]::ASCII)
    Copy-Item -LiteralPath (Join-Path $repositoryRoot 'forge-gui/res') -Destination (Join-Path $packageDirectory 'res') -Recurse
    Copy-Item -LiteralPath (Join-Path $repositoryRoot 'LICENSE') -Destination (Join-Path $packageDirectory 'LICENSE.txt')
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'Adventure-Windows使用说明.txt') -Destination $packageDirectory
    [IO.File]::WriteAllText((Join-Path $packageDirectory 'forge.profile.properties'),
        "userDir=./data/`ncacheDir=./cache/`n", $utf8)
    $preferences = Join-Path $packageDirectory 'data/preferences'
    New-Item -ItemType Directory -Path $preferences -Force | Out-Null
    [IO.File]::WriteAllText((Join-Path $preferences 'forge.preferences'),
        "UI_LANGUAGE=zh-CN`nUI_SELECTOR_MODE=Adventure`nUI_CJK_FONT=SourceHanSansCN`n", $utf8)
    # The PC GDX renderer reads its UI/duel font from cache/fonts, not res/fonts.
    # Android installs this font at startup; the offline PC package must supply it.
    $fontDirectory = Join-Path $packageDirectory 'cache/fonts'
    New-Item -ItemType Directory -Path $fontDirectory -Force | Out-Null
    $fontSource = Join-Path $repositoryRoot 'forge-gui-android/assets/bundled-font/SourceHanSansCN.ttf'
    $fontLicense = Join-Path $repositoryRoot 'forge-gui/res/adventure/common/skin/pixel-font-licenses/Source-Han-Sans-OFL.txt'
    Copy-Item -LiteralPath $fontSource -Destination (Join-Path $fontDirectory 'SourceHanSansCN.ttf')
    Copy-Item -LiteralPath $fontLicense -Destination (Join-Path $fontDirectory 'SourceHanSansCN-OFL.txt')
    [IO.File]::WriteAllText((Join-Path $packageDirectory 'forge-community-version.txt'),
        "$displayVersion / Adventure Windows x64 $TestId (local test)`n", $utf8)

    $runtime = Join-Path $packageDirectory 'runtime'
    $modules = 'java.se,jdk.accessibility,jdk.charsets,jdk.crypto.cryptoki,jdk.crypto.ec,jdk.crypto.mscapi,jdk.localedata,jdk.unsupported,jdk.zipfs'
    Invoke-Checked (Join-Path $JavaHome 'bin/jlink.exe') @('--add-modules', $modules,
        '--strip-debug', '--compress=2', '--no-header-files', '--no-man-pages', '--output', $runtime)
    Invoke-Checked (Join-Path $runtime 'bin/java.exe') @('-version')
    if (Test-Path -LiteralPath (Join-Path $runtime 'bin/javac.exe')) { throw 'Runtime must not contain javac.' }
    & (Join-Path $PSScriptRoot 'build-adventure-save-editor.ps1') -JavaHome $JavaHome -GameDirectory $packageDirectory -TestId $TestId
    $editorPackage = Join-Path $repositoryRoot "dist/adventure-save-editor/$TestId/package"
    Copy-Item -LiteralPath (Join-Path $editorPackage 'Edit-Adventure-Save.cmd'),(Join-Path $editorPackage '存档修改器使用说明.txt') -Destination $packageDirectory
    Copy-Item -LiteralPath (Join-Path $editorPackage 'tools') -Destination $packageDirectory -Recurse
    $head = (& git -C $repositoryRoot rev-parse HEAD | Out-String).Trim()
    if ($LASTEXITCODE -ne 0) { throw 'Cannot record source revision.' }
    $status = @(& git -C $repositoryRoot status --short)
    $metadata = [ordered]@{
        package = $packageName; channel = 'local-test'; sourceCommit = $head; sourceStatus = $status
        version = $revision; displayVersion = $displayVersion; architecture = 'windows-x64'
        entryPoint = 'forge.app.Main'; runtimeModules = $modules; runtimeVersion = '21'
        automaticUpdates = $false; userDirectory = './data'; cacheDirectory = './cache'
        saveEditor = "0.2-$TestId"; saveEditorLauncher = 'Edit-Adventure-Save.cmd'
        cjkFont = 'cache/fonts/SourceHanSansCN.ttf'
        cjkFontSha256 = (Get-FileHash -LiteralPath $fontSource -Algorithm SHA256).Hash.ToLowerInvariant()
        verification = 'Requires independent compilation, automation and artifact checks; no GUI/device validation.'
    }
    [IO.File]::WriteAllText((Join-Path $packageDirectory 'package-info.json'),
        ($metadata | ConvertTo-Json -Depth 4), $utf8)
    Push-Location $stagingDirectory
    try { Invoke-Checked $SevenZip @('a', '-tzip', '-mx=6', $packageZip, 'ForgeAdventure') }
    finally { Pop-Location }
    $hash = (Get-FileHash -LiteralPath $packageZip -Algorithm SHA256).Hash.ToLowerInvariant()
    [IO.File]::WriteAllText("$packageZip.sha256", "$hash  $archiveName`n", $utf8)
    Write-Host "Portable test package: $packageZip"
    Write-Host "SHA-256: $hash"
} finally {
    $env:JAVA_HOME = $previousJavaHome
    $env:MAVEN_OPTS = $previousMavenOpts
    $env:TEMP = $previousTemp
    $env:TMP = $previousTmp
    if ($driveMapping) { & subst.exe $driveMapping /D | Out-Null }
}
