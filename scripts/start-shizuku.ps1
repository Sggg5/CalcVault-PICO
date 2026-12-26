param(
    [string]$Device = ""
)

$ErrorActionPreference = "Stop"

$adb = Get-Command adb -ErrorAction SilentlyContinue | Select-Object -ExpandProperty Source
if (-not $adb) {
    $fallback = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
    if (Test-Path $fallback) { $adb = $fallback }
    else { throw "未找到 adb.exe，请确认已安装 Android SDK Platform-Tools。" }
}

if ([string]::IsNullOrWhiteSpace($Device)) {
    $lines = & $adb devices | Select-Object -Skip 1 | Where-Object { $_ -match "\tdevice$" }
    if (-not $lines) { throw "未检测到已连接的 PICO 设备。" }
    $Device = ($lines | Select-Object -First 1).Split("`t")[0].Trim()
}

Write-Host "目标设备: $Device"

$apkPath = (& $adb -s $Device shell "pm path moe.shizuku.privileged.api" | Out-String).Trim()
if (-not $apkPath) {
    throw "设备上未安装 Shizuku (moe.shizuku.privileged.api)。"
}
$baseApk = $apkPath -replace "^package:", "" -replace "/base\.apk.*$", ""
$starter = "$baseApk/lib/arm64/libshizuku.so"

Write-Host "启动 Shizuku 服务: $starter"
$out = & $adb -s $Device shell "$starter" 2>&1
Write-Host ($out | Out-String)

Start-Sleep -Seconds 2
$proc = (& $adb -s $Device shell "ps -A | grep shizuku" | Out-String).Trim()
if ($proc) {
    Write-Host "Shizuku 已运行:`n$proc" -ForegroundColor Green
} else {
    Write-Host "未检测到 shizuku_server 进程，请检查上方输出或改为在头显 Shizuku App 内通过无线调试启动。" -ForegroundColor Yellow
    exit 1
}
