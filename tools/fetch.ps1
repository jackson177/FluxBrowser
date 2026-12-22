param([Parameter(Mandatory)][string]$AarDir)
$ErrorActionPreference='Stop'
[void][IO.Directory]::CreateDirectory($AarDir)
$version='162.0.20261214154921'
foreach($abi in 'arm64-v8a','armeabi-v7a','x86_64') {
  $name="geckoview-$abi"
  $file=Join-Path $AarDir "$name.aar"
  $url="https://maven.mozilla.org/maven2/org/mozilla/geckoview/$name/$version/$name-$version.aar"
  if(!(Test-Path -LiteralPath $file)) {
    Invoke-WebRequest -Uri $url -OutFile "$file.part" -MaximumRedirection 0
    Move-Item -LiteralPath "$file.part" -Destination $file
  }
  $expected=(Select-String -LiteralPath 'tools/engine.cjs' -SimpleMatch "'$abi':'").Line.Split("'")[3]
  if(!$expected -or (Get-FileHash -LiteralPath $file -Algorithm SHA256).Hash -ne $expected) {throw "Unexpected archive for $abi"}
  "Verified $abi"
}
