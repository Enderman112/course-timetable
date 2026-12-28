# 发布与版本管理

## 版本号唯一来源

- Android：`app/build.gradle.kts` 的 `versionCode`（整数，每次发布必须 +1）与 `versionName`（`X.Y.Z`）。
- iOS：`iosApp/project.rb` 的 `MARKETING_VERSION`（`X.Y.Z`）与 `CURRENT_PROJECT_VERSION`（整数，每次发布必须 +1）；修改后重新生成工程：

  ```bash
  GEM_PATH="$(ruby -e 'puts Gem.user_dir')" ruby iosApp/project.rb
  ```

- Git tag 使用 `vX.Y.Z`，必须与 Android / iOS 的 `X.Y.Z` 完全一致。
- 发布说明：创建 `docs/releases/vX.Y.Z.md`。
- 当前版本：`1.0.2`（Android `versionCode=3`，iOS build `3`），对应 tag `v1.0.2`。

## 仓库结构

- 私有源码仓库：`Enderman112/course-timetable`，保存源码、测试、CI 与发布工作流。
- 公开产物仓库：`Enderman112/course-timetable-releases`，保存每个版本的签名 APK、`.sha256`、发布说明（`releases/vX.Y.Z/`），并承载用户下载和应用内更新的 GitHub Release。
- Android 应用内更新从 `Enderman112/course-timetable-releases` 的 `releases/latest` 读取正式版，不再依赖源码仓库的可见性。源码仓库为私有，公开 Release 仓库**不能**转私有或删除历史 Release。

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
   随后用 `RELEASE_DEPLOY_KEY` 把 APK、校验文件和发布说明镜像到公开仓库的 `releases/vX.Y.Z/` 并推送标签 `vX.Y.Z`；公开仓库自己的 `Publish release` 工作流校验 SHA-256 后创建正式 GitHub Release。

发布工作流不会把 iOS 打包成 IPA；iOS 源码随同一 tag 发布，需在 Xcode 用自己的 Team 与 bundle id 签名构建。不要移动或覆盖已发布的 tag；修复问题请发布新补丁版本。

Android 1.0.2 起，应用内更新直接消费公开仓库 `Enderman112/course-timetable-releases` 的 GitHub Release `releases/latest` 与同名 APK / `.sha256` 资产；Release 资产名、SHA-256 与正式版标记（不能勾选 pre-release / draft）是更新链路的一部分，发布时不要改名或省略校验文件。iOS 暂不在应用内检查或安装更新。

**迁移例外**：1.0.1 的内置更新地址仍为旧源码仓库，且旧仓库转私有后其旧 Release 不再公开；已安装 1.0.1 的用户需手动安装一次 1.0.2，之后才能继续应用内更新。公开仓库中已归档 v1.0.1 的 APK 与校验文件，但归档版本不能感知新仓库。

## Android 发布签名

- 构建配置读取被 Git 忽略的 `.release/signing.properties`（`storeFile`、`storePassword`、`keyAlias`、`keyPassword`）。找不到时会退化为未签名 release APK，正式发布不要这样使用。
- GitHub Actions secrets（私有源码仓库）：`ANDROID_KEYSTORE_BASE64`、`ANDROID_KEYSTORE_PASSWORD`、`ANDROID_KEY_ALIAS`、`ANDROID_KEY_PASSWORD`、`RELEASE_DEPLOY_KEY`。
- `RELEASE_DEPLOY_KEY` 是公开仓库 `course-timetable-releases` 上标题为 `source release mirror` 的 **可写部署密钥（deploy key）** 的私钥；它只赋予公开仓库写入权限，用于从私有源码工作流推送发布包与标签，不要用在其他仓库。部署公钥可在公开仓库 Settings → Deploy keys 查看，私钥只保存在私有仓库 Actions secrets 中；如怀疑泄露，可删除旧部署密钥、重新生成并更新该 secret。
- 当前 1.0.0 的本地备份在 `.release/`：`release.keystore`、`signing.properties`、`README-BACKUP.txt`。该目录已被 `.gitignore` 忽略，**绝对不要提交或分享**；它同时位于个人 OneDrive 目录，请自行移到离线/密码管理器备份。丢失签名密钥会导致已安装用户无法覆盖升级到后续版本。
- Apple 签名凭据不进入本仓库；iOS 真机/上架由开发者自己的 Xcode Team 完成。
