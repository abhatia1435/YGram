# Read-only counters only. Never reset statistics, restart the app or capture screen contents.
param([string]$Adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe")
$ErrorActionPreference = 'Stop'
$package = 'com.abhatia1435.ygram.beta'
$devices = @(& $Adb devices | Where-Object { $_ -match '^\S+\s+device$' })
if ($devices.Count -ne 1) { throw 'Connect one authorized test phone.' }
$serial = ($devices[0] -split '\s+')[0]
function Read-Device([string[]]$Command) {
    $result = & $Adb -s $serial shell @Command
    if ($LASTEXITCODE) { throw 'ADB diagnostics failed.' }
    return $result
}
$version = Read-Device @('dumpsys','package',$package) | Select-String '^\s*versionName=' | Select-Object -First 1
if (!$version) { throw 'YGram Beta is missing.' }
$version.Line.Trim()
$cold = $false
$times = @(Read-Device @('dumpsys','activity','start-info',$package) | ForEach-Object {
    if ($_ -match 'startType=') {
        $cold = $_ -match 'startType=COLD' -and $_ -match 'reason=LAUNCHER' -and $_ -match 'startupState=2'
    } elseif ($cold -and $_ -match '^\s*timestamps: 0=(\d+).*? 4=(\d+)') {
        [math]::Round(([long]$Matches[2] - [long]$Matches[1]) / 1000000)
        $cold = $false
    }
} | Select-Object -First 5)
if ($times.Count) { "Recent cold first frames in ms, possibly across builds: $($times -join ', ')" }
$process = Read-Device @('pidof',$package)
if (!$process) { throw 'Open YGram before measuring.' }
$frames = Read-Device @('dumpsys','gfxinfo',$package)
$memory = Read-Device @('dumpsys','meminfo',$process)
if ($process -ne (Read-Device @('pidof',$package))) { throw 'Process changed. Repeat after launch.' }
$frames | Where-Object { $_ -match '^(Stats since:|Total frames rendered:|Janky frames:|[0-9]+(th|st|nd|rd) (gpu )?percentile:|Number Slow UI thread:)' }
$memory | Where-Object { $_ -match '^\s*(Java Heap:|Native Heap:|Graphics:|TOTAL PSS:|Views:|AppContexts:)' }
