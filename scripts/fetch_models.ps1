# Download every model into models/ (git-ignored) and print SHA-256 checksums.
# Windows twin of scripts/fetch_models.sh. Layout must match ModelPaths.kt.
# Needs Windows 10+ (tar.exe built in) and PowerShell 5.1 or 7.
#
# Usage: powershell -ExecutionPolicy Bypass -File scripts\fetch_models.ps1 [-SkipIndic] [-SkipLlm]
param(
    [switch]$SkipIndic,
    [switch]$SkipLlm
)
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'  # Invoke-WebRequest is very slow with the progress bar on

$Root = Split-Path -Parent $PSScriptRoot
$Out = Join-Path $Root 'models'

$GH = 'https://github.com/k2-fsa/sherpa-onnx/releases/download'
$HfHi = 'https://huggingface.co/NiranjanYadavIN/indicconformer-sherpa-onnx/resolve/dc0fe4b4f11c4970a76b2935a4191d7da3d128cc'
$HfLlm = 'https://huggingface.co/soniqo/FunctionGemma-270M-LiteRT-LM/resolve/d34a12ed4ed517a0d3b1da3d0ac8f12494c55d74'
$AsrEn = 'sherpa-onnx-nemo-parakeet_tdt_ctc_110m-en-36000-int8'

function Get-Sha([string]$Path) { (Get-FileHash -Algorithm SHA256 -Path $Path).Hash.ToLower() }

function Get-Model([string]$Url, [string]$Dest, [string]$Want = '') {
    New-Item -ItemType Directory -Force -Path (Split-Path -Parent $Dest) | Out-Null
    $rel = $Dest.Substring($Root.Length + 1)
    if ((Test-Path $Dest) -and $Want -and ((Get-Sha $Dest) -eq $Want)) {
        Write-Host "have  $(Get-Sha $Dest)  $rel"
        return
    }
    Write-Host "get   $rel"
    $part = "$Dest.part"
    Invoke-WebRequest -Uri $Url -OutFile $part -UseBasicParsing
    $got = Get-Sha $part
    if ($Want -and $got -ne $Want) {
        Remove-Item -Force $part
        throw "CHECKSUM MISMATCH for $Url`n  expected $Want`n  got      $got"
    }
    Move-Item -Force $part $Dest
    Write-Host "ok    $got  $rel"
}

New-Item -ItemType Directory -Force -Path $Out | Out-Null

Get-Model "$GH/asr-models/silero_vad.onnx" (Join-Path $Out 'vad/silero_vad.onnx') `
    '9e2449e1087496d8d4caba907f23e0bd3f78d91fa552479bb9c23ac09cbb1fd6'

Get-Model "$GH/speaker-recongition-models/wespeaker_en_voxceleb_resnet34_LM.onnx" (Join-Path $Out 'speaker/speaker.onnx') `
    'ce2c5db3fb2c438f1d58de35577c951bc27ea0d41ef74968de4a480a1a59e39b'

$asrDir = Join-Path $Out 'asr-en'
if (-not ((Test-Path (Join-Path $asrDir 'model.int8.onnx')) -and (Test-Path (Join-Path $asrDir 'tokens.txt')))) {
    $tmp = Join-Path ([System.IO.Path]::GetTempPath()) ("handshake-" + [guid]::NewGuid())
    New-Item -ItemType Directory -Force -Path $tmp | Out-Null
    try {
        $archive = Join-Path $tmp 'asr-en.tar.bz2'
        Get-Model "$GH/asr-models/$AsrEn.tar.bz2" $archive '17f945007b52ccd8b7200ffc7c5652e9e8e961dfdf479cefcabd06cf5703630b'
        tar -xjf $archive -C $tmp "./$AsrEn/model.int8.onnx" "./$AsrEn/tokens.txt"
        if ($LASTEXITCODE -ne 0) { throw "tar failed with exit code $LASTEXITCODE" }
        New-Item -ItemType Directory -Force -Path $asrDir | Out-Null
        Move-Item -Force (Join-Path $tmp "$AsrEn/model.int8.onnx") $asrDir
        Move-Item -Force (Join-Path $tmp "$AsrEn/tokens.txt") $asrDir
    } finally {
        Remove-Item -Recurse -Force $tmp -ErrorAction SilentlyContinue
    }
}
Write-Host "ok    $(Get-Sha (Join-Path $asrDir 'model.int8.onnx'))  models/asr-en/model.int8.onnx"
Write-Host "ok    $(Get-Sha (Join-Path $asrDir 'tokens.txt'))  models/asr-en/tokens.txt"

# Hindi, Tamil and Kannada: IndicConformer int8 + the repo's shared tokens.
$IndicTokens = 'ee60967630213f31951817ac8b402b92ec18cce80718a24a49b388e56672dfb2'
$Indic = @{
    'hi' = '915c71e04dd7e5378a4057fdebb252b3a587188e4e99db6d7ce0909ad5ad05fa'
    'ta' = 'abb7b59d706b8d27ba3fb5e5e3db7671c9e1a09bf7bc6122de507c60030e65fb'
    'kn' = 'b226ce7e4ea35b0dd66991964bd00e011b6b14b0fcdf4f7d1cccd777781c94dc'
}
if (-not $SkipIndic) {
    foreach ($lang in 'hi', 'ta', 'kn') {
        Get-Model "$HfHi/$lang/model.int8.onnx" (Join-Path $Out "asr-$lang/model.int8.onnx") $Indic[$lang]
        Get-Model "$HfHi/tokens.txt" (Join-Path $Out "asr-$lang/tokens.txt") $IndicTokens
    }
}

if (-not $SkipLlm) {
    Get-Model "$HfLlm/model.litertlm" (Join-Path $Out 'llm/functiongemma-270m.litertlm') `
        '67ca5996bc3d2d4c2f2247275679cdde083d164398be24c404a1ef7273ba671c'
}

Write-Host ''
Write-Host 'Models:'
Get-ChildItem -Recurse -File $Out | ForEach-Object {
    '{0,9:N1} MB  {1}' -f ($_.Length / 1MB), $_.FullName.Substring($Root.Length + 1)
}
