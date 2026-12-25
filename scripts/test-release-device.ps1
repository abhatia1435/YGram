# Installs only the production package. No deletion, data reset, input or sign-in.
[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$Apk,
    [Parameter(Mandatory)][string]$ExpectedSignerSha256,
    [Parameter(Mandatory)][string]$Version,
    [Parameter(Mandatory)][int]$VersionCode,
    [Parameter(Mandatory)][int]$PreviousCode,
    [Parameter(Mandatory)][string]$ReportDirectory,
    [Parameter(Mandatory)][ValidateSet('Clean','Upgrade')][string]$Mode,
    [Parameter(Mandatory)][string]$Model
)
$ErrorActionPreference = 'Stop'
$adb = Join-Path $env:ANDROID_HOME 'platform-tools/adb'
$package = 'com.abhatia1435.ygram'
$Apk = (Resolve-Path -LiteralPath $Apk).Path
& "$PSScriptRoot/verify-alpha1.ps1" -Apk $Apk -ExpectedSignerSha256 $ExpectedSignerSha256 -Version $Version -VersionCode $VersionCode -PreviousCode $PreviousCode -ReportDirectory $ReportDirectory
$devices = @(& $adb devices -l | Where-Object { $_ -match '^\S+\s+device\s+' -and ($_ -split '\s+') -contains "model:$Model" })
if ($devices.Count -ne 1) { throw 'Connect exactly one authorized device matching the requested model.' }
$serial = ($devices[0] -split '\s+')[0]
function Invoke-ReleaseDevice {
    & $adb -s $serial @args
    if ($LASTEXITCODE) { throw 'Device command failed.' }
}
$present = (Invoke-ReleaseDevice shell pm list packages $package) -contains "package:$package"
$flags = @('install')
if ($Mode -eq 'Upgrade') {
    if (!$present) { throw 'Missing upgrade baseline.' }
    $old = Invoke-ReleaseDevice shell dumpsys package $package
    if (!($old -match "versionCode=$PreviousCode ")) { throw 'Unexpected previous version.' }
    $first = ($old | Select-String 'firstInstallTime=' | Select-Object -First 1).Line.Trim()
    $flags += '-r'
} elseif ($present) { throw 'Package already installed. Clean mode never uninstalls.' }
if ((Invoke-ReleaseDevice @flags $Apk) -notcontains 'Success') { throw 'Install failed.' }
$new = Invoke-ReleaseDevice shell dumpsys package $package
if (!($new -match "versionCode=$VersionCode ")) { throw 'Unexpected version after installation.' }
if ($Mode -eq 'Upgrade' -and $first -ne ($new | Select-String 'firstInstallTime=' | Select-Object -First 1).Line.Trim()) {
    throw 'Install time changed during upgrade.'
}
$path = (@(Invoke-ReleaseDevice shell pm path $package)[0] -replace '^package:', '').Trim()
if ($path -notmatch '^/data/app/[A-Za-z0-9_~/=.-]+/base.apk$') { throw 'Unexpected package path.' }
$hash = (Get-FileHash -LiteralPath $Apk).Hash
if ((Invoke-ReleaseDevice shell sha256sum $path).Split(' ')[0] -ne $hash) { throw 'Installed digest mismatch.' }
"$Mode installation verified. Installed code $VersionCode matches local APK."
$component = (Invoke-ReleaseDevice shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -p $package | Select-Object -Last 1).Trim()
if (!$component.StartsWith("$package/")) { throw 'Unexpected launcher target.' }
$launch = Invoke-ReleaseDevice shell am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n $component
if (!($launch -match 'Status: ok')) { throw 'Launch request failed.' }
Start-Sleep -Seconds 4
$pidCheck = Invoke-ReleaseDevice shell "pidof $package || true"
if (!$pidCheck) { throw 'App process exited after launch. Check crash log.' }
$visible = [bool]((Invoke-ReleaseDevice shell dumpsys window | Select-String 'mCurrentFocus') -match 'com\.abhatia1435\.ygram/')
[ordered]@{
    mode = $Mode
    versionCode = $VersionCode
    apkSha256 = $hash
    model = $Model
    os = (Invoke-ReleaseDevice shell getprop ro.build.version.release)
    processAlive = $true
    foreground = $visible
    visualAcceptance = 'Separate manual check'
} | ConvertTo-Json | Set-Content (Join-Path $ReportDirectory "device-$Mode.json") -Encoding utf8
if (!$visible) { throw 'Package installed but not in foreground. Check lock state.' }
'App is in the foreground. Verify first frame and navigation separately.'
