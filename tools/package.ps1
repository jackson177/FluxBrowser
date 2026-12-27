param(
  [Parameter(Mandatory)][string]$Keystore,
  [Parameter(Mandatory)][string]$OutputDir,
  [string]$AarDir,
  [string]$KeyAlias='flux',
  [switch]$Light
)
$ErrorActionPreference='Stop'
if(!$env:FLUX_SIGN){throw 'Set FLUX_SIGN to the PKCS12 password for this process'}
$bt=Join-Path $env:ANDROID_HOME 'build-tools/36.0.0'
$build='build/outputs/apk/release'
$exe=if($IsWindows){'.exe'}else{''}
[void][IO.Directory]::CreateDirectory($OutputDir)
function Write-FluxRelease([string]$Unsigned,[string]$Signed,[int]$Code) {
  java --enable-native-access=ALL-UNNAMED -jar "$bt/lib/apksigner.jar" sign --ks $Keystore --ks-pass env:FLUX_SIGN --ks-type PKCS12 --ks-key-alias $KeyAlias --v4-signing-enabled false --out $Signed $Unsigned
  if($LASTEXITCODE){throw 'Signing failed'}
  java --enable-native-access=ALL-UNNAMED -jar "$bt/lib/apksigner.jar" verify --print-certs $Signed
  if($LASTEXITCODE){throw 'Verification failed'}
  & "$bt/zipalign$exe" -c 4 $Signed
  if($LASTEXITCODE){throw 'Alignment failed'}
  $info=& "$bt/aapt$exe" dump badging $Signed
  if($LASTEXITCODE -or $info[0] -notmatch "name='dev.fluxwave.browser' versionCode='$Code' versionName='2.2.6'"){throw 'Package mismatch'}
  $info | Select-String '^package:|^native-code:'
}
if($Light) {
  Write-FluxRelease "$build/Flux-release-unsigned.apk" "$OutputDir/Flux-2.2.6.apk" 46
} else {
  if(!$AarDir){throw 'Specify the GeckoView archive directory'}
  foreach($abi in 'arm64-v8a','armeabi-v7a','x86_64') {
    $aar="$AarDir/geckoview-$abi.aar"
    $signed="$OutputDir/Flux-2.2.6-Engine-$abi.apk"
    node tools/engine.cjs prepare $abi $aar "$build/Flux-$abi-release-unsigned.apk" build/prepared.apk
    if($LASTEXITCODE){throw 'Preparation failed'}
    & "$bt/zipalign$exe" -f 4 build/prepared.apk build/aligned.apk
    if($LASTEXITCODE){throw 'Alignment failed'}
    Write-FluxRelease build/aligned.apk $signed 47
    node tools/engine.cjs plan $abi $aar $signed
    if($LASTEXITCODE){throw 'Plan verification failed'}
  }
  $used=(Get-Content recipes/engine/*.plan | Where-Object { $_ -match '^L ' } | ForEach-Object { $_.Split(' ')[2] })
  Get-ChildItem recipes/engine -Filter '*.bin' -File | Where-Object { $_.BaseName -match '^[a-f0-9]{64}$' -and $_.BaseName -notin $used } | ForEach-Object { Remove-Item -LiteralPath $_.FullName }
}
