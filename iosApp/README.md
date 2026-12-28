# iosApp（iOS 原生端）

SwiftUI App + WidgetKit 扩展，共享逻辑来自 KMP 模块 `shared`（静态 framework `Shared`）。当前已在 Xcode `27.3` / iOS Simulator SDK `27.3`（arm64）下完成 App 与 Widget 的静态编译、资源复制和链接（`BUILD SUCCEEDED`），并在 iPhone 18 Pro 模拟器（iOS 27.3）上完成 1.0.3 的安装、启动、真实教务账号登录和课表导入验证。尚未跑 XCUITest，其他导入路径、Widget 与 App Group 运行时仍需逐项验收。

## 目录

```text
iosApp/
├── project.rb                     # 用 xcodeproj gem 生成 CourseTimetable.xcodeproj
├── CourseTimetable.xcodeproj/     # 生成物，可直接用 Xcode 打开 / xcodebuild
├── CourseApp/                     # 主 App（SwiftUI）
│   ├── CourseApp.swift            # @main、root 导航
│   ├── AppModel.swift             # 课程/设置/多版本/导入/BYO/备份状态与持久化
│   ├── Navigation.swift / ContentView.swift
│   ├── Design.swift               # 颜色、卡片、输入、主按钮等通用组件
│   ├── HomeView.swift             # 周/日视图、拖拽调课、当前周切换
│   ├── CourseEditorView.swift     # 手动新增/编辑/删除、冲突提示
│   ├── TimetableEditorView.swift / PeriodEditorView.swift / SettingsView.swift / SettingsExtraViews.swift
│   ├── ImportViews.swift          # 统一导入入口、粘贴/文件/校对/备份导入
│   ├── ByoImportView.swift        # BYO 文字/截图识别与回退
│   ├── ZhengWebScreen.swift       # WKWebView 教务直连（门户→自动进入选择页→读取课表）
│   ├── Models.swift / Kmp.swift / KeychainStore.swift
├── CourseWidget/CourseWidget.swift # WidgetKit：现在/下一节 + 整周课表
└── Config/                        # Info.plist、App/Widget entitlements
```

## 功能范围

- 周视图（始终七列同屏，紧凑/标准/宽松三档间距，与 Android 对齐）、日视图、当前/下一节标记、长按拖拽调课与冲突提示、课程卡片根据教室和备注完整增长。
- 课程增删改、周次（单双周/多段）、调课/补课字段；多课表版本（新建/复制/编辑/切换/删除）与多作息版本（新建/复制/编辑/切换/删除）；学校名称与首页标题。
- 统一导入：教务直连（WKWebView，原生处理 HTTP 白名单、门户 100vh 修复、EnUES 加载页唤醒、同窗口 target=_blank/window.open、工作台一次自动跳转）、文件导入（HTML/JSON/文本）、粘贴文本、BYO 文本/截图、手动添加；**所有导入都生成内存草稿 → 校对页 → 用户确认才写入**。
- 适配帮助生成脱敏 HTML 报告；JSON 备份导出/导入（只含当前版本课程）；主题、周起始日、第一周起始日、节次、间距设置。
- BYO OpenAI 兼容客户端使用 URLSession，默认 DeepSeek `https://api.deepseek.com` + `deepseek-flash`；API Key 只存 Keychain（`kSecAttrAccessibleAfterFirstUnlock` 且不参与备份/导出），失败给出回退与手动编辑。
- WidgetKit 扩展提供两种微件：现在/下一节（4×2）与整周课表（4×4）；只读取 App Group 的本地快照，刷新由时间线/App 数据变更驱动，不访问网络。

## 持久化与安全

- 课程：每个课表版本保存在 App Group 容器 `group.com.enderman112.course` 下的 `Courses/<timetableId>.json`（应用私有目录，原子写入）。
- 设置（多课表/多作息/主题/间距/学校名称/BYO 地址与模型）：应用 `UserDefaults.standard` 的 `course_settings_json`（JSON 编码）。
- 小组件快照：App Group `UserDefaults` 的 `widget_snapshot_json`，由共享层 `WidgetSnapshotCodec` 生成；主 App 写入后调用 `WidgetCenter.reloadAllTimelines()`。
- 课程数据与设置不与 Android 互通；导出 JSON 只包含当前课表版本课程，不包含 Key、Cookie、URL 或设置。
- 真实教务登录在 WKWebView 中由用户自行完成；App 不读取/保存账号密码或 Cookie，离开页面清理会话；只把当前课表表格 HTML 交给共享解析器。

## 构建

要求：macOS + Xcode、JDK 17、Ruby 与 `xcodeproj` gem。仓库已包含生成的 `CourseTimetable.xcodeproj`；改工程配置后重新生成：

```bash
cd /path/to/Course
./gradlew :shared:linkDebugFrameworkIosSimulatorArm64
gem install xcodeproj --no-document --user-install
GEM_PATH="$(ruby -e 'puts Gem.user_dir')" ruby iosApp/project.rb

xcodebuild -project iosApp/CourseTimetable.xcodeproj -scheme CourseApp \
  -configuration Debug -sdk iphonesimulator \
  -destination 'generic/platform=iOS Simulator' \
  -derivedDataPath /tmp/course-ios-derived \
  FRAMEWORK_SEARCH_PATHS="$PWD/shared/build/bin/iosSimulatorArm64/debugFramework" \
  CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO \
  SKIP_SHARED_BUILD=1 ARCHS=arm64 ONLY_ACTIVE_ARCH=YES build
```

工程默认 `IPHONEOS_DEPLOYMENT_TARGET = 18.0`，bundle id 为 `com.enderman112.course` / `com.enderman112.course.CourseWidget`，App Group 为 `group.com.enderman112.course`。在自己的设备/模拟器运行前：

1. 在 Xcode 打开工程，为 App、Widget 选择自己的 Team 并同步修改 bundle id；entitlements 中的 App Group 需改成自己的唯一标识（或确保账号下可用），同时修改 `AppModel.swift` 的 `appGroup` 常量与 `project.rb`。
2. 若用 Xcode 直接运行，工程内 `Build Shared framework` 阶段会优先复用 `shared/build/xcode-frameworks/$(CONFIGURATION)/$(SDK_NAME)/Shared.framework` 中比 `shared/src` 与 `shared/build.gradle.kts` 都新的预构建框架；没有可用预构建产物时才调用 Gradle 生成。网络不稳定时可先在终端用 Gradle 构建并用 `-Pkotlin.native.home=...` 指定本地 Kotlin/Native 工具链，或在 Xcode 设置 `FRAMEWORK_SEARCH_PATHS` 指向已构建的 `shared/build/bin/iosSimulatorArm64/debugFramework`（真机用 `shared/build/bin/iosArm64/debugFramework`）。
3. 本机 iPhone 18 Pro 模拟器（iOS 27.3）可正常运行；在 Xcode 选模拟器或通过 `xcrun simctl boot/install/launch` 即可安装运行。真机需先按步骤选择自己的 Team 与唯一 bundle id / App Group。

CI 中的 `ios` job（`.github/workflows/android.yml`）执行上述 Gradle、工程生成与 `xcodebuild` 静态构建；未包含签名、模拟器运行或 UI 自动化测试。

## 当前限制

- **验收范围**：1.0.3 已在 iPhone 18 Pro 模拟器完成安装、启动和真实教务登录/课表导入验证；XCUITest、真机签名、文件/粘贴/BYO 导入、Widget 时间线、App Group 读写等仍需逐项实测。
- 没有 XCTest/UI 测试目标；共享逻辑由 55 项 `:shared:jvmTest` 覆盖。
- 考试、倒计时与本地通知按用户确认暂缓；没有 SwiftData（课程/设置为 JSON 与 App Group 文件）。
- 教务适配仅内置湖州师范大学；其他学校需扩展共享适配器配置/解析器。BYO 真实联网与识别截图未联调，仍需用户配置可用 API Key 并人工校对。
- AppIcon 资源目录尚未添加（图标生成任务已由用户暂停，未修改工程资源）；当前图标为系统默认占位。
- Android 与 iOS 平台代码分开维护 UI 与存储适配，共享的是纯业务逻辑；新增功能要同时更新 `shared` 测试、Android 与 iOS 两端。
