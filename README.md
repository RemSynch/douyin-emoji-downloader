# 抖表情收藏

[![Android CI](https://github.com/RemSynch/douyin-emoji-downloader/actions/workflows/android.yml/badge.svg)](https://github.com/RemSynch/douyin-emoji-downloader/actions/workflows/android.yml)
[![License](https://img.shields.io/badge/license-GPL--3.0--or--later-blue)](LICENSE)

在 Android 手机上备份自己的抖音收藏表情。登录抖音网页版后，可以筛选动图、长按滑选多张表情，再把它们保存到系统相册。无需 Root、Shizuku 或电脑抓包。

[下载版本](https://github.com/RemSynch/douyin-emoji-downloader/releases) · [构建与发版](docs/RELEASE.md) · [报告问题](https://github.com/RemSynch/douyin-emoji-downloader/issues)

## 安装与使用

支持 Android 10 及以上的 ARM 设备。前往 Releases，展开对应版本的 **Assets**，选择一个 APK。

| 文件名后缀 | 适用设备 |
| --- | --- |
| `arm64-v8a.apk` | 大多数近年的 Android 手机，优先选这个 |
| `armeabi-v7a.apk` | 仅支持 32 位应用的 ARM 设备 |

如果 Releases 还没有安装包，可以按下文从源码构建。调试版与正式版通常使用不同的签名。遇到签名冲突时，先把需要保留的表情导出到相册，再卸载旧版。卸载会清除应用内的缓存、记录和登录状态。

1. 打开应用，在内置网页中登录抖音。首次同步会读取账号的收藏和自定义表情。
2. 在「全部」「动态」「静态」中选择范围。点选单张，或长按后滑动多选。
3. 点「保存到相册」。文件写入 `DCIM/抖音表情/`，可在历史记录中查看保存结果和体积。

### 同步规则

首页刷新默认执行增量同步。账号、列表版本、总数和首页都匹配，且本地文件检查正常时，只请求第一页。列表有变化或版本信息缺失时，程序会继续翻页核对，复用已有原图，仅下载新增或需要更新的文件。

在「设置 → 全量同步」可以主动核对所有分页。距上次成功校准满 7 天后，下次同步会自动全量核对。应用不会在后台定时登录。表情范围取决于抖音网页版接口，通常不包括系统表情和未收藏的聊天表情。

### 导出格式

| 原图 | 保存结果 |
| --- | --- |
| 静态 WebP | 透明 PNG |
| 动态 WebP | 循环 GIF 或 MP4，可在设置中切换 |
| GIF | 默认按体积目标优化，关闭压缩后原样保存 |
| JPEG、PNG | 原样保存 |

GIF 默认目标为 975 KB（998,400 字节）。应用保持原始宽高，优先保留帧数，结合 Gifsicle 和调色板优化。仍超标时会抽帧，复杂动图可能出现卡顿或色带。无法达标时保存最小可用结果并提示。网格显示的是下载原图的体积，与转码结果可能不同。

## 账号与隐私

登录在应用内的 Android WebView 中完成。同步请求发送给抖音，原图从其资源服务器下载。登录会话、表情缓存和导出记录保存在本机。可在设置中清除缓存或退出并切换账号，已导出到相册的文件不受影响。

本项目与抖音官方无关联，依赖非公开网页接口，可能因接口调整而失效。请只处理有权使用的内容。提交问题时请附上应用版本、Android 版本和复现步骤，隐去账号、Cookie、带签名的链接及私人表情。

## 从源码构建

需要 JDK 17、Android SDK Platform 35 和 Build Tools 35.0.0。使用仓库附带的 Gradle Wrapper，配置 `ANDROID_HOME` 或在本地 `local.properties` 中设置 `sdk.dir`。

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

Windows 下使用 `.\gradlew.bat`。两个架构的调试包位于 `app/build/outputs/apk/debug/`。Windows 也可以运行 `.\build-apk.ps1 -Version 1.0.28` 将调试包输出到 `dist/`。该脚本不会创建 GitHub Release。

网页脚本已经随源码提供。修改脚本后，使用 Node.js 22 运行以下检查。

```bash
cd tools/signer
npm ci --include=dev
npm run build
npm test
node ../test-pagination.cjs
```

日常推送和拉取请求只运行 CI。维护者可通过 [Android Release](https://github.com/RemSynch/douyin-emoji-downloader/actions/workflows/release.yml) 手动指定版本并生成签名发布草稿。详见[发版指南](docs/RELEASE.md)。

## 许可证

项目自有代码采用 [GNU GPL v3 或更新版本](LICENSE)（`GPL-3.0-or-later`）。第三方代码、库和工具保留各自的许可，详见[第三方声明](THIRD_PARTY_NOTICES.md)。该许可不涵盖用户下载的表情、抖音商标或其他第三方内容。
