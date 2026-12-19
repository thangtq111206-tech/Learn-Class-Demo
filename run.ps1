param([switch]$TestDatabase, [string]$Config)
$ErrorActionPreference = 'Stop'
# Configure this console session so native Java output is decoded as UTF-8.
[Console]::InputEncoding = [Text.UTF8Encoding]::new($false)
[Console]::OutputEncoding = [Text.UTF8Encoding]::new($false)
$OutputEncoding = [Text.UTF8Encoding]::new($false)
$lcRoot = $PSScriptRoot
$lcJava = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin\java.exe' } else { (Get-Command java -ErrorAction Stop).Source }
if (-not (Test-Path -LiteralPath (Join-Path $lcRoot 'bin\learnclass\Main.class'))) { throw 'Missing bin/learnclass/Main.class. Run .\build.ps1 with JDK 17+.' }
$lcConfig = if ($Config) { [IO.Path]::GetFullPath($Config) } else { Join-Path $lcRoot 'config\application.properties' }
$lcArgs = @()
if ($TestDatabase) { $lcArgs += '--test' }
Push-Location -LiteralPath $lcRoot
try {
    & $lcJava '-Dfile.encoding=UTF-8' '-Dstdout.encoding=UTF-8' '-Dstderr.encoding=UTF-8' "-Dlearnclass.config=$lcConfig" -cp "$(Join-Path $lcRoot 'bin');$(Join-Path $lcRoot 'lib\*')" learnclass.Main @lcArgs
    $lcExit = $LASTEXITCODE
} finally { Pop-Location }
if ($lcExit -ne 0) { throw "LearnClass exited with code $lcExit. Check the connection settings and SQLState above." }
