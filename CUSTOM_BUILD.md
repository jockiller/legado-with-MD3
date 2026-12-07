# 阅读·小雅定制版说明与维护指南

本分支（`custom/sherpa-tts`）基于上游 [HapeLee/legado-with-MD3](https://github.com/HapeLee/legado-with-MD3) 的 `core` 变体定制，面向纯本地离线听书场景。为了尽量降低后续合入上游代码时的冲突，未修改上游已有工作流与说明文档。

## 一、相对上游的定制内容

1. **内置离线语音引擎**：新增 `:modules:sherpa-tts` 模块，集成了 `sherpa-onnx` 2.0.3（静态链接 ONNX Runtime）与 `vits-piper-zh_CN-xiao_ya-medium` 中文女声模型，开箱默认选用 `0.小雅（内置离线）`（`id = -200`）。
2. **独立包名与应用名**：`applicationId` 改为 `io.legato.kazusa.sherpa`，桌面显示名称改为 `阅读·小雅`，可与原版共存；移除了 `google-services` 插件并在 `FirebaseManager` 对未初始化场景做了安全兜底。
3. **移除更新检测**：去掉了启动自动检查更新、关于页检查更新入口、以及设置与搜索目录中的更新渠道配置项。
4. **定时朗读体验调整**：
   - 分钟定时或“读完本章”到期后，改为**暂停朗读**并停留在播放界面，不再直接退出朗读服务；章节末触发暂停后再次点击播放会自动续播下一章。
   - 定时设置弹窗（`ReadAloudTimerSheet`）的分钟快捷预设改为横向 5 个等宽按钮：`5分钟`、`10分钟`、`15分钟`、`20分钟`、`30分钟`。

## 二、仓库与二进制文件管理

- **远程仓库约定**：
  - `origin`：`git@github.com:jockiller/legado-with-MD3.git`（你的个人 Fork，默认分支为 `custom/sherpa-tts`）
  - `upstream`：`https://github.com/HapeLee/legado-with-MD3.git`（上游仓库，本地 `main` 分支保持与 `upstream/main` 同步、不做修改）
- **大体积二进制不入库**：`sherpa-onnx` AAR（约 38 MB）与小雅模型文件（约 62 MB）通过 `modules/sherpa-tts/.gitignore` 忽略；无论在本地新克隆还是在 GitHub Actions 中构建，都运行以下命令自动下载并做 SHA-256 校验：

```bash
python3 scripts/prepare-sherpa-tts.py
```

## 三、日常同步上游与触发自动打包

上游有更新时，在本地按以下三步同步即可：

```bash
git fetch upstream
git checkout custom/sherpa-tts
git merge upstream/main
git push origin custom/sherpa-tts
```

只要没有触及下方列出的定制文件，通常可以直接自动合并完成；如果遇到冲突，重点检查以下定制区域即可：

- **构建与配置**：`settings.gradle`、`app/build.gradle.kts`、`app/src/main/assets/defaultData/httpTTS.json`、`FirebaseManager.kt`
- **朗读与引擎**：`HttpTtsAudioSynthesizer.kt`、`HttpReadAloudService.kt`、`ReadAloud.kt`、`BaseReadAloudService.kt`、`ReadAloudTimerSheet.kt`
- **更新移除相关**：`MainActivity.kt`、`AboutScreen.kt`、`MiuixAboutScreen.kt`、`AboutViewModel.kt`、`OtherConfigScreen.kt`、`SettingsSearchCatalog.kt`、`app/src/main/res/xml/about.xml`

推送到 `custom/sherpa-tts` 后，[custom-release.yml](.github/workflows/custom-release.yml) 会自动触发云端构建；也可在 GitHub Actions 页面手动触发 `Custom Sherpa Release Build`。

> 提示：Fork 仓库中继承自上游的 `autoupdatefork.yml` 会定时尝试同步旧版 `gedoor/legado` 的 `master` 分支，若在 Actions 列表中看到它报错，在 GitHub 网页端将该工作流 **Disable** 即可（无需修改文件，免得增加合入冲突）。

## 四、GitHub Actions 签名 Secrets 配置

在仓库 **Settings → Secrets and variables → Actions** 中配置以下 4 个 Secrets 后，云端会自动产出与本地同签名的 `appCoreRelease` APK（支持手机直接覆盖安装），并自动发布到 GitHub Releases；未配置时会自动回退到 `appCoreDebug` 并作为 Workflow Artifact 保留 14 天：

| Secret 名称 | 说明 | 本地生成方式 |
| :--- | :--- | :--- |
| `CUSTOM_SIGNING_KEY` | `.jks` 签名证书的 Base64 文本 | `base64 -i release/legado-custom-release.jks \| tr -d '\n'` |
| `CUSTOM_KEYSTORE_PASSWORD` | 证书库密码（对应 `RELEASE_STORE_PASSWORD`） | 见 `release/signing.properties` |
| `CUSTOM_KEY_ALIAS` | 密钥别名（对应 `RELEASE_KEY_ALIAS`） | 默认为 `legado-custom` |
| `CUSTOM_KEY_PASSWORD` | 密钥密码（对应 `RELEASE_KEY_PASSWORD`） | 见 `release/signing.properties` |

## 五、本地构建与校验

首次在新目录构建前，先初始化子模块与 UI 依赖并准备离线模型：

```bash
git submodule update --init --recursive
python3 scripts/prepare-ui-forks.py
python3 scripts/prepare-sherpa-tts.py
```

运行快速校验与打包正式版 APK（推荐使用 Conda 中的 Python）：

```bash
./gradlew :modules:sherpa-tts:testDebugUnitTest --no-daemon
./gradlew :app:assembleAppCoreRelease \
  -PRELEASE_STORE_FILE=release/legado-custom-release.jks \
  -PRELEASE_STORE_PASSWORD=... \
  -PRELEASE_KEY_ALIAS=legado-custom \
  -PRELEASE_KEY_PASSWORD=... \
  --no-daemon --no-configuration-cache
```

生成的安装包位于 `app/build/outputs/apk/appCore/release/`（现代手机安装 `app-app-core-arm64-v8a-release.apk`）。

## 六、查看最新的引擎与音色更新

1. **Sherpa-ONNX 引擎（Android AAR）更新**
   - 官方发布页：https://github.com/k2-fsa/sherpa-onnx/releases
   - 关注最新 Release 中附带的 `sherpa-onnx-static-link-onnxruntime-<version>.aar`（当前使用 `2.0.3`）。

2. **离线音色模型更新与试听**
   - 离线模型包发布页（`tar.bz2` 源码模型包）：https://github.com/k2-fsa/sherpa-onnx/releases/tag/tts-models
   - 纯中文模型目录与网页试听：https://k2-fsa.github.io/sherpa/onnx/tts/all/Chinese/index.html
   - 中英双语模型目录与网页试听（含 Kokoro 多音色）：https://k2-fsa.github.io/sherpa/onnx/tts/all/Chinese-English/index.html
   - 手机端独立试听 APK 目录（按引擎版本分目录，可直接装手机听效果）：https://huggingface.co/csukuangfj2/sherpa-onnx-apk/tree/main/tts-engine-new
   - 自定义文本在线即时试听：https://huggingface.co/spaces/k2-fsa/text-to-speech

3. **升级本仓库中的引擎或音色时需要同步修改的位置**
   - 升级引擎 AAR 或更换模型包：更新 `scripts/prepare-sherpa-tts.py`（下载链接、文件名与 SHA-256 校验值）、`modules/sherpa-tts/build.gradle.kts` 中的 AAR 依赖版本，以及 `.github/workflows/custom-release.yml` 中的缓存 `key`。
   - 更换默认音色模型时，还需同步更新 `modules/sherpa-tts/src/main/java/io/legado/sherpatts/SherpaOfflineTtsEngine.kt` 的模型目录/文件名与 `app/src/main/assets/defaultData/httpTTS.json` 中的默认条目。

