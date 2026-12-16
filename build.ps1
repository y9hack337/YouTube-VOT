param([switch]$Demo)
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$jdk = Join-Path $env:JAVA_HOME bin
$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { "$env:LOCALAPPDATA\Android\Sdk" }
$bt = "$sdk\build-tools\36.0.0"
$platform = "$sdk\platforms\android-35\android.jar"
$api = 'lib\api-82.jar'
$webkit = 'lib\webkit-1.14.0.jar'
if (!(Test-Path $api)) {
    Invoke-WebRequest 'https://api.xposed.info/de/robv/android/xposed/api/82/api-82.jar' -OutFile $api
}
if (!(Test-Path $webkit)) {
    New-Item -ItemType Directory -Force work | Out-Null
    $aar = 'work\webkit-1.14.0.aar'
    Invoke-WebRequest 'https://dl.google.com/dl/android/maven2/androidx/webkit/webkit/1.14.0/webkit-1.14.0.aar' -OutFile $aar
    if ((Get-FileHash $aar).Hash -ne '265604786EA1C9679E3F860F7F13072375C141F46DB9092ED8EF5ECD599A516D') { throw 'AndroidX archive checksum mismatch' }
    $zip = [IO.Compression.ZipFile]::OpenRead((Resolve-Path $aar).Path)
    try { [IO.Compression.ZipFileExtensions]::ExtractToFile($zip.GetEntry('classes.jar'), (Join-Path $PSScriptRoot $webkit)) }
    finally { $zip.Dispose() }
}
if ((Get-FileHash $webkit).Hash -ne '7AB072324A84B56A23FDBF31040ADB6D0F97C64FB5AD0965FF7834849FFEA5CE') { throw 'AndroidX WebKit checksum mismatch' }
if ((Get-FileHash $api).Hash -ne 'F48C635F1C7469FDEC0E00AD2EA0B7A6B2F5B55065784A35B7CA3A84615E8E25') { throw 'Xposed compile-only API checksum mismatch' }
function Invoke-BuildTool([string]$tool) {
    & $tool @args
    if ($LASTEXITCODE) { throw "$tool exited with code $LASTEXITCODE" }
}
$dir = "work\build-$([Guid]::NewGuid().ToString('N').Substring(0,8))"
New-Item -ItemType Directory -Force "$dir\bin",dist | Out-Null
$files = (Get-ChildItem src -Recurse -Filter *.java).FullName
$assets = @('-A','assets')
$res = 'res'
$manifest = 'AndroidManifest.xml'
$output = 'dist\VOT-YouTube.apk'
if ($Demo) {
    $files = @($files | Where-Object { $_ -notmatch '(Entry|Menus|Player|HostDiscovery)\.java$' }) + 'tests\Demo.java' + 'tests\HostFixture.java' + 'tests\TestApp.java'
    $assets = @()
    $res='tests\res'
    $manifest='tests\AndroidManifest.xml'
    $output='work\demo.apk'
}
Invoke-BuildTool "$jdk\javac.exe" --release 11 -encoding UTF-8 -cp "$platform;$api;$webkit" -d "$dir\bin" @files
Invoke-BuildTool "$jdk\jar.exe" cf "$dir\classes.jar" -C "$dir\bin" .
Invoke-BuildTool "$jdk\java.exe" -cp "$bt\lib\d8.jar" com.android.tools.r8.D8 --min-api 32 --lib $platform --classpath $api --output $dir "$dir\classes.jar" $webkit
Invoke-BuildTool "$bt\aapt2.exe" compile --dir $res -o "$dir\res.zip"
Invoke-BuildTool "$bt\aapt2.exe" link -I $platform --manifest $manifest @assets -o "$dir\app.apk" "$dir\res.zip"
Invoke-BuildTool "$jdk\jar.exe" uf "$dir\app.apk" -C $dir classes.dex LICENSE -C lib LICENSE-androidx-webkit.txt
Invoke-BuildTool "$bt\zipalign.exe" -f 4 "$dir\app.apk" "$dir\aligned.apk"
if ($env:VOT_KEYSTORE -and !$Demo) {
    if (!$env:VOT_STORE_PASSWORD) { throw 'Set VOT_STORE_PASSWORD for your signing key' }
    $key = $env:VOT_KEYSTORE
    $password = 'env:VOT_STORE_PASSWORD'
} else {
    $key = "$env:USERPROFILE\.android\youtube-vot-debug.p12"
    if (!(Test-Path $key)) {
        New-Item -ItemType Directory -Force (Split-Path $key) | Out-Null
        Invoke-BuildTool "$jdk\keytool.exe" -genkeypair -storetype PKCS12 -keystore $key -storepass debug-only -alias vot -keyalg RSA -keysize 3072 -validity 10000 -dname 'CN=YouTube VOT debug'
    }
    $password = 'pass:debug-only'
}
Invoke-BuildTool "$jdk\java.exe" -jar "$bt\lib\apksigner.jar" sign --ks $key --ks-pass $password --out $output "$dir\aligned.apk"
Invoke-BuildTool "$jdk\java.exe" -jar "$bt\lib\apksigner.jar" verify --verbose $output
Get-FileHash $output | Format-List Hash,Path
