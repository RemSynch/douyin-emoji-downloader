# 抖表情收藏 · Douyin Emoji Downloader

一个**不需要 root、不需要电脑抓包、不需要 Shizuku** 的 Android 应用：登录抖音网页版后，把当前账号收藏/自定义的表情包同步到本地，勾选后保存到系统相册。静态 WebP 转透明 PNG，动态 WebP 转 GIF 或 MP4，GIF 可按目标体积压缩。

> 当前仓库提供完整可编译的 Android 工程、单元测试、CI 和 debug APK 构建产物路径。WebView 登录和相册写入依赖真机系统能力，真机测试清单见下文。

---

## 功能

- 应用内 WebView 打开抖音网页版，账号 Cookie 只保存在本机 WebView 中。
- 通过抖音网页版收藏表情接口同步当前账号的收藏/自定义表情，逐页显示、后台翻页、去重、并发下载原图。同步期间可以选择和导出已加载的表情。
- 网格预览，支持全部 / 动态 / 静态筛选、全选 / 取消全选、单张勾选。
- 长按表情后向任意方向拖动可连续选择；从已选表情开始拖动可连续取消，靠近边缘时自动滚动。
- 同步与保存记录可查看本地原图、相册保存路径和体积，支持只看压缩记录；更新前的保存记录无法补录，已同步原图从现有索引补录。
- 导出到系统相册 `DCIM/抖音表情`：
  - PNG、JPEG 原样保存；GIF 默认在超过目标体积时尝试压缩。
  - 静态 WebP：解码为带透明通道的 PNG。
  - 动态 WebP：默认转为循环 GIF，可在设置切换为 MP4。
- GIF 自动压缩默认开启，目标 975 KB（1 KB = 1024 字节），可以关闭或在设置中调整；压缩会保持原始宽高，优先保留完整帧序列，结合 Gifsicle 1.100 和多档调色板压缩。WebP 每次尝试都从解码后的 PNG 帧编码。仍超标时按体积抽帧并保留首尾时间点，可能出现色带和卡顿，无法达标时保存最小结果并提示。列表显示的是原图体积，导出体积可能不同。
- 导出按设备资源使用 1–3 路并发，点击进度旁的“详情”可查看正在处理的表情、步骤和耗时。原始 GIF 小于目标时直接保存；动态 WebP 必须先转换成 GIF，再根据 GIF 的实际大小决定是否压缩。
- 首页刷新默认增量同步。账号、列表版本、总数和首页匹配且本地文件大小正常时，只读取首页。列表变化或版本不可用时核对所有分页，按 ID 和资源哈希复用原图，核对完成后移除已取消收藏的索引。
- 设置中可手动「全量同步」。首次使用、升级后首次同步和距上次成功校准满 7 天后的下一次同步会完整核对所有分页，不会强制重新下载已有原图。同步中断或下载失败会在下次重试。
- 设置页还支持切换导出格式、清除本地缓存、退出登录并切换账号。
- 无账号密码、Cookie 上传，所有请求和文件处理都在本机完成。

---

## 快速开始

### 使用（给朋友）

1. 安装与设备架构相符的 APK（`app/build/outputs/apk/debug/`，或从 GitHub Actions 的 Artifacts 下载）。大多数现代手机使用 `arm64-v8a`；32 位 ARM 设备使用 `armeabi-v7a`。
2. 打开应用，在内置网页中登录抖音（手机号验证码 / 密码）。
3. 登录成功后自动进入「我的收藏表情」，点「同步收藏表情」。
4. 勾选表情，点「保存到相册」；到系统相册的「抖音表情」相册查看。

> 只同步抖音网页版表情面板里的**收藏 / 自定义表情**。系统黄脸表情、表情商店整套资源、聊天里未收藏的表情不在该接口范围内。

### 构建（开发者）

环境要求：JDK 17、Android SDK Platform 35 / Build-Tools 35.0.0。

```bash
export ANDROID_HOME=/path/to/android-sdk
./gradlew testDebugUnitTest lintDebug assembleDebug
# 产物：app/build/outputs/apk/debug/app-arm64-v8a-debug.apk
#       app/build/outputs/apk/debug/app-armeabi-v7a-debug.apk
```

未提交 `local.properties`，本地开发请通过 `ANDROID_HOME` 或自行创建 `local.properties`。

### Windows 一键打包

双击项目根目录的 `build-apk.bat`，自动构建 Debug APK。也可以在 PowerShell 中执行：

```powershell
# 默认将上一次成功打包的补丁版本加一
powershell -NoProfile -ExecutionPolicy Bypass -File .\build-apk.ps1

# 指定版本，格式为主版本.次版本.补丁版本
powershell -NoProfile -ExecutionPolicy Bypass -File .\build-apk.ps1 -Version 1.2.3
```

每次构建输出 `arm64-v8a` 和 `armeabi-v7a` 两个独立 APK 到 `dist`，文件名包含架构、版本和 Android versionCode，不生成混合架构包。两个 APK 的版本号相同；可使用 `adb shell getprop ro.product.cpu.abilist` 查看设备支持的架构。首次从项目默认版本 `1.0.0` 开始递增；每次成功打包都会递增 versionCode，手动指定版本后下次从该版本继续递增。版本记录保存在本机的 `.apk-version.json`，不提交到 Git；更换或删除这份记录会重置计数。构建失败不会更新记录。脚本使用 JDK 17 和 Android SDK，优先使用 `D:\000_env\android-build` 下的 Gradle 8.9，否则使用项目 Gradle Wrapper。APK 使用调试签名，正式发布需要另行配置签名。

---

## 技术方案

### 为什么用 WebView + 页面内 fetch

抖音收藏表情接口是一个需要登录 Cookie、`a_bogus` 签名和浏览器 TLS 指纹的 Web 内部接口：

```
GET https://www.douyin.com/aweme/v1/web/im/resource/list/aggregation
  ?device_platform=webapp&aid=1128&channel=channel_pc_web
  &scenes=CUSTOM_STICKER_PAGE&custom_cursor=0&custom_page_size=100
  &...&a_bogus=<ABogus 签名>
```

- 登录校验：`GET /aweme/v1/web/user/profile/self/`。
- 响应：`custom_sticker_page_list.resources[].stickers[]`，每个表情含 `animate_url` / `static_url`（`url_list`），优先取含 `origin` 的地址；分页字段 `has_more`、`next_cursor`。
- 签名：`a_bogus` 由 [abogus](https://github.com/sobird/abogus)（MIT，npm `abogus@2.1.1`）生成，打包为 `app/src/main/assets/web/abogus.js`。
- 认证与网络：在 WebView 的真实 douyin.com 页面上下文中执行 `fetch`，自动携带 HttpOnly Cookie，使用 WebView 的 Chromium TLS 栈；Kotlin 侧只通过 `JavascriptInterface` 接收 JSON 结果，不接触 Cookie。

```
用户登录 WebView（真实抖音页面）
        │
        ▼
onPageFinished → 注入 abogus.js + douyin_bridge.js
        │
        ▼
AppViewModel 调用 AuthRepository → checkLogin()
        │
        ├─ 未登录 → 登录浮层
        └─ 已登录 → 首页
                      │
                      ▼
           DouyinStickerApi.fetchFavorites()
           (WebView 内签名 + 分页 fetch)
                      │
                      ▼
           StickerApiParser → RemoteSticker 列表
                      │
                      ▼
           StickerRepositoryImpl
           ├─ 并发下载原图（OkHttp，4 并发，去重）
           ├─ 校验文件头（WebP/GIF/PNG/JPEG）
           ├─ 写入 content-addressed 本地文件
           └─ 原子更新 stickers.json 索引
                      │
                      ▼
           Compose 网格预览 → 勾选
                      │
                      ▼
           StickerExporterImpl
           ├─ PNG/JPEG 原样，GIF 可压缩
           ├─ 静态 WebP → PNG（BitmapFactory）
           └─ 动态 WebP → MP4/GIF（Mobile-FFmpeg，GIF 可使用 Gifsicle 优化）
                      │
                      ▼
           MediaStore → DCIM/抖音表情
```

### 工程结构

```
app/src/main/java/com/remsynch/douyinemoji/
├─ MainActivity.kt                 # 入口，创建 Activity 级依赖图与 ViewModel
├─ di/AppContainer.kt              # 手工 DI（无框架、作用域清晰）
├─ core/
│  ├─ error/AppException.kt        # 业务异常与用户可读错误
│  └─ util/ThrowableMessages.kt
├─ data/
│  ├─ web/DouyinWebSession.kt      # 单一 WebView 会话、桥接注入、JS 调用
│  ├─ web/DouyinJsBridge.kt        # JavascriptInterface
│  ├─ remote/DouyinStickerApi.kt   # 登录校验 / 收藏列表
│  ├─ remote/StickerApiParser.kt   # 响应解析、origin 优先、去重
│  ├─ remote/StickerDownloader.kt  # OkHttp 下载、大小限制、重试
│  ├─ remote/model/DouyinDtos.kt
│  ├─ local/StickerStore.kt        # 原图 + stickers.json 原子索引
│  ├─ repository/…                 # AuthRepository / StickerRepository 实现
│  └─ preferences/AppPreferences.kt
├─ domain/
│  ├─ model/Sticker.kt             # 领域模型与筛选/输出格式枚举
│  ├─ model/SyncModels.kt
│  └─ repository/Repositories.kt
├─ media/
│  ├─ StickerFormat.kt             # 格式识别与 WebP 动画检查
│  ├─ FfmpegCommandBuilder.kt      # 纯函数命令构造（可单测）
│  ├─ AnimatedStickerConverter.kt  # Mobile-FFmpeg 执行封装
│  ├─ MediaStoreExporter.kt        # DCIM/抖音表情 写入
│  └─ StickerExporterImpl.kt       # 导出编排
└─ ui/
   ├─ App.kt                       # 根布局、WebView 常驻、Snackbar
   ├─ AppUiState.kt / AppViewModel.kt
   ├─ theme/                       # Material3 品牌配色
   ├─ login/LoginOverlay.kt
   └─ home/HomeScreen.kt, StickerGrid.kt, SettingsSheet.kt
```

设计要点：

- **WebView 常驻但可隐藏**：页面加载后保持 attach，首页状态下缩为 1dp 且不可见，API 调用继续在页面上下文执行；销毁只在 Activity finishing 时发生。
- **桥接结果路由**：每次 JS 调用带 UUID，通过 `JavascriptInterface.resolve(id, payload)` 回到对应的 `CompletableDeferred`，带超时与页面跳转失败清理，避免 JS 回调串台。
- **Content-addressed 本地存储**：文件名由 `sticker id` 的 SHA-256 决定；索引和同步版本一起原子替换。
- **失败隔离**：单个表情下载失败不影响其他表情，旧版本文件会保留；导出时单个失败不阻塞批量任务，失败项保留勾选。
- **可测试核心**：解析器、格式检测、FFmpeg 命令构造都是纯 JVM 代码，有单元测试。

更多细节见 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)。

---

## 签名器资源更新

`app/src/main/assets/web/abogus.js` 是 `abogus@2.1.1` 的浏览器 IIFE 打包，已提交进仓库。升级时：

```bash
cd tools/signer
npm ci --include=dev
npm run build
npm test
```

构建脚本会把 npm 包中唯一一处 Node `Buffer.from` 调用替换为浏览器 `TextEncoder`，再打包成 `AbogusLib` 全局对象。`ABOGUS_LICENSE.txt` 随资源保留。

`douyin_bridge.js` 是手写的页面桥接脚本，负责：

- `checkLogin()`：带签名请求 `profile/self`，返回登录状态。
- `fetchFavorites()`：从 `custom_cursor=0` 开始翻页，最多 100 页，返回原始 `custom_sticker_page_list` 页面数组。
- 统一错误结构 `{ ok: false, error, httpStatus?, statusCode?, statusMessage? }`。

---

## API 兼容性与验证

接口来自抖音网页版内部实现，不是官方开放平台 API，可能随版本更新变化。当前实现基于 2026-12 公开逆向实现与本地匿名探测（匿名请求 `resource/list/aggregation` 返回 200 + `status_code=8 用户未登录`，说明签名与请求路径有效）。

真机验收清单：

- [ ] 首次启动：WebView 正常加载抖音网页版，可输入手机号验证码/密码登录。
- [ ] 登录后：自动进入首页，标题显示账号表情数量。
- [ ] 同步：翻页读取全部收藏，网格显示缩略图，动态 WebP 在网格里可预览动画（Coil GifDecoder）。
- [ ] 导出：静态 WebP → PNG 保留透明；动态 WebP → MP4 可播放 / GIF 可循环；关闭压缩后 GIF 原样保存，PNG/JPEG 原样保存。
- [ ] 相册：文件出现在系统相册「抖音表情」中。
- [ ] 权限：不申请存储权限，使用 MediaStore 分区存储（minSdk 29）。
- [ ] 异常：未登录/登录过期/403/网络断开/接口返回异常时有可读提示。
- [ ] 切换账号：清除 Cookie 和本地缓存后返回登录页。
- [ ] 不同厂商 ROM（小米/华为/OPPO/vivo）各验证一次 WebView 登录与 MediaStore 写入。

**已知限制**

- 只支持抖音收藏 / 自定义表情（`scenes=CUSTOM_STICKER_PAGE`）；系统表情、未收藏的聊天表情需要其他接口，当前未实现。
- 需要账号登录网页版；扫码/验证码流程由抖音页面决定，应用只承载 WebView。
- 动态 WebP 转 GIF/MP4 依赖移动端 FFmpeg（当前使用 `com.bihe0832.android:lib-ffmpeg-mobile-aaf:6.9.0`，内含 Mobile-FFmpeg 4.4 与原生 WebP/GIF/palettegen 支持）。转码耗时随表情数量和长度增加。
- 仅打包 `arm64-v8a` 与 `armeabi-v7a`；不支持 x86 模拟器运行原生转码。
- 当前仓库的构建验证基于 Linux 无真机环境：`testDebugUnitTest`、`lintDebug`、`assembleDebug` 通过（lint 版本更新类 warning 未作为错误）。真机行为需按上面清单验收。

---

## CI

`.github/workflows/android.yml` 在 push / PR 时执行：

1. 校验签名器资源可重建（`npm ci && npm run build && npm test`，检查 `abogus.js` 无 diff）；
2. `./gradlew testDebugUnitTest lintDebug assembleDebug`；
3. 上传 debug APK 为 Actions artifact。

---

## 第三方组件

详见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。

- [abogus](https://github.com/sobird/abogus) `2.1.1`（MIT）：Web 端 `a_bogus` 签名实现，打包为 WebView 资源。
- [Mobile-FFmpeg](https://github.com/tanersener/mobile-ffmpeg) / `com.bihe0832.android:lib-ffmpeg-mobile-aaf:6.9.0`：FFmpeg 媒体转码，内含 FFmpeg 与相关编码库，实际分发需遵循其各自许可。
- AndroidX / Jetpack Compose / Material3 / Coil / OkHttp / kotlinx.serialization / kotlinx.coroutines。

本项目仅用于导出登录账号自己收藏的表情，不内置任何第三方服务器，不收集用户 Cookie。
