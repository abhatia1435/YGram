# Run on an already signed local candidate. Only public metadata is printed.
param(
    [Parameter(Mandatory)][string]$Apk,
    [Parameter(Mandatory)][string]$ExpectedSignerSha256,
    [Parameter(Mandatory)][string]$Version,
    [Parameter(Mandatory)][int]$VersionCode,
    [Parameter(Mandatory)][int]$PreviousCode,
    [Parameter(Mandatory)][string]$ReportDirectory
)
$ErrorActionPreference = 'Stop'
if ($PreviousCode -lt 0 -or $VersionCode -le $PreviousCode) { throw 'Version code must increase.' }
$binarySuffix = if ($env:OS -eq 'Windows_NT') { '.exe' } else { '' }
$tools = Join-Path $env:ANDROID_HOME 'build-tools/36.0.0'
$java = Join-Path $env:JAVA_HOME 'bin/java'
$Apk = (Resolve-Path -LiteralPath $Apk).Path
$expected = $ExpectedSignerSha256.Replace(':','')
if ($expected -notmatch '^[0-9a-f]{64}$') { throw 'Invalid signer fingerprint.' }
$report = & $java -jar "$tools/lib/apksigner.jar" verify --verbose --print-certs $Apk
if ($LASTEXITCODE -or $report -notcontains "Signer #1 certificate SHA-256 digest: $expected" -or
    $report -notcontains 'Number of signers: 1' -or
    !($report -match '^Verified using v2 scheme .*: true$')) { throw 'Unexpected APK signature.' }
& "$tools/zipalign" -c -P 16 4 $Apk
if ($LASTEXITCODE) { throw 'APK zip alignment failed.' }
$info = & "$tools/aapt" dump badging $Apk
if ($LASTEXITCODE -or !($info -like "package: name='com.abhatia1435.ygram' versionCode='$VersionCode' versionName='$Version'*") -or
    $info -notcontains "application-label:'YGram'" -or $info -notcontains "native-code: 'arm64-v8a'" -or
    $info -notcontains "sdkVersion:'23'" -or $info -notcontains "targetSdkVersion:'36'" -or
    ($info -match '^application-(debuggable|testOnly)')) { throw 'Release identity, ABI or flags failed.' }
$manifest = & "$tools/aapt" dump xmltree $Apk AndroidManifest.xml
if ($LASTEXITCODE -or !($manifest -match 'android:allowBackup.*\(type 0x12\)0x0$') -or
    ($manifest -match 'android:(debuggable|testOnly).*0xffffffff|com\.abhatia1435\.ygram\.beta')) {
    throw 'Unexpected manifest flags or beta identity.'
}
# Public 0.1.0 had no accent aliases. Require exactly five disabled aliases on newer builds.
$aliases = @()
if ($Version -ne '0.1.0') {
    $aliases = @('Red','Yellow','Green','Black','Purple') | ForEach-Object { 'org.telegram.messenger.YGram' + $_ + 'Icon' }
}
$xmlText = $manifest -join [char]10
$aliasPattern = 'android:name[^\r\n=]*="org\.telegram\.messenger\.YGram\w+Icon"'
if ([regex]::Matches($xmlText, $aliasPattern).Count -ne $aliases.Count) {
    throw 'Unexpected launcher accent count.'
}
foreach ($name in $aliases) {
    $node = @($xmlText -split '(?m)^\s*E: activity-alias\b' | Where-Object { $_.Contains($name) })
    if ($node.Count -ne 1) { throw 'Unexpected launcher alias node.' }
    $attrs = ($node[0] -split '(?m)^\s*E: ')[0]
    if (!$attrs.Contains($name) -or $attrs -notmatch 'android:enabled.*\(type 0x12\)0x0\b' -or
        $attrs -notmatch 'android:targetActivity.*"org\.telegram\.ui\.LaunchActivity"') {
        throw 'Launcher accents must be disabled and target LaunchActivity.'
    }
}
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [IO.Compression.ZipFile]::OpenRead($Apk)
try {
    $names = $zip.Entries.FullName
    if ($names -notcontains 'lib/arm64-v8a/libtmessages.49.so' -or $names -notcontains 'lib/arm64-v8a/libtwidget.so' -or
        ($names -match '(^|/)(google-services\.json|ygram\.properties|local\.properties|[^/]+\.(jks|keystore|p12|dpapi))$')) {
        throw 'Missing native library or unexpected private file.'
    }
} finally { $zip.Dispose() }
# A valid manifest and signature do not guarantee Telegram's dynamic strings survived R8.
$table = & "$tools/aapt2$binarySuffix" dump resources $Apk
if ($LASTEXITCODE) { throw 'Resource inspection failed.' }
$required = @('Page1Title','Page1Message','TelegramVersion','YGramSettings','YGramWait')
if ($Version -eq '0.1.0') {
    $required += 'YGramFullWarning'
} else {
    $required += @('YGramBotGrantInfo','YGramBotConfirm','YGramDisclosure','YGramReport','YGramDiagnostics',
        'YGramStyleMaterial','YGramStyleTelegram','YGramGifSize','YGramHaptics','YGramDirectAdd')
}
foreach ($resource in $required) {
    if (!($table -match "resource 0x[0-9a-f]+ string/$resource(?: |$)")) {
        throw "Missing release string $resource"
    }
}
$table = $null
$permissions = @(& "$tools/aapt" dump permissions $Apk)
if ($LASTEXITCODE -or !$permissions.Count) { throw 'Permission dump failed.' }
$permissions = @($permissions | Where-Object { $_ -match '^uses-permission|^permission:' } | Sort-Object -Unique)
if (!$permissions.Count) { throw 'Missing permissions.' }
$baseline = Join-Path $PSScriptRoot 'alpha1-permissions.txt'
$report = New-Item -ItemType Directory -Force -Path $ReportDirectory
$permissions | Set-Content (Join-Path $report.FullName 'permissions.txt') -Encoding utf8
if (!(Test-Path $baseline) -or (Compare-Object @(Get-Content $baseline) $permissions)) {
    throw 'Review the permission changes in permissions.txt before updating the approved list.'
}
& python (Join-Path $PSScriptRoot 'check-apk-elf.py') $Apk "$tools/aapt2$binarySuffix"
if ($LASTEXITCODE) { throw 'APK integrity or native checks failed.' }
$hash = (Get-FileHash -LiteralPath $Apk -Algorithm SHA256).Hash.ToLowerInvariant()
$hash + '  ' + (Split-Path $Apk -Leaf) | Set-Content (Join-Path $report.FullName 'SHA256SUMS.txt') -Encoding ascii
[ordered]@{
    version = $Version
    versionCode = $VersionCode
    previousCode = $PreviousCode
    signerSha256 = $expected
    apkSha256 = $hash
    checkedUtc = [DateTime]::UtcNow.ToString('o')
    deviceTests = 'Record separately'
    publication = 'Manual approval required'
} | ConvertTo-Json | Set-Content (Join-Path $report.FullName 'verification.json') -Encoding utf8
"Verified YGram $Version ($VersionCode) ARM64, signature, alignment, production package and manifest."
$hash
