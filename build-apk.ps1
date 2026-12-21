param(
    [Parameter(Position = 0)]
    [string]$Version
)

$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$statePath = Join-Path $root '.apk-version.json'
$lockPath = Join-Path $root '.apk-build.lock'
$dist = Join-Path $root 'dist'
$lock = $null

try {
    $lock = [System.IO.File]::Open($lockPath, 'OpenOrCreate', 'ReadWrite', 'None')
    $state = @{ versionName = '1.0.0'; versionCode = 1 }
    if (Test-Path -LiteralPath $statePath) {
        $saved = Get-Content -LiteralPath $statePath -Raw | ConvertFrom-Json
        if ($saved.versionName -notmatch '^\d+\.\d+\.\d+$' -or
            $null -eq $saved.versionCode -or [long]$saved.versionCode -lt 1 -or
            [long]$saved.versionCode -ge 2100000000) {
            throw 'Invalid .apk-version.json; correct it before building.'
        }
        $state.versionName = $saved.versionName
        $state.versionCode = [long]$saved.versionCode
    }

    if ([string]::IsNullOrWhiteSpace($Version)) {
        $parts = $state.versionName.Split('.')
        $Version = '{0}.{1}.{2}' -f $parts[0], $parts[1], ([long]$parts[2] + 1)
    }
    if ($Version -notmatch '^\d+\.\d+\.\d+$' -or $Version.Length -gt 40) {
        throw 'Version must have the form MAJOR.MINOR.PATCH, for example 1.2.3.'
    }
    $code = [long]$state.versionCode + 1
    if ($code -gt 2100000000) { throw 'Android versionCode limit reached.' }

    if (-not $env:JAVA_HOME) { $env:JAVA_HOME = [Environment]::GetEnvironmentVariable('JAVA_HOME', 'User') }
    if (-not $env:ANDROID_HOME) { $env:ANDROID_HOME = [Environment]::GetEnvironmentVariable('ANDROID_HOME', 'User') }
    if (-not $env:JAVA_HOME -or -not (Test-Path (Join-Path $env:JAVA_HOME 'bin\java.exe'))) { throw 'Set JAVA_HOME to a JDK 17 installation.' }
    if (-not $env:ANDROID_HOME -or -not (Test-Path $env:ANDROID_HOME)) { throw 'Set ANDROID_HOME to the Android SDK directory.' }
    $env:ANDROID_SDK_ROOT = $env:ANDROID_HOME
    $env:Path = (Join-Path $env:JAVA_HOME 'bin') + ';' + $env:Path
    if ($env:CODEX_THREAD_ID -and $env:JAVA_TOOL_OPTIONS -notmatch 'jdk\.net\.unixdomain\.tmpdir') {
        $env:JAVA_TOOL_OPTIONS = "$env:JAVA_TOOL_OPTIONS -Djdk.net.unixdomain.tmpdir=C:\Windows\Temp".Trim()
    }

    $architectures = @('arm64-v8a', 'armeabi-v7a')
    foreach ($abi in $architectures) {
        $output = Join-Path $dist "douyin-emoji-v$Version-code$code-$abi-debug.apk"
        if (Test-Path -LiteralPath $output) { throw "Output already exists: $output" }
    }
    $localGradle = 'D:\000_env\android-build\gradle-8.9\bin\gradle.bat'
    $gradle = if (Test-Path -LiteralPath $localGradle) { $localGradle } else { Join-Path $root 'gradlew.bat' }
    Write-Host "Building version $Version (versionCode $code)..."
    Push-Location $root
    try {
        & $gradle ':app:assembleDebug' "-PapkVersionName=$Version" "-PapkVersionCode=$code"
        if ($LASTEXITCODE -ne 0) { throw "Gradle failed with exit code $LASTEXITCODE." }
    } finally { Pop-Location }

    $apkDir = Join-Path $root 'app\build\outputs\apk\debug'
    $metadata = Get-Content -LiteralPath (Join-Path $apkDir 'output-metadata.json') -Raw | ConvertFrom-Json
    $outputs = @{}
    foreach ($abi in $architectures) {
        $matchingElements = @($metadata.elements | Where-Object { @($_.filters | Where-Object { $_.filterType -eq 'ABI' -and $_.value -eq $abi }).Count -eq 1 })
        if ($matchingElements.Count -ne 1 -or $matchingElements[0].versionCode -ne $code -or $matchingElements[0].versionName -ne $Version) {
            throw "Missing or invalid build metadata for $abi."
        }
        $apk = Join-Path $apkDir $matchingElements[0].outputFile
        if (-not (Test-Path -LiteralPath $apk)) { throw "Gradle did not produce the expected APK for $abi." }
        $outputs[$abi] = $apk
    }
    New-Item -ItemType Directory -Force -Path $dist | Out-Null
    foreach ($abi in $architectures) {
        $output = Join-Path $dist "douyin-emoji-v$Version-code$code-$abi-debug.apk"
        Copy-Item -LiteralPath $outputs[$abi] -Destination $output
        Write-Host "APK ($abi): $output"
    }
    @{ versionName = $Version; versionCode = $code } | ConvertTo-Json | Set-Content -LiteralPath $statePath -Encoding UTF8
    Write-Host "Version: $Version; versionCode: $code"
} catch {
    Write-Error $_
    exit 1
} finally {
    if ($lock) { $lock.Dispose() }
}
