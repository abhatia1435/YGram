# Run the inexpensive source guards and the Android test classpath, never a device or signing.
param([switch]$Offline)
$ErrorActionPreference = 'Stop'
Push-Location (Join-Path $PSScriptRoot '..')
try {
    & ./scripts/test-activity-cache.ps1
    & ./scripts/verify-ygram-ui.ps1
    $wrapper = if ($env:OS -eq 'Windows_NT') { '.\gradlew.bat' } else { './gradlew' }
    $options = @('--no-scan', '--max-workers=2', '-PygramAbi=arm64-v8a', ':TMessagesProj:testDebugUnitTest')
    if ($Offline) { $options += '--offline' }
    & $wrapper @options
    if ($LASTEXITCODE) { throw 'Android debug JVM suite failed.' }
    $reports = @(Get-ChildItem 'TMessagesProj/build/test-results/testDebugUnitTest/TEST-*.xml')
    if (!$reports.Count) { throw 'No Gradle JUnit results were produced.' }
    $passed = 0
    $skipped = 0
    foreach ($report in $reports) {
        $suite = ([xml](Get-Content -LiteralPath $report.FullName -Raw -Encoding UTF8)).testsuite
        if ([int]$suite.errors + [int]$suite.failures) { throw "Failure in $($suite.name)" }
        $passed += [int]$suite.tests - [int]$suite.skipped
        $skipped += [int]$suite.skipped
    }
    if (!$passed) { throw 'No passing Gradle tests.' }
    "Android JVM tests passed $passed, skipped $skipped. Device checks are separate."
} finally {
    Pop-Location
}
