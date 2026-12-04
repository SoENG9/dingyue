# 订阅管家 · Dingyue

一个安静的订阅记录本：把会员、订阅服务记成一张张卡片，打开就知道谁在扣钱、什么时候到期。

**完全离线，无需账号，数据只存在本机。** 金额一律 ¥ 人民币。

![v42 预览](docs/screenshots/预览-v42-把美元去除整体回到v40.png)

## 功能

- 卡片式管理：已订阅 / 想订两种状态，178 个内置品牌图标，也可自建
- 到期提醒：到期当天上午 10:00 系统通知栏提醒（需授予通知权限）
- 月付 / 年付自动换算，顶部实时显示每月与一年合计
- 浅色暖纸白 / 深色墨黑金线双主题，跟随系统深浅色
- 界面语言自动跟随系统：zh* → 中文，其他 → English
- 离线可用，localStorage 本地存储，卸载即清除全部数据

## 仓库结构

```
app/
  build.sh                     # 一键构建脚本（无 Gradle / Android Studio）
  AndroidManifest.xml
  make_icons.py                # 生成 launcher / 通知图标
  src/com/dingyue/app/
    MainActivity.java          # WebView 壳：通知/主题/语言/insets 桥接
  assets/index.html            # 主程序（单文件 HTML，零依赖）
  res/                         # 图标与字符串资源
docs/
  screenshots/                 # 预览图
  使用说明.txt                 # v42 原始交付说明
```

## 构建

需要 Android SDK（含 build-tools 35.0.0、platform android-35）、JDK、Python 3、zip。

```bash
ANDROID_SDK=/path/to/android-sdk ./app/build.sh
```

产物在 `app/out/signed.apk`（脚本另复制到 `app/订阅管家-v42.apk`）。

**关于签名（重要）**

开源版本**不包含你的发布签名证书**。脚本默认在 `app/out/debug.jks` 生成一枚临时
debug 证书，仅用于本地开发与验证，**无法覆盖升级你以后用正式证书签名的版本**。
包名 `com.dingyue.app` 目前未在 Play 上架，建议先用自己的开发者账号创建应用占位，
避免他人抢先占用同名包名。
如需使用自己的证书：

```bash
KEYSTORE_PATH=/path/to/your.jks \
KEYSTORE_PASS=<store password> \
KEYSTORE_ALIAS=<alias> \
KEY_PASS=<key password> \
ANDROID_SDK=/path/to/android-sdk ./app/build.sh
```

请勿把任何 `.jks` / `.keystore` 提交进仓库（`.gitignore` 已排除）。

### 浏览器直接打开

`app/assets/index.html` 是零依赖单文件，直接用浏览器打开即可使用全部功能
（通知提醒仅在 APK 内可用）。

## 隐私

- 不联网、不上传、无账号、无广告、无追踪；应用内 0 个外部请求
- `INTERNET` 权限仅为 WebView 组件兼容声明，实际不发起网络访问
- `POST_NOTIFICATIONS` 用于到期当天提醒；`VIBRATE` 用于通知震动
- `allowBackup=false`，数据不进系统备份通道
- 详见 [PRIVACY.md](PRIVACY.md)

## 商标声明

应用内置的服务商标归各自所有者，仅用于标识用户订阅的服务，不构成 endorsement。
详见 [NOTICE.md](NOTICE.md)。

## 许可

[Apache License 2.0](LICENSE) © 2026 Dingyue

代码可自由使用、修改、分发（含商用），需保留版权声明、LICENSE 与 NOTICE。
**商标与产品名称不在许可范围内**，fork 不得使用「订阅管家 / Dingyue」对外发布，
详见 [NOTICE.md](NOTICE.md)。如需闭源集成、去除署名或商业支持，可另行联系作者获取商业授权。

---

## English

A quiet subscription ledger. Fully offline, no account, all data stays on your device.

- Card-based management with 178 built-in brand icons
- Due-day notifications (requires notification permission)
- Monthly / yearly totals, light & dark themes
- UI language follows system (zh* → Chinese, otherwise English)
- Single-file HTML app wrapped in a minimal Android WebView shell

Build: `ANDROID_SDK=/path/to/android-sdk ./app/build.sh`
Open `app/assets/index.html` directly in a browser for the full web version.

License: Apache-2.0. Trademarks and product name are not licensed. See [LICENSE](LICENSE), [NOTICE.md](NOTICE.md), [PRIVACY.md](PRIVACY.md).
