param([switch]$Live)
$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
$jdk=Join-Path $env:JAVA_HOME bin
New-Item -ItemType Directory -Force work/check | Out-Null
& "$jdk/javac.exe" --release 11 -encoding UTF-8 -d work/check src/ru/vot/Proto.java src/ru/vot/Vot.java src/ru/vot/Ducking.java src/ru/vot/PlaybackRate.java src/ru/vot/SkipPlan.java tests/Check.java
if ($LASTEXITCODE) {throw 'Compilation failed'}
& "$jdk/java.exe" -cp work/check ru.vot.Check | Set-Content work/test-requests.txt
if ($LASTEXITCODE) {throw 'Protocol check failed'}
$expected=Get-Content tests/vot-1.11.12.3.json -Raw | ConvertFrom-Json
$lines=Get-Content work/test-requests.txt
if (($lines[0..1] -join "`n") -cne ($expected.wire -join "`n")) {throw 'Different request, signature or audio chunk'}
if ($lines.Count -ne 272 -or ($lines[2..271] -join ' ') -cne $expected.levels) {throw 'Smart ducking changed'}
function Read-Languages($file,$field) {
    $text=Get-Content "src/ru/vot/$file.java" -Raw
    return [regex]::Match($text,($field+'="([^"]+)"')).Groups[1].Value
}
if ((Read-Languages CaptionLanguages CODES) -cne $expected.subtitleLanguages) {throw 'Subtitle languages changed'}
if ((Read-Languages UiLanguage LANGS) -cne $expected.menuLanguages) {throw 'Menu languages changed'}
Write-Output 'VOT 1.11.12.3 PASS (request, HMAC, audio chunk, 270 ducking steps, subtitles and menu languages)'
if ($Live) {
    & "$jdk/java.exe" -cp work/check ru.vot.Check live
    if ($LASTEXITCODE) {throw 'Translation check failed'}
}
