# 阅读定制版说明与维护指南

本分支（`custom/sherpa-tts`）基于上游 [HapeLee/legado-with-MD3](https://github.com/HapeLee/legado-with-MD3) 的 `core` 变体定制。为了尽量降低后续合入上游代码时的冲突，未修改上游已有工作流与说明文档。

## 一、相对上游的定制内容

1. **独立包名与共存**：`applicationId` 保持 `io.legato.kazusa.sherpa`（可覆盖现有安装且与原版共存），桌面显示名称恢复为默认 `阅读`（`@string/app_name`）；移除了 `google-services` 插件并在 `FirebaseManager` 对未初始化场景做了安全兜底。
2. **移除更新检测**：去掉了启动自动检查更新、关于页检查更新入口、以及设置与搜索目录中的更新渠道配置项。
3. **定时朗读体验调整**：
   - 分钟定时或“读完本章”到期后，改为**暂停朗读**并停留在播放界面，不再直接退出朗读服务；章节末触发暂停后再次点击播放会自动续播下一章。
   - 定时设置弹窗（`ReadAloudTimerSheet`）的分钟快捷预设改为横向 5 个等宽按钮：`5分钟`、`10分钟`、`15分钟`、`20分钟`、`30分钟`。

## 二、仓库管理

- **远程仓库约定**：
  - `origin`：`git@github.com:jockiller/legado-with-MD3.git`（你的个人 Fork，默认分支为 `custom/sherpa-tts`）
  - `upstream`：`https://github.com/HapeLee/legado-with-MD3.git`（上游仓库，本地 `main` 分支保持与 `upstream/main` 同步、不做修改）

## 三、日常同步上游与触发自动打包

上游有更新时，在本地按以下三步同步即可：

```bash
git fetch upstream
git checkout custom/sherpa-tts
git merge upstream/main
git push origin custom/sherpa-tts
```

只要没有触及下方列出的定制文件，通常可以直接自动合并完成；如果遇到冲突，重点检查以下定制区域即可：

- **构建与配置**：`app/build.gradle.kts`、`FirebaseManager.kt`
- **定时朗读**：`BaseReadAloudService.kt`、`ReadAloudTimerSheet.kt`
- **更新移除相关**：`MainActivity.kt`、`AboutScreen.kt`、`MiuixAboutScreen.kt`、`AboutViewModel.kt`、`OtherConfigScreen.kt`、`SettingsSearchCatalog.kt`、`app/src/main/res/xml/about.xml`

推送到 `custom/sherpa-tts` 后，[custom-release.yml](.github/workflows/custom-release.yml) 会自动触发云端构建；也可在 GitHub Actions 页面手动触发 `Custom Release Build`。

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

本地与 CI 构建都会自动使 `versionName` 跟随原版 `app/version.properties`，并自动将 `versionCode` 计算为 `40000 + git rev-list --count HEAD`，无需手动传入 `COMMIT_NUMBER` 即可覆盖安装。

首次在新目录构建前，先初始化子模块与 UI 依赖：

```bash
git submodule update --init --recursive
python3 scripts/prepare-ui-forks.py
```

运行快速校验与打包正式版 APK（推荐使用 Conda 中的 Python）：

```bash
./gradlew :app:testAppCoreDebugUnitTest --tests io.legado.app.service.ReadAloudTimerRearmTest --no-daemon
./gradlew :app:assembleAppCoreRelease \
  -PRELEASE_STORE_FILE=release/legado-custom-release.jks \
  -PRELEASE_STORE_PASSWORD=... \
  -PRELEASE_KEY_ALIAS=legado-custom \
  -PRELEASE_KEY_PASSWORD=... \
  --no-daemon --no-configuration-cache
```

生成的安装包位于 `app/build/outputs/apk/appCore/release/`（现代手机安装 `app-app-core-arm64-v8a-release.apk`）。

