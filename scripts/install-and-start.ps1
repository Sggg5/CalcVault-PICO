param(
    [string]$Device = ""
)

$ErrorActionPreference = "Stop"

$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$rootDir = Split-Path -Parent $scriptDir
$apk = Join-Path $rootDir "app\build\outputs\apk\debug\app-debug.apk"

if (-not (Test-Path $apk)) {
    throw "未找到 APK: $apk，请先执行 gradlew.bat assembleDebug。"
}

$adb = Get-Command adb -ErrorAction SilentlyContinue | Select-Object -ExpandProperty Source
if (-not $adb) {
    $fallback = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
    if (Test-Path $fallback) { $adb = $fallback }
    else { throw "未找到 adb.exe。" }
}

if ([string]::IsNullOrWhiteSpace($Device)) {
    $lines = & $adb devices | Select-Object -Skip 1 | Where-Object { $_ -match "\tdevice$" }
    if (-not $lines) { throw "未检测到已连接的 PICO 设备。" }
    $Device = ($lines | Select-Object -First 1).Split("`t")[0].Trim()
}

Write-Host "安装 APK 到 $Device ..."
& $adb -s $Device install -r $apk
if ($LASTEXITCODE -ne 0) { throw "安装 APK 失败。" }

& (Join-Path $scriptDir "start-shizuku.ps1") -Device $Device

Write-Host "启动 计算器 (com.pico.calcvault) ..."
& $adb -s $Device shell "am start -n com.pico.calcvault/.MainActivity"
