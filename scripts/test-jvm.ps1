# Fast standalone check for the pure-Java tests while the Android SDK is unavailable.
param([string]$Studio = 'C:\Program Files\Android\Android Studio')
$ErrorActionPreference = 'Stop'
if (!$PSBoundParameters.ContainsKey('Studio') -and !(Test-Path "$Studio/jbr/bin/javac.exe") -and
        (Test-Path "${Studio}1/jbr/bin/javac.exe")) {
    $Studio = "${Studio}1"
}
$compiler = Join-Path $Studio 'jbr/bin/javac.exe'
$runtime = Join-Path $Studio 'jbr/bin/java.exe'
$libraries = "$Studio/lib/junit4.jar;$Studio/lib/testFramework.jar"
$classes = New-Item -ItemType Directory -Path (Join-Path ([IO.Path]::GetTempPath()) ('ygram-tests-' + [guid]::NewGuid()))
Push-Location (Join-Path $PSScriptRoot '..')
try {
    $sourceRoot = 'TMessagesProj/src/test/java/'
    $sources = git ls-files "$sourceRoot*.java"
    if ($LASTEXITCODE -or !$sources) { throw 'Cannot locate tracked JVM tests.' }
    $tests = $sources | Where-Object { $_ -like '*Test.java' } | ForEach-Object {
        $_.Substring($sourceRoot.Length).Replace('.java', '').Replace('/', '.')
    }
    if (!$tests) { throw 'No JUnit test classes found.' }
    & $compiler --release 17 -encoding UTF-8 -proc:none -classpath $libraries -sourcepath TMessagesProj/src/main/java -d $classes.FullName $sources
    if ($LASTEXITCODE) { throw 'JVM test compilation failed.' }
    & $runtime -cp "$($classes.FullName);$libraries" org.junit.runner.JUnitCore $tests
    if ($LASTEXITCODE) { throw 'JUnit checks failed.' }
} finally {
    Pop-Location
    if ($classes.Parent.FullName -eq [IO.Path]::GetTempPath().TrimEnd('\') -and $classes.Name -match '^ygram-tests-[\da-f-]{36}$') {
        Remove-Item -LiteralPath $classes.FullName -Recurse -Force
    }
}
