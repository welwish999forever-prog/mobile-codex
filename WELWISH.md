# WelWish Code 0.5.3
2026-12-13 · Independent Android ARM64 preview derived from [Mobile Codex](https://github.com/nokryong/mobile-codex/tree/c79d93ad823adf907ea037a072e5b6d723cf9a1d). GPLv3. See LICENSE and THIRD_PARTY_NOTICES.md. No affiliation with OpenAI. Original notices retained.

Changes include an independent application ID, disabled automatic upstream APK checks, a bundled SHA-512 verified official Linux CLI 0.177.3 for offline first provisioning, Chinese status and retry controls, and longer extraction timeout. The model picker uses actual server responses. The Android fallback remains unchanged. No sign-in data or keys are included.

## 使用
安装后登录 ChatGPT。在 Settings → Tools → Linux environment 安装并启用 Arch Linux。保持前台，点击“查看运行版本”，等到 Linux CLI 显示 0.177.3。返回聊天，打开模型选择器触发刷新，选择 GPT-6.3 Astra。再次查看运行版本，确认当前运行是 Linux 0.177.3。遇到失败请记录阶段并点击“安装 / 检查更新”。该按钮在已安装时会联网检查更新。模型及工具可用性取决于账号、网络和真机环境。不要用原版 APK 覆盖此分支。

## Build
Use JDK 17, SDK 35 and build-tools 35.0.0 on Linux. Run
```sh
python3 tools/welwish-prepare.py
bash gradlew assembleRelease
```
Sign the resulting unsigned APK with your own Android release keystore. Do not commit signing material. The preview signature is independent. The helper extracts pinned ARM64 runtime assets only from the upstream release. App code is compiled from source. The Linux CLI archive comes from [OpenAI Codex](https://github.com/openai/codex/tree/rust-v0.177.3), Apache-2.0. Upstream release scripts are for the original project only.

## 简体中文和应用更新
在 Settings → General → Language 中选择简体中文，或使用系统语言。部分界面文字采用机器翻译。默认更新源是 welwish999forever-prog/mobile-codex 的公开 Releases。手动检查入口在设置 → 更新。自动检查间隔为 6 小时，仅在不计流量的 Wi-Fi 上自动下载。安装需要系统确认。请勿将任何密钥或口令放入仓库。
The WelWish workflow uses the repository Actions secret WELWISH_SIGNING_JSON (keystoreBase64, keyAlias, storePassword, keyPassword). Only the pinned signing certificate is accepted. Once the workflow is enabled and configured, bump both versionCode and versionName on welwish-android to publish a new release. No signing credentials are included in the sources.
