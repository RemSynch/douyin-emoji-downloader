# Third-party notices

## abogus 2.1.1

- 项目：https://github.com/sobird/abogus
- 用途：生成抖音 Web API 的 `a_bogus` 签名。
- 许可：MIT
- 本仓库内文件：
  - `app/src/main/assets/web/abogus.js`（由 `tools/signer/build.mjs` 从 npm 包打包，含对浏览器 `Buffer` 的一处替换）
  - `app/src/main/assets/web/ABOGUS_LICENSE.txt`
  - `tools/signer/package.json`、`tools/signer/package-lock.json`、`tools/signer/build.mjs`

MIT 许可正文随 `app/src/main/assets/web/ABOGUS_LICENSE.txt` 保存。

## FFmpeg / Mobile-FFmpeg

- 依赖坐标：`com.bihe0832.android:lib-ffmpeg-mobile-aaf:6.9.0`
- 包装项目：https://github.com/bihe0832/AndroidAppFactory
- Mobile-FFmpeg：https://github.com/tanersener/mobile-ffmpeg（FFmpeg v4.4 构建）
- FFmpeg：https://ffmpeg.org
- 用途：动态 WebP → MP4 / GIF 转码。
- 当前 ARM64 构建的 libavcodec.so 中包含 `--enable-gpl`、`--enable-version3`、`--enable-libvidstab`、`--enable-libxvid` 和 `--enable-libopenh264`。上述链接只标识上游项目，未验证与预编译 AAR 的源码一一对应。公开分发 APK 前请按[发版指南](docs/RELEASE.md)核对对应源码和许可材料。

## AndroidX / Jetpack Compose / Material

Apache License 2.0。

## Fresco animated-webp / SoLoader

- Fresco animated-webp 3.6.0：https://github.com/facebook/fresco，MIT 许可，用于解码动态 WebP 帧。
- SoLoader NativeLoader 0.11.0：https://github.com/facebook/SoLoader，Apache License 2.0。

## Coil

Apache License 2.0（含 `coil-gif`，用于预览 GIF / 动态 WebP）。

## OkHttp

Apache License 2.0。

## kotlinx.coroutines / kotlinx.serialization

Apache License 2.0。

## 其他

本仓库不包含 Douyin 的官方代码、Cookie 或账号凭据，也不包含由 Douyin 提供的 SDK。接口路径和参数来自公开社区逆向实现和页面行为观察，属于非公开接口。

## Gifsicle 1.100

- 上游 https://www.lcdf.org/gifsicle/ ，Copyright 1997–2026 Eddie Kohler 及其他贡献者。
- GPL v2。APK 的 assets/gifsicle/ 目录附有许可证 COPYING、完整上游源码 gifsicle-1.100.tgz 和 Android 构建脚本 build.py。
- 应用通过独立进程调用 libgifsicle.so。使用 Python 3.12 和 Android NDK r27c 重新构建两个 ARM 版本的命令为 `python app/src/main/assets/gifsicle/build.py <NDK目录>`。在项目源码中执行后重新打包 APK。
