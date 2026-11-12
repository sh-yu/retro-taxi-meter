param(
    [string]$AndroidSdk = $env:ANDROID_HOME,
    [string]$JavaHome = $env:JAVA_HOME,
    [string]$SigningDirectory = (Join-Path $env:LOCALAPPDATA 'RetroTaxiArcade/signing'),
    [switch]$AutoPreview
)

$ErrorActionPreference = 'Stop'
if (!$AndroidSdk) { $AndroidSdk = Join-Path $env:LOCALAPPDATA 'Android/Sdk' }
if (!$JavaHome) { $JavaHome = 'C:/Program Files/Android/Android Studio/jbr' }
$tools = Join-Path $AndroidSdk 'build-tools/36.0.0'
$root = Split-Path -Parent $PSScriptRoot
$variant = if ($AutoPreview) { 'autoPreview' } else { 'release' }
$task = if ($AutoPreview) { 'assembleAutoPreview' } else { 'assembleRelease' }
$unsigned = Join-Path $root "app/build/outputs/apk/$variant/app-$variant-unsigned.apk"
if (!(Test-Path -LiteralPath $unsigned)) { throw "Run :app:$task first." }
$dist = (New-Item -ItemType Directory -Force -Path (Join-Path $root 'dist')).FullName
$signDir = (New-Item -ItemType Directory -Force -Path $SigningDirectory).FullName
$keystore = Join-Path $signDir 'retro-taxi-release.p12'
$password = Join-Path $signDir 'password.xml'
if ((Test-Path $keystore) -ne (Test-Path $password)) {
    throw 'Restore the existing release keystore or its password file before signing.'
}
$aligned = Join-Path $dist "$variant-aligned-unsigned.tmp"
$apk = Join-Path $dist $(if ($AutoPreview) { 'retro-taxi-meter-auto-preview.apk' } else { 'retro-taxi-meter.apk' })
$oldJavaHome = $env:JAVA_HOME
$env:JAVA_HOME = $JavaHome
try {
    if (!(Test-Path $keystore)) {
        $bytes = New-Object byte[] 32
        $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
        try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
        $env:RETRO_TAXI_SIGNING_PASS = [Convert]::ToBase64String($bytes)
        $secret = ConvertTo-SecureString $env:RETRO_TAXI_SIGNING_PASS -AsPlainText -Force
        & (Join-Path $JavaHome 'bin/keytool.exe') -genkeypair -keystore $keystore -storetype PKCS12 `
            -alias retro-taxi -keyalg RSA -keysize 3072 -validity 10000 -dname 'CN=Retro Taxi Arcade' `
            -storepass:env RETRO_TAXI_SIGNING_PASS -keypass:env RETRO_TAXI_SIGNING_PASS
        if ($LASTEXITCODE -ne 0) { throw 'Key creation failed.' }
        $secret | Export-Clixml -LiteralPath $password
    } else {
        $secret = Import-Clixml -LiteralPath $password
        $env:RETRO_TAXI_SIGNING_PASS = [Net.NetworkCredential]::new('', $secret).Password
    }
    & (Join-Path $tools 'zipalign.exe') -f -p 4 $unsigned $aligned
    if ($LASTEXITCODE -ne 0) { throw 'APK alignment failed.' }
    & (Join-Path $tools 'apksigner.bat') sign --ks $keystore --ks-key-alias retro-taxi `
        --ks-pass env:RETRO_TAXI_SIGNING_PASS --out $apk $aligned
    if ($LASTEXITCODE -ne 0) { throw 'APK signing failed.' }
    & (Join-Path $tools 'apksigner.bat') verify --verbose $apk
    if ($LASTEXITCODE -ne 0) { throw 'APK signature verification failed.' }
    Get-FileHash -Algorithm SHA256 -LiteralPath $apk
} finally {
    Remove-Item -LiteralPath $aligned -ErrorAction SilentlyContinue
    Remove-Item Env:RETRO_TAXI_SIGNING_PASS -ErrorAction SilentlyContinue
    $env:JAVA_HOME = $oldJavaHome
}
