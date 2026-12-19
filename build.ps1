param()
$ErrorActionPreference = 'Stop'
$lcRoot = $PSScriptRoot
$lcJavac = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin\javac.exe' } else { (Get-Command javac -ErrorAction Stop).Source }
$lcBin = Join-Path $lcRoot 'bin'
$lcStage = Join-Path $lcRoot ('.build-' + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $lcStage | Out-Null
try {
    $lcSources = @(Get-ChildItem -LiteralPath (Join-Path $lcRoot 'src') -Recurse -File -Filter *.java | Select-Object -ExpandProperty FullName)
    if ($lcSources.Count -eq 0) { throw 'No Java sources found in src/.' }
    & $lcJavac --release 17 -encoding UTF-8 -cp (Join-Path $lcRoot 'lib\*') -d $lcStage @lcSources
    if ($LASTEXITCODE -ne 0) { throw 'Compile failed. Use JDK 17+; existing bin/ has been kept.' }
    # bin is generated output. Check the exact absolute path before replacing it.
    $lcExpected = [IO.Path]::GetFullPath((Join-Path $lcRoot 'bin'))
    if ([IO.Path]::GetFullPath($lcBin) -ne $lcExpected) { throw 'Refuse cleanup outside project bin/.' }
    if (Test-Path -LiteralPath $lcBin) {
        if ((Get-Item -LiteralPath $lcBin).Attributes -band [IO.FileAttributes]::ReparsePoint) { throw 'Refuse to replace linked bin/.' }
        Remove-Item -LiteralPath $lcBin -Recurse -Force
    }
    Move-Item -LiteralPath $lcStage -Destination $lcBin
    Write-Host 'Built bin/learnclass/. Run .\run.ps1 to start LearnClass.'
} finally {
    $lcResolved = [IO.Path]::GetFullPath($lcStage)
    $lcAllowed = [IO.Path]::GetFullPath($lcRoot) + [IO.Path]::DirectorySeparatorChar
    if (-not $lcResolved.StartsWith($lcAllowed, [StringComparison]::OrdinalIgnoreCase) -or (Split-Path $lcResolved -Leaf) -notmatch '^\.build-[a-f0-9]{32}$') { throw 'Refuse cleanup outside project build folder.' }
    if (Test-Path -LiteralPath $lcResolved) { Remove-Item -LiteralPath $lcResolved -Recurse -Force }
}
