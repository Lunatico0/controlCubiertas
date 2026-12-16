# Arma el APK firmado de TireOps para Android.
#
#   powershell -File mobile/scripts/build-apk.ps1
#
# Pasos: build del frontend para Android (VITE_API_URL absoluta, sale a mobile/www) -> cap sync
# -> gradlew assembleRelease -> copia a mobile/dist/TireOps-<version>.apk.
#
# Firma: el keystore vive FUERA del repo (por default en ~/tireops-android). La contraseña
# NUNCA va en un archivo de texto: se toma de $env:TIREOPS_KS_PASS y, si no está, se pide por
# consola (o se lee de keystore-pass.dpapi, cifrada con DPAPI para el usuario de Windows, si
# existe). Sin contraseña el APK sale sin firmar y Android no lo instala.

$ErrorActionPreference = 'Stop'
$mobile = Split-Path -Parent $PSScriptRoot
$root = Split-Path -Parent $mobile
$ksDir = Join-Path $env:USERPROFILE 'tireops-android'

if (-not $env:TIREOPS_KS_PASS) {
  $dpapi = Join-Path $ksDir 'keystore-pass.dpapi'
  if (Test-Path $dpapi) {
    $sec = Get-Content $dpapi | ConvertTo-SecureString
  } else {
    $sec = Read-Host 'Contraseña del keystore de TireOps' -AsSecureString
  }
  $env:TIREOPS_KS_PASS = [System.Net.NetworkCredential]::new('', $sec).Password
}

# Capacitor 9 compila con Java 21: se usa el JDK de Android Studio aunque el JAVA_HOME del
# sistema apunte a uno más viejo (en esta PC, JDK 17). TIREOPS_JAVA_HOME lo pisa si hace falta.
$jbr = if ($env:TIREOPS_JAVA_HOME) { $env:TIREOPS_JAVA_HOME } else { 'C:\Program Files\Android\Android Studio\jbr' }
if (Test-Path $jbr) { $env:JAVA_HOME = $jbr }

$version = (Get-Content (Join-Path $root 'package.json') -Raw | ConvertFrom-Json).version
Write-Host "TireOps Android $version"

Push-Location (Join-Path $root 'frontend')
try { npm run build:android; if ($LASTEXITCODE) { throw 'build:android falló' } } finally { Pop-Location }

Push-Location $mobile
try { npx cap sync android; if ($LASTEXITCODE) { throw 'cap sync falló' } } finally { Pop-Location }

Push-Location (Join-Path $mobile 'android')
try { .\gradlew.bat assembleRelease --console=plain; if ($LASTEXITCODE) { throw 'gradle falló' } } finally { Pop-Location }

$apk = Join-Path $mobile 'android\app\build\outputs\apk\release\app-release.apk'
if (-not (Test-Path $apk)) { throw "No se generó el APK firmado ($apk). ¿Falta el keystore?" }
$dist = Join-Path $mobile 'dist'
New-Item -ItemType Directory -Force -Path $dist | Out-Null
$out = Join-Path $dist "TireOps-$version.apk"
Copy-Item $apk $out -Force
Write-Host "Listo: $out"
