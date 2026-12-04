# 参与贡献

欢迎提 Issue 和 Pull Request。

## 提 Issue

- Bug：说明复现步骤、系统版本、期望行为与实际行为。
- 功能建议：说明使用场景，尽量具体到「我希望打开后能…」。
- 品牌图标：指出需要增删的品牌，并说明用途。

## 提 PR

1. Fork 仓库，从 `main` 建分支。
2. 保持主程序 `assets/index.html` 零依赖单文件的形态，不引入 npm / CDN。
3. 界面文案同步中英双语（英文由页面内 i18n 引擎处理）。
4. 本地构建验证：`ANDROID_SDK=/path/to/android-sdk ./app/build.sh`。
5. 不提交任何 `.jks` / `.keystore` / 构建产物。

## 代码约定

- Java 源码兼容 Java 8，`MainActivity.java` 保持单文件 WebView 壳结构。
- 权限遵循最小化原则：不为非必要功能新增权限。
- 金额一律 ¥ 人民币，不引入币种切换。
