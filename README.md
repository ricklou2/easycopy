# EasyCopy — One-Tap Screen Text Copy

**Languages:** [English](#english) | [简体中文](#简体中文) | [繁體中文](#繁體中文)

---

## English

**EasyCopy** is an Android tool that copies any visible on-screen text in one tap. Tap the persistent notification, and the accessibility service reads all visible text with its coordinates; semi-transparent green blocks overlay each text region, and tapping a block copies that text to the clipboard.

- Package: `com.ricklou.easycopy` · Version 1.15 (versionCode 16)
- Supported systems: Android 8.0 (API 26) through Android 16 (API 36)
- Pure Kotlin/Java implementation, no native (C/C++/JNI) code

### Features

- One-tap capture of all visible screen text with coordinates via the accessibility service.
- A 50%-transparent green block overlays each copyable region with zero coordinate offset.
- Tap a block to copy its text; taps outside the blocks pass through to the underlying app.
- The persistent foreground-service notification triggers capture; up to 999 blocks cover a full screen.
- Privacy: text is processed entirely on-device and copied to the system clipboard. The app does not connect to the network, and does not collect, upload, or store any content.

### Permissions

- Accessibility service (read screen text and coordinates).
- Notification permission (Android 13+) and foreground service (persistent notification).
- Overlay permission (draw the copy blocks).

### Install

```bash
adb install bins/easycopy-universal.apk
```

Then enable the accessibility service and overlay permission, open any app, and tap the EasyCopy notification.

### Build

Requires JDK 17 and the Android SDK (platform 36 / build-tools 36). No signing keystore is bundled:

```bash
./gradlew assembleDebug
```

### Repository layout

```
app/      Android application sources (Kotlin) and resources
bins/     Prebuilt universal APK
docs/     Feature highlight image and icon preview
gradle/   Gradle wrapper
```

### License

Licensed under the MIT License — see [LICENSE](LICENSE). Terms: [DISCLAIMER.md](DISCLAIMER.md). The project is provided for lawful use on your own device and for testing purposes only.

---

## 简体中文

**EasyCopy（复制器）** 是一款屏幕文字一键复制工具。点击常驻通知，无障碍服务会读取当前屏幕全部可见文字及其坐标，用 50% 透明绿色方块覆盖每个文字区域，点击方块即可复制对应内容到剪贴板。

- 包名：`com.ricklou.easycopy` · 版本 1.15（versionCode 16）
- 支持系统：Android 8.0（API 26）～ Android 16（API 36）
- 纯 Kotlin/Java 实现，不含 native（C/C++/JNI）代码

### 功能

- 通过无障碍服务一键读取屏幕全部可见文字及坐标。
- 每个可复制区域由 50% 透明绿色方块覆盖，坐标零偏移。
- 点击方块复制文字；方块外的手势直接穿透到下层应用。
- 常驻前台服务通知触发捕获；方块上限 999，可覆盖整屏。
- 隐私：文字仅在本机处理并复制到系统剪贴板，不联网，不收集、不上传、不存储任何内容。

### 权限

- 无障碍服务（读取屏幕文字与坐标）。
- 通知权限（Android 13+）与前台服务（常驻通知）。
- 悬浮窗权限（绘制复制方块）。

### 安装

```bash
adb install bins/easycopy-universal.apk
```

随后开启无障碍服务与悬浮窗权限，打开任意应用并点击 EasyCopy 通知即可。

### 构建

需 JDK 17 与 Android SDK（platform 36 / build-tools 36），不附带签名密钥：

```bash
./gradlew assembleDebug
```

### 仓库结构

```
app/      安卓应用源码（Kotlin）与资源
bins/     预编译通用 APK
docs/     功能亮点图与图标预览
gradle/   Gradle wrapper
```

### 许可证

采用 MIT 许可证，见 [LICENSE](LICENSE)；使用条款见 [DISCLAIMER.md](DISCLAIMER.md)。本项目仅供在你自己的设备上合法使用及测试。

---

## 繁體中文

**EasyCopy（複製器）** 是一款螢幕文字一鍵複製工具。點擊常駐通知，無障礙服務會讀取目前螢幕全部可見文字及其座標，用 50% 透明綠色區塊覆蓋每個文字區域，點擊區塊即可複製對應內容到剪貼簿。

- 套件名稱：`com.ricklou.easycopy` · 版本 1.15（versionCode 16）
- 支援系統：Android 8.0（API 26）～ Android 16（API 36）
- 純 Kotlin/Java 實作，不含 native（C/C++/JNI）程式碼

### 功能

- 透過無障礙服務一鍵讀取螢幕全部可見文字及座標。
- 每個可複製區域由 50% 透明綠色區塊覆蓋，座標零偏移。
- 點擊區塊複製文字；區塊外的手勢直接穿透到下層應用。
- 常駐前台服務通知觸發擷取；區塊上限 999，可覆蓋整個螢幕。
- 隱私：文字僅在本機處理並複製到系統剪貼簿，不連網，不收集、不上傳、不儲存任何內容。

### 權限

- 無障礙服務（讀取螢幕文字與座標）。
- 通知權限（Android 13+）與前台服務（常駐通知）。
- 懸浮視窗權限（繪製複製區塊）。

### 安裝

```bash
adb install bins/easycopy-universal.apk
```

接著開啟無障礙服務與懸浮視窗權限，開啟任意應用並點擊 EasyCopy 通知即可。

### 建構

需 JDK 17 與 Android SDK（platform 36 / build-tools 36），不附帶簽名密鑰：

```bash
./gradlew assembleDebug
```

### 倉庫結構

```
app/      安卓應用程式原始碼（Kotlin）與資源
bins/     預編譯通用 APK
docs/     功能亮點圖與圖示預覽
gradle/   Gradle wrapper
```

### 授權條款

採用 MIT 授權條款，見 [LICENSE](LICENSE)；使用條款見 [DISCLAIMER.md](DISCLAIMER.md)。本計畫僅供在你自己的裝置上合法使用及測試。

---

## Donate

**English:** If you would like to donate to me:

**简体中文：** 如果你想捐赠支持我：

**繁體中文：** 如果你想捐贈支持我：

- USDT (BEP20): `0xf411865df639a6c39ba628856c4b193a3f7779a0`
- USDT (TRC20): `TCcHxQaE9As3a2nUBPYXXgue4HsPeHot8s`
- USDT (ERC20): `0xf411865df639a6c39ba628856c4b193a3f7779a0`
- HKD (FPS): Bank `930 EPAYLINKS TECHNOLOGY CO., LIMITED`; Account `ricklou2@outlook.com`
