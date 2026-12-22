# 发布 Android 版本

推送代码不会发版。手动运行 Android Release 后，GitHub 会创建草稿。确认安装测试、发布说明和源码材料后，再点击 **Publish release**。

## 一次性配置签名

已有正式签名时请沿用原密钥。首次发布且没有正式签名时，在仓库外创建密钥库。例如在 PowerShell 中使用 JDK 17 的 keytool，按提示设置密码和证书信息。

```powershell
keytool -genkeypair -keystore "$HOME/douyin-emoji-release.p12" -storetype PKCS12 -alias douyin-emoji -keyalg RSA -keysize 3072 -validity 10000
```

证书信息会随 APK 公开，请填写适合公开的信息。将密钥库、别名和密码离线备份。不要使用 Android 调试密钥发布，也不要把密钥、Base64 文本或密码提交到 Git。

在仓库 **Settings → Environments** 中创建 `release` 环境，限制允许部署的分支为 `main`。在该环境的 **Environment secrets** 中配置下表四项。如果当前账号或套餐不支持环境密钥，可在 **Settings → Secrets and variables → Actions** 使用同名仓库密钥，并按仓库实际情况配置环境保护。

| Secret | 值 |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | 完整密钥库文件的单行 Base64 |
| `ANDROID_KEYSTORE_PASSWORD` | 密钥库密码 |
| `ANDROID_KEY_ALIAS` | 签名别名，例如 `douyin-emoji` |
| `ANDROID_KEY_PASSWORD` | 私钥密码。上述 PKCS12 示例与密钥库密码相同 |

安装并登录 GitHub CLI 后，可以在项目根目录运行以下 PowerShell 命令，将密钥库直接传给 GitHub，不在终端显示内容。其他三项使用 GitHub 页面填写。

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$HOME/douyin-emoji-release.p12")) | gh secret set ANDROID_KEYSTORE_BASE64 --env release
```

## 每次发版

1. 确认 `main` 的 Android CI 已通过，打开 **Actions → Android Release → Run workflow**，选择 `main`。
2. 输入 `version`（例如 `1.0.28`）和 `version_code`（例如 `29`）。需要测试版时勾选 `prerelease`。版本号格式为三段数字，不带 `v`。版本代码必须大于 28 和既有发布附件中的最大代码，最高 2100000000。
3. 工作流检查重名标签和草稿，执行测试、Lint、Release 构建，分别签名并验证两个 APK。签名步骤仅在临时文件中还原密钥库。无有效签名配置时不会创建发布草稿。
4. 在 **Releases** 中打开草稿。核对目标提交、版本号、更新日志、两个 APK 和 `SHA256SUMS.txt`。在测试设备上验证安装、登录、同步和导出。已有正式版时验证覆盖升级和签名指纹。
5. 发布前按下节检查第三方源码材料。检查完成后手动发布，标签为 `v版本号`。若草稿创建后上传失败，先检查并处理已有草稿，再运行工作流。

## 再分发检查

- 核对发布标签包含对应的应用源码、Gradle 配置、网页打包脚本、Gifsicle 源码和构建脚本。私库中的链接无法向未获访问权限的人提供源码。
- 当前使用的 FFmpeg AAR 是预编译依赖，已检测到 `--enable-gpl` 和 `--enable-version3`。本仓库尚未收齐与该二进制完全对应的 FFmpeg、Mobile-FFmpeg、外部编解码库源码、补丁及构建配置。公开分发 APK 前，应从供应方取得并核对这些材料，或改用自己能从源码构建的版本，随发行版提供对应源码和许可。仅有通用上游链接或 AAR 文件不足以确认源码匹配。
- 复核[第三方声明](../THIRD_PARTY_NOTICES.md)，确认发布草稿中有许可文件和可访问的对应源码。参考 [FFmpeg 许可说明](https://ffmpeg.org/legal.html) 与 [GPL 第 6 节](https://www.gnu.org/licenses/gpl-3.0.html#section6)。
- 校验下载文件可使用 `sha256sum -c SHA256SUMS.txt`。Windows 下可用 `Get-FileHash -Algorithm SHA256 文件路径` 逐项比对。
