# Download native libraries that have no Maven artifact into app/libs/ (git-ignored), checksum verified.
# Needed before any Gradle build. Sources: docs/DEPENDENCIES.md.
$ErrorActionPreference = 'Stop'
$Root = Split-Path -Parent $PSScriptRoot
$Version = '2.0.4'
$Sha256 = '1a0408dd0b315e20c2f7a340476c56e5581e923f44e0dc38e9f7750640905efc'
$Libs = Join-Path $Root 'app/libs'
$Dest = Join-Path $Libs "sherpa-onnx-$Version.aar"

New-Item -ItemType Directory -Force -Path $Libs | Out-Null
if ((Test-Path $Dest) -and ((Get-FileHash $Dest -Algorithm SHA256).Hash.ToLower() -eq $Sha256)) {
    Write-Host "have  $Sha256  app/libs/sherpa-onnx-$Version.aar"
    exit 0
}
$Part = "$Dest.part"
Invoke-WebRequest -Uri "https://github.com/k2-fsa/sherpa-onnx/releases/download/v$Version/sherpa-onnx-$Version.aar" -OutFile $Part
$Got = (Get-FileHash $Part -Algorithm SHA256).Hash.ToLower()
if ($Got -ne $Sha256) {
    Remove-Item $Part
    throw "CHECKSUM MISMATCH for sherpa-onnx-$Version.aar: got $Got"
}
Move-Item -Force $Part $Dest
Write-Host "ok    $Got  app/libs/sherpa-onnx-$Version.aar"
