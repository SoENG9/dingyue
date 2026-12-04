# 隐私政策 / Privacy policy

## 中文

订阅管家是一个**完全离线**的本地应用。

- **不收集任何数据**：没有账号、没有服务器、没有统计、没有广告、没有追踪。
- **数据只存在你的设备**：所有订阅记录保存在 WebView 的 localStorage 中，不上传、不联网。
- **卸载即清除**：卸载应用或清除应用数据会删除全部记录，请自行保留重要截图。
- **权限说明**：
  - `INTERNET`：仅为 WebView 组件兼容声明，应用内 0 个外部请求，不会发起真实网络访问。
  - `POST_NOTIFICATIONS`（Android 13+）：用于到期当天上午 10:00 的通知栏提醒；不授权也可使用全部其他功能。到期提醒仅在打开应用时触发，无后台推送。
  - `VIBRATE`：通知默认震动。
- **不进系统备份**：`allowBackup=false`，本地数据不通过系统备份通道流转。
- **第三方商标**：内置品牌图标归各自所有者，仅用于标识订阅服务。

联系方式：请通过本仓库 GitHub Issues 提出隐私相关问题。

## English

Dingyue is a fully offline local app.

- **No data collected**: no account, no server, no analytics, no ads, no tracking.
- **All data stays on your device**: subscription records live in WebView localStorage; nothing is uploaded.
- **Uninstall removes everything**: keep screenshots of important records.
- **Permissions**: `INTERNET` is declared only for WebView compatibility (zero outbound requests);
  `POST_NOTIFICATIONS` (Android 13+) is used for due-day reminders and is optional;
  `VIBRATE` is for notification vibration.
- **No system backup**: `allowBackup=false`.
- **Third-party trademarks** belong to their respective owners and are used only to identify services.

Privacy questions: please open a GitHub Issue in this repository.
