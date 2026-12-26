# 计算器

专为 PICO OS 设计的**单 APK 伪装计算器 + 系统级应用隐藏私密空间**（包名：`com.pico.calcvault`，显示名称：`计算器`）。  
**内置无线调试引擎（ADB-over-TLS），无需额外安装 Shizuku**，并已按 [PICO VibeLab 云打包要求](https://developer-cn.picoxr.com/document/distribute/pico-vibelab-requirements/) 完成仓库结构、3D 分层空间图标（含 SDF）与构建配置适配。

## 核心功能

- **计算器伪装入口**：桌面显示为深色现代风「计算器」，正常打开没有任何私密空间提示。
- **暗门解锁**：首次使用设置 4–8 位数字密码并按 `=` 确认；之后输入密码并按 `=` 即可进入私密空间，其余输入正常计算。
- **真正隐藏资源库图标**：支持隐藏 **VR 应用与 2D 安卓应用**（非虚拟容器，原生运行不掉帧）。
- **三后端自动兼容**：
  1. **内置无线调试（推荐，免装 Shizuku）**：基于 `libadb-android` + `conscrypt-android` + `NsdManager` mDNS 自动发现，极简 2 步完成首次配对，重启后一键重连。
  2. **外部 Shizuku（可选）**：若设备已运行 Shizuku 可直接授权使用。
  3. **Device Owner（可选）**：未登录账号的新设备可通过电脑 ADB 设为 Device Owner，重启永久生效。
- **防窥与自动上锁**：
  - 进入私密空间后开启 `FLAG_SECURE` 防截屏/录屏；
  - 离开窗口自动锁回计算器（打开无线调试配对弹窗期间保持打开，方便并排查看 6 位配对码）；
  - 轻量后台服务 `AutoRelockService` 仅在有临时解锁应用时运行，检测目标应用退出或息屏后自动重新隐藏。
- **安全保护名单**：内置 `SafetyGuard`，禁止误隐藏本应用、Shizuku、`com.picoxr.launcher`、`com.picoxr.systemui` 等关键系统组件。

## 使用步骤（免装 Shizuku，只需配对一次）

1. 前往本仓库 [Releases](https://github.com/Sggg5/CalcVault-PICO/releases) 下载最新签名 APK 并安装到 PICO 头显（或从源码构建）。
2. 打开资源库里的 **「计算器」**，首次按提示输入 **4–8 位数字 + `=`**，再次输入并按 `=` 确认密码。
3. 在私密空间内点击 **「激活权限」**：
   - **第 1 步**：点击 **「打开无线调试」**（需连接 Wi-Fi），下滑点 **「无线调试」文字**（不要只点开关）→ 点 **「使用配对码配对设备」**；
   - **第 2 步**：看到 **6 位配对码** 后，直接在本窗口填入（或点击顶部通知栏的 **「输入配对码」** 直接回复，无需切回本窗口）。
4. 配对成功后点击 **「添加」**，挑选要隐藏的 VR 或 2D 应用点击 **「隐藏并加入」**，应用会立即从资源库消失。
5. 首次连接成功会自动授予 `WRITE_SECURE_SETTINGS`；之后头显重启并在已信任 Wi-Fi 下，进入私密空间会自动尝试开启无线调试并静默重连。

> *备注：受 Android 系统安全限制，无线调试需要设备连接 Wi-Fi，且重启头显后需手动开启一次「无线调试」开关。*

## 可选方案

### 外部 Shizuku
若设备已安装并启动 Shizuku（或通过电脑运行 `scripts\start-shizuku.ps1`），可在配对弹窗底部点击 **「已安装 Shizuku？直接授权」**。

### Device Owner（重启不失效）
仅限未登录任何账号的新设备或恢复出厂后使用：

```powershell
adb shell dpm set-device-owner com.pico.calcvault/.admin.VaultDeviceAdminReceiver
```

## 应急恢复命令

如果忘记密码或需要手动恢复某个应用：

```powershell
adb shell pm enable --user 0 <应用包名>
```

（若使用 Device Owner 隐藏，请在私密空间「设置 → 恢复所有已隐藏应用」中恢复。）

## VibeLab 工程规范与工具链

| 配置项 | 当前版本 / 状态 |
| :--- | :--- |
| Gradle Wrapper | `8.13`（保留 `gradlew`、`gradlew.bat`、`gradle/wrapper/`） |
| Android Gradle Plugin | `8.13.2` |
| `compileSdk` / `targetSdk` | `35` / `35` |
| `minSdk` | `29` |
| Java / Kotlin 目标版本 | `17` |
| 应用包名 | `com.pico.calcvault`（唯一 `:app` 模块） |
| 3D 分层图标 & SDF | `icon_3d_layer_{0,1}.png`、`icon_3d_sdf_{0,1}.png`、`drawables_3d.xml`、`ic_spatial_launcher.png` |
| 签名配置 | 默认无内置密钥，支持云端平台签名；本地可通过未跟踪的 `keystore.properties` 启用自定义 Release 签名 |
| 依赖仓库 | 仅使用公共 HTTPS 仓库（`google()`、`mavenCentral()`、`gradlePluginPortal()`、`jitpack.io`） |

## 从源码构建

1. 设置 JDK 17 与 Android SDK（`local.properties` 或 `ANDROID_HOME`）。
2. （可选）如需本地自定义签名 Release APK，在根目录创建 `keystore.properties`：
   ```properties
   storeFile=release.jks
   storePassword=<你的密码>
   keyAlias=<你的别名>
   keyPassword=<你的密钥密码>
   ```
   未提供 `keystore.properties` 时，`:app:assembleRelease` 仍可正常构建未签名包（兼容 VibeLab 云端平台签名）。
3. 执行测试与构建：
   ```powershell
   $env:JAVA_HOME = "<你的 JDK 17 路径>"
   .\gradlew.bat testDebugUnitTest assembleRelease
   ```
   构建产物位于 `app/build/outputs/apk/release/`。

## 开源协议

基于 [MIT License](LICENSE) 开源。
