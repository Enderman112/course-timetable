# 发布与版本管理

## 版本号唯一来源

- Android：`app/build.gradle.kts` 的 `versionCode`（整数，每次发布必须 +1）与 `versionName`（`X.Y.Z`）。
- iOS：`iosApp/project.rb` 的 `MARKETING_VERSION`（`X.Y.Z`）与 `CURRENT_PROJECT_VERSION`（整数，每次发布必须 +1）；修改后重新生成工程：

  ```bash
  GEM_PATH="$(ruby -e 'puts Gem.user_dir')" ruby iosApp/project.rb
  ```

- Git tag 使用 `vX.Y.Z`，必须与 Android / iOS 的 `X.Y.Z` 完全一致。
- 发布说明：创建 `docs/releases/vX.Y.Z.md`。
- 当前版本：`1.0.0`（Android `versionCode=1`，iOS build `1`），对应 tag `v1.0.0`。

## 发布步骤

1. 修改三处版本号和一个发布说明文件，README 顶部或变更摘要按需同步。
2. 运行回归：

   ```bash
   ./gradlew --no-daemon :shared:jvmTest :data:testDebugUnitTest :data:lintDebug :app:lintDebug :app:assembleDebug
   ```

3. 提交并推送 `main`。
4. 创建并推送带注释的 tag：

   ```bash
   git tag -a vX.Y.Z -m "课表 vX.Y.Z"
   git push origin vX.Y.Z
   ```

5. `.github/workflows/release.yml` 会校验 tag 与 Android/iOS 版本一致，注入发布签名，执行单测、lint、`:app:assembleRelease`、`apksigner verify`，并创建 GitHub Release，上传：
   - `course-timetable-X.Y.Z.apk`
   - `course-timetable-X.Y.Z.apk.sha256`

发布工作流不会把 iOS 打包成 IPA；iOS 源码随同一 tag 发布，需在 Xcode 用自己的 Team 与 bundle id 签名构建。不要移动或覆盖已发布的 tag；修复问题请发布新补丁版本。

## Android 发布签名

- 构建配置读取被 Git 忽略的 `.release/signing.properties`（`storeFile`、`storePassword`、`keyAlias`、`keyPassword`）。找不到时会退化为未签名 release APK，正式发布不要这样使用。
- GitHub Actions secrets：`ANDROID_KEYSTORE_BASE64`、`ANDROID_KEYSTORE_PASSWORD`、`ANDROID_KEY_ALIAS`、`ANDROID_KEY_PASSWORD`。
- 当前 1.0.0 的本地备份在 `.release/`：`release.keystore`、`signing.properties`、`README-BACKUP.txt`。该目录已被 `.gitignore` 忽略，**绝对不要提交或分享**；它同时位于个人 OneDrive 目录，请自行移到离线/密码管理器备份。丢失签名密钥会导致已安装用户无法覆盖升级到后续版本。
- Apple 签名凭据不进入本仓库；iOS 真机/上架由开发者自己的 Xcode Team 完成。
