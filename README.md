# 侧键设置（SideKeySettings）

面向 OPPO / 一加 ColorOS 的侧键自定义工具。仅使用 **Shizuku + 无障碍服务**，不包含 Root、LSPosed。

> **维护状态**
>
> 本项目是个人自用工具的开源存档，当前版本 **1.1.8** 为最后一个计划版本。
>
> 作者后续不再保证功能更新、问题修复，也不保证兼容未来的 ColorOS、Android 或 Shizuku 版本。Issue 和 Pull Request 可能不会及时查看或回复。
>
> 源码和 APK 按“现状”提供，欢迎 Fork 后自行修改和维护。

## 截图

| 侧键主页 | 选择动作 | 其它 |
| --- | --- | --- |
| ![侧键主页](docs/screenshots/screen1.jpg) | ![选择动作](docs/screenshots/screen2.jpg) | ![其它](docs/screenshots/screen3.jpg) |

| 黑名单与高级设置 | 权限设置 |
| --- | --- |
| ![黑名单与高级设置](docs/screenshots/screen4.jpg) | ![权限设置](docs/screenshots/screen5.jpg) |

## 功能

- OPPO / 一加侧键：单击、双击、三击、长按
- 每个手势独立配置：
  - 选择动作
  - 锁屏 / 熄屏时是否执行
  - 触感反馈开关
- 手风琴式展开，同一时间只展开一个手势
- 长按阈值可调：200–1500 ms，默认 500 ms；在「长按」手势展开面板中设置
- 长按支持「松手触发」：关闭时达到阈值立即触发（默认），开启后松手才执行
- 双击 / 三击判定窗口可调：150–600 ms，默认 300 ms
- 高级设置支持全局震动强度：弱 / 中 / 强（默认强）
- 黑名单：选中应用在前台时不触发侧键（支持选择系统应用）
- 动作：
  - 常用：无动作、打开应用、预设跳转（微信扫一扫、微信付款码、支付宝扫一扫、支付宝付款码、支付宝乘车码、支付宝扫一扫（shizuku）、支付宝付款码（shizuku））
  - 媒体与声音：媒体控制（播放/暂停、上一首、下一首）、铃声循环（自定义响铃/振动/静音顺序）
  - 系统：电源菜单、免打扰（开启/关闭/循环）、NFC（开启/关闭/切换）、截图、通知栏、控制中心、回到桌面、锁屏、打开相机、手电筒
  - 应用快捷方式：静态快捷方式、动态快捷方式、固定快捷方式（通过 Shizuku 读取其他应用；无 Shizuku 权限时回退读取静态快捷方式；列表支持逐项“测试”运行）
  - 高级：小布相关（ColorOS）、Shizuku 命令、打开深度链接
- 小布相关（ColorOS）：
  - 唤醒小布：Shizuku 执行 `am start -n com.heytap.speechassist/.business.lockscreen.FloatSpeechActivity`
  - 小布记屏：无障碍模拟三指上滑
  - 小布识屏：无障碍模拟双指长按状态栏下方；需在小布识屏设置中打开“双指触发”
- 控制中心「侧键监听」磁贴：切换总开关
- 权限页：Shizuku、无障碍、通知、电池优化、勿扰、自启动
- 前台服务、开机自启开关、电池优化引导、无障碍保活
- 可隐藏最近任务中的后台卡片
- 按键日志记录/导出，支持 20 秒全量 logcat 抓取
  - 日志目录：应用私有目录 `files/logs/ai_key_log.txt`
  - 关闭日志开关时不会创建日志文件或目录
- 自适应日/夜图标

## 使用前准备

1. 安装并启动 Shizuku（官方版或分支变体均可，需要 Shizuku 13 或更高版本）。应用按 Binder 识别，不强制官方包名。
2. 在系统设置中开启本应用的无障碍服务。
3. 在权限页中授予通知权限；建议忽略电池优化，并在 ColorOS 中允许自启动。
4. 在系统设置中将侧键设为「无操作」，避免同时唤起系统助手。
5. 如果需要在开机后自动启动，请先允许 ColorOS 自启动，再打开权限页中的「自启动」开关。
6. 回到应用打开「侧键监听」，按侧键确认「侧键监测」能显示手势。

## 铃声与勿扰

- 铃声音量模式通过 Shizuku 执行：
  - 响铃：`cmd audio set-ringer-mode NORMAL`
  - 振动：`cmd audio set-ringer-mode VIBRATE`
  - 静音：`cmd audio set-ringer-mode SILENT`
- 支持配置铃声循环序列（例如：响铃→静音、响铃→振动→静音，或自定义顺序）。
- 开启「静音时同时开启免打扰」后，静音动作会额外将系统勿扰设为优先模式；关闭后只执行静音命令。

## 抓取按键日志

1. 在「其它」页的「诊断」卡片打开「记录按键日志」。
2. 按几次侧键（单击、双击、三击、长按各一次）。
3. 点击「导出按键日志」，把生成的文本文件发回即可用于适配 ColorOS 的日志格式。
4. 如果已知日志标签抓不到侧键，可以点击「抓取 20 秒全部日志」，期间按几次侧键后再导出。

## 构建

环境要求：JDK 17、Android SDK Platform 36、Android Build Tools 36。

```bash
export ANDROID_HOME=/path/to/android-sdk
./gradlew :app:assembleRelease
```

- 发布 APK 默认使用 `keystore.properties` 中的证书签名。
- 开源仓库不包含签名密钥；没有 `keystore.properties` 时会自动回退到 debug 签名。
- 如需使用自己的签名，在项目根目录创建 `keystore.properties`：

```properties
storeFile=your-release.jks
storePassword=******
keyAlias=your-alias
keyPassword=******
```

## 权限说明

- **Shizuku**：读取侧键日志、执行铃声命令、Shizuku 命令、唤醒小布、控制 NFC、读取并启动其他应用快捷方式等。
- **无障碍服务**：识别侧键、执行全局动作/截图/锁屏、模拟三指上滑与双指长按、保活。
- **通知权限**：显示前台服务通知。
- **电池优化 / 自启动**：保持侧键监听服务运行。
- **勿扰权限**：静音时同时开启免打扰（可选），以及免打扰动作（开启/关闭/循环）。
- **QUERY_ALL_PACKAGES**：应用选择器与黑名单选择应用。

## 已知限制

- 需要 Android 13（API 33）及以上。
- 侧键识别依赖 ColorOS 的按键事件格式；不同机型/系统版本可能需要在「诊断」中抓取日志后调整适配。
- 小布相关手势通过无障碍 `dispatchGesture` 注入，系统是否接受取决于 ColorOS 版本，需要真机测试。
- NFC 控制通过 Shizuku UserService 在 shell 身份下反射调用系统 `INfcAdapter`，需要 Shizuku 授权；不同 ROM 的 NFC 接口差异可能导致调用失败，应用会返回具体错误。
- 其他应用的动态/固定快捷方式需要 Shizuku 权限才能读取和启动；无 Shizuku 权限时只能尽力读取 manifest 中的静态快捷方式。
- 本版本 targetSdk 36。在 Android 15 及以上系统中，返回桌面时由系统默认提供预测式返回动画，应用未额外实现或修改该动画。
- 不同启动器对自适应图标的缓存/裁切可能略有差异。
- 本项目未在全部 ColorOS 机型上验证。

## 免责声明

本项目为非官方项目，与 OPPO、一加、小布助手及 Shizuku 官方无关。

应用使用 Shizuku、无障碍服务、勿扰权限和系统命令，请自行评估使用风险。因使用本工具造成的任何问题，作者不承担责任。

## License

[MIT](LICENSE)
