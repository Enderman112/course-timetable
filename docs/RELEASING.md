# 发布与版本管理

## 版本号唯一来源

- Android：`app/build.gradle.kts` 的 `versionCode`（整数，每次发布必须 +1）与 `versionName`（`X.Y.Z`）。
- iOS：`iosApp/project.rb` 的 `MARKETING_VERSION`（`X.Y.Z`）与 `CURRENT_PROJECT_VERSION`（整数，每次发布必须 +1）；修改后重新生成工程：

  ```bash
  GEM_PATH="$(ruby -e 'puts Gem.user_dir')" ruby iosApp/project.rb
  ```

- Git tag 使用 `vX.Y.Z`，必须与 Android / iOS 的 `X.Y.Z` 完全一致。
- 发布说明：创建 `docs/releases/vX.Y.Z.md`。
- 当前发布版本：`1.0.3`（Android `versionCode=4`，iOS build `4`），最新公开 Release 为 `v1.0.3`；`v1.0.2` 曾短暂发布后撤回。以后每次发布前都要同步修改 Android 与 iOS 版本号（含 iOS 的 `CURRENT_PROJECT_VERSION`）并新增 `docs/releases/vX.Y.Z.md`。

## 仓库结构

- 唯一公开仓库：`Enderman112/course-timetable`，保存源码、测试、CI、发布工作流与 GitHub Releases；不再维护独立的公开 Release 仓库或镜像部署密钥。
- Android 应用内更新从 `Enderman112/course-timetable` 的 `releases/latest` 读取正式版；APK、`.sha256` 与发布说明是同一仓库内的 Release 内容。
- iOS 暂不在应用内检查或安装更新，通过源码 / TestFlight / App Store 升级。

## 发布步骤

1. **同时修改 Android 与 iOS 的版本号**（除支付、系统小组件等平台专属实现外，本项目后续只增加跨平台功能，必须两端一起 bump），并新增 `docs/releases/vX.Y.Z.md`；README 顶部或变更摘要按需同步。
2. 运行回归：

   ```bash
   ./gradlew --no-daemon :shared:jvmTest :data:testDebugUnitTest :app:testDebugUnitTest :data:lintDebug :app:lintDebug :app:assembleDebug
   ```

3. 提交并推送 `main`。
4. 创建并推送带注释的 tag：

   ```bash
   git tag -a vX.Y.Z -m "课表 vX.Y.Z"
   git push origin vX.Y.Z
   ```

5. `.github/workflows/release.yml` 会校验 tag 与 Android/iOS 版本一致，注入发布签名，执行单测、lint、`:app:assembleRelease`、`apksigner verify`，生成：
   - `course-timetable-X.Y.Z.apk`
   - `course-timetable-X.Y.Z.apk.sha256`

   随后在同一仓库用自动提供的 `GITHUB_TOKEN` 创建正式 GitHub Release，上传上述两个资产，正文取自 `docs/releases/vX.Y.Z.md`。工作流会优先更新已存在的同名 Release 并覆盖资产，因此重跑是幂等的。

发布工作流不会把 iOS 打包成 IPA；iOS 源码随同一 tag 发布，需在 Xcode 用自己的 Team 与 bundle id 签名构建。不要移动或覆盖已发布的 tag；修复问题请发布新补丁版本。

Android 1.0.3 的更新检查代码指向公开源码仓库 `Enderman112/course-timetable` 的 GitHub Release `releases/latest` 与同名 APK / `.sha256` 资产；Release 资产名、SHA-256 与正式版标记（不能勾选 pre-release / draft）是更新链路的一部分，发布时不要改名或省略校验文件。iOS 暂不在应用内检查或安装更新。

**历史说明**：`v1.0.2` 曾通过独立的 `course-timetable-releases` 仓库做私有源码镜像发布，现已按要求撤回：镜像发布流程、`RELEASE_DEPLOY_KEY` secret 与 `v1.0.2` 标签均已移除，独立的 `course-timetable-releases` 仓库已删除。1.0.1 及更早版本内置的更新地址就是本仓库；当前最新正式 Release 为 `v1.0.3`，可发现后续更高版本。此前安装过已撤回 1.0.2 测试包的用户需手动安装 1.0.3。

## Android 发布签名

- 构建配置读取被 Git 忽略的 `.release/signing.properties`（`storeFile`、`storePassword`、`keyAlias`、`keyPassword`）。找不到时会退化为未签名 release APK，正式发布不要这样使用。
- GitHub Actions secrets（公开源码仓库）：`ANDROID_KEYSTORE_BASE64`、`ANDROID_KEYSTORE_PASSWORD`、`ANDROID_KEY_ALIAS`、`ANDROID_KEY_PASSWORD`。
- 当前 1.0.0 的本地备份在 `.release/`：`release.keystore`、`signing.properties`、`README-BACKUP.txt`。该目录已被 `.gitignore` 忽略，**绝对不要提交或分享**；它同时位于个人 OneDrive 目录，请自行移到离线/密码管理器备份。丢失签名密钥会导致已安装用户无法覆盖升级到后续版本。
- Apple 签名凭据不进入本仓库；iOS 真机/上架由开发者自己的 Xcode Team 完成。
