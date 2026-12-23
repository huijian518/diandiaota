# 点掉它（DianDiaoTa）

一款**免费、开源、无广告、不联网也可用**的安卓开屏广告自动点击小工具。

打开 App 时，很多应用会先弹 3～5 秒开屏广告。点掉它会自动识别屏幕上的「跳过 / 关闭」，替你点一下，直接进入正题。

- 包名：`com.self.skipper`
- 支持：Android 5.0（API 21）及以上
- 原理：系统无障碍服务（AccessibilityService）读取当前界面控件，找到「跳过」按钮并模拟点击
- 不 root，不用 ADB，不刷机，不破解任何应用，不修改任何应用的数据
- 全部数据（跳过次数、统计）只保存在手机本地，不上传任何服务器

## 安装

1. 到本仓库 Releases 或 `release/` 目录下载最新 APK（`release/diandiaota_vX.Y.apk.b64` 为 base64 文本，解码后即 APK；App 内「检查更新」会自动处理）。
2. 安装后按 App 内四步引导设置：开启无障碍服务 → 省电策略设为无限制 → 允许自启动 → 后台加锁。
3. 在应用内点「检查更新」，有新版本会自动下载并调起安装（最后一步「安装」需手动点确认，这是安卓系统限制）。

## 保护自己，不乱点

- 文字匹配只认**短标签**（10 字以内），不会把聊天正文里的「跳过」当成按钮
- 豆包等聊天类应用整包不动作；所有输入法应用一律不动作
- 可点击区域超过屏幕 1/4 的容器不点，避免误触全屏广告
- 锁屏后停止轮询，省电

## 目录结构

```
app/src/main/java/com/self/skipper/
  MainActivity.java     主界面：状态、统计、四步引导、导出日志、检查更新
  SkipAdService.java    无障碍服务：界面监听、轮询、防抖、统计
  RuleEngine.java       规则引擎：短标签 / 正则 / 视图 ID 匹配
  LogStore.java         本地统计与日志导出
  ShareProvider.java    本地 content:// 文件分享
  UpdateChecker.java    检查更新：读取 latest.json，下载并校验 APK
app/src/main/assets/default_rules.json   默认规则
release/               各版本 APK 的 base64 文本（供 App 内更新下载）
latest.json            最新版本清单（versionCode / versionName / notes / file / sha256）
```

图标为 PNG 位图，已打包进 APK；源文件见 `art/` 图片。

## 构建

需要 JDK 17、Android SDK（platform 33、build-tools 33.0.2）、Gradle 8.x：

```bash
./gradlew :app:assembleDebug
```

## 更新机制

`latest.json` 放在仓库根目录，格式：

```json
{
  "versionCode": 17,
  "versionName": "2.6",
  "notes": "更新说明",
  "file": "release/diandiaota_v2.6.apk.b64",
  "sha256": "APK 的 SHA-256"
}
```

App 端依次尝试 jsDelivr CDN → raw.githubusercontent.com → fastly.jsdelivr.net 三个地址，下载后解码并校验 SHA-256，再调起系统安装器。

## 声明

- 本项目为原创实现，未使用任何第三方代码库或组件，技术思路仅作学习交流。
- 不针对任何特定 App，不绕过任何付费/会员/DRM 机制，仅代替手指点一下屏幕上本来就能点的「跳过」。
- 请勿用于商业用途或二次打包收费。

## 许可证

MIT License，见 [LICENSE](LICENSE)。
