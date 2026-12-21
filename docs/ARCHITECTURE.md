# 架构说明

## 目标与非目标

目标：在 Android 上以最低操作门槛导出当前抖音账号的收藏/自定义表情，保留原图与动画，并写入系统相册。

非目标：下载视频、读取聊天记录、导出系统表情/表情商店整包、在服务端集中处理用户 Cookie。

## 分层

| 层 | 职责 | 不负责 |
| --- | --- | --- |
| `ui` | Compose 页面、状态渲染、用户意图转发 | 网络、文件、签名 |
| `domain` | 模型、仓库接口、导出接口 | Android API |
| `data/web` | 单 WebView 会话、注入签名与桥接、JS 异步调用路由 | 业务解析 |
| `data/remote` | 接口调用、响应解析、CDN 下载 | UI 状态 |
| `data/local` | 原图文件与 JSON 索引 | 业务规则 |
| `data/repository` | 同步编排、下载并发、失败降级、本地合并 | 界面 |
| `media` | 格式识别、FFmpeg 转码、MediaStore 写入 | 账号、网络 |
| `di` | 手工依赖装配 | 框架魔法 |

## 状态机

```
Preparing ──页面加载 + 检查登录成功──▶ LoggedIn
    │                                     │
    │ 检查失败 / 未登录                    │ 同步返回登录失效
    ▼                                     ▼
LoggedOut（WebView 可见，登录浮层） ◀──────┘
    │
    │ 再次登录成功
    ▼
LoggedIn（WebView 隐藏但保持 attach）
```

`UiState` 同时保存：同步阶段（`Fetching` / `Downloading(done,total)`）、导出进度、筛选条件、已选 ID、动态图输出格式。

## 同步流程细节

1. `DouyinStickerApi.fetchFavorites()`
   - `DouyinWebSession.ensureHomeReady()` 保证当前页面在 `https://www.douyin.com` 且桥接已注入；
   - 调用 `window.__douyinBridge.fetchFavorites()`；
   - JS 使用 `AbogusLib.signParams(params, { url, userAgent: navigator.userAgent })` 生成 `a_bogus`，在页面上下文发 `fetch(..., { credentials: 'include' })`；
   - 翻页直到 `has_more=false`、`next_cursor` 为 0、重复或超过 100 页保护。
2. `StickerApiParser.parseFavorites()`
   - 优先 `animate_url`，其次 `static_url`；
   - 优先 URL 含 `origin` 的 CDN 地址；
   - 仅接受 `https://`；
   - 以 `id_str` 去重，缺失时使用 URL 的 SHA-256 前缀作为稳定 ID。
3. `StickerRepositoryImpl.sync()`
   - 读取本地旧索引；
   - 4 并发下载：已有同 URL 的有效文件则跳过；
   - 校验文件头；失败时保留旧文件并把失败项记入 `downloadFailures`；
   - 下载完成后原子写 `stickers.json`，清理未引用文件。
4. `StickerExporterImpl.export()`
   - 按文件头（而非扩展名）决定导出策略；
   - GIF/PNG/JPEG 直接写 MediaStore；
   - 静态 WebP 用 `BitmapFactory` 解码为 PNG（保留 alpha）；
   - 动态 WebP 读 VP8X animation flag / `ANIM` chunk，交给 Mobile-FFmpeg 转 MP4 或 GIF；
   - 通过 `IS_PENDING` 原子发布到 `DCIM/抖音表情`。

## 计时/并发

- 下载并发度 4；每张最多 2 次尝试，失败间隔 350ms。
- 单张大小上限 25 MiB。
- WebView JS 调用默认超时 35s；收藏分页接口最多等待 180s；页面就绪等待 45s。
- 页面跳转时清空 pending JS 请求，避免旧回调污染新页面。

## 错误映射

| 来源 | 表现 | 处理 |
| --- | --- | --- |
| JS `login_required` / HTTP 200 `status_code=8` | `LoginRequiredException` | 清空同步状态，显示登录浮层，保留本地缓存 |
| HTTP 403 | `DouyinApiException("risk_control")` | 可读提示，保留本地缓存，允许重试 |
| 签名脚本未加载 | `DouyinApiException("signer_not_loaded")` | 提示刷新网页 |
| 页面跳转/超时 | `WebBridgeException` | 提示重试，允许重新加载网页 |
| CDN 下载失败 | 单条 `DownloadFailure` | 保留旧文件，其他表情继续 |
| 转码失败 | 单条 `ExportFailure` | 其他表情继续，失败项保留勾选 |

## 安全边界

- 不申请外部存储权限；仅使用 MediaStore 写入自己的导出文件。
- `allowBackup=false`，避免登录 Cookie 进入云备份。
- WebView 仅允许 douyin.com / bytedance.com / snssdk.com 在主窗口加载；其他 http(s) 链接交给系统浏览器；`file://`、`javascript:` 等 scheme 不拦截执行，但也不授予页面额外权限。
- `JavascriptInterface` 只暴露一个 `resolve(requestId, payload)` 方法，不暴露 Cookie、文件或任意执行入口。
- Release 构建会保留桥接方法的 ProGuard 规则。
