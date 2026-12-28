# iOS 原生版实施记录（已实现 MVP）

> 状态（2026-12-29）：本方案已经按用户确认的范围实现：原 `core` 迁为 KMP `shared`，新增 SwiftUI `iosApp`（CourseApp）与 WidgetKit 扩展（CourseWidget）。`xcodebuild` 在 Xcode 27.3 / iOS Simulator SDK 27.3 / arm64 下完成 App + Widget 的静态编译链接（`BUILD SUCCEEDED`）；1.0.3 已在 iPhone 18 Pro 模拟器（iOS 27.3）完成安装、启动、真实教务账号登录与课表导入验证。
>
> 用户确认的范围：先交付可编译运行的 iOS MVP，与 Android 功能对齐；**本轮不做考试、倒计时、本地通知与 SwiftData**；真机使用用户自己的 Apple SDK/Team；Android 与 iOS 同时支持。所以原计划中的 Exam/SwiftData/本地通知调整为本轮暂缓项。
>
> 当前限制：已通过真实教务账号在模拟器完成登录与导入，但尚未跑 XCUITest、真机签名运行，以及文件/粘贴/BYO、Widget 时间线、App Group 读写的逐项运行时验收；iOS 端共享逻辑仍只有 55 项 JVM 单测。详细限制见 `README.md` 与 `iosApp/README.md`。

## 1. 环境与决策

| 项 | 结果 |
|---|---|
| 开发机 | macOS arm64；Xcode 27.3 / Swift 6.4.4；iOS Simulator SDK 27.3；OpenJDK 17.0.21.1 |
| Xcode 工程 | 使用 Ruby `xcodeproj` gem 1.28.1 通过 `iosApp/project.rb` 生成 `CourseTimetable.xcodeproj`（两个 target：CourseApp、CourseWidget，嵌入 Widget） |
| KMP | 新建 `:shared` Kotlin Multiplatform 模块，targets：`jvm()`、`iosArm64()`、`iosSimulatorArm64()`；iOS 导出静态 framework，basename `Shared` |
| 依赖 | `kotlinx-datetime 0.9.1`（替换 `java.time`）、`Ksoup 0.2.6`（替换 Jsoup）；沿用 Kotlin 2.5.0、kotlinx-serialization 1.9.0、coroutines 1.10.2 |
| 部署目标 | iOS 18.0；bundle id `com.enderman112.course`，Widget 为 `com.enderman112.course.CourseWidget`；App Group `group.com.enderman112.course`；未签名，真机需自行选择 Team |
| 工具链 | 本机无法自动下载 K/N，最终把官方 `kotlin-native-prebuilt-macos-aarch64-2.5.0` 解压到 `/tmp/kn/...`，并构建出 `Shared.framework`；仓库不包含这些大二进制 |
| CI | `.github/workflows/android.yml` 更名 **CI**，含 `android`（`:shared:jvmTest` 等）与 `ios`（K/N framework → project.rb → xcodebuild 静态构建）两个 job |

## 2. 模块与目录

```text
Android app ─┐
             ├──> Android data (Room/DataStore/Keystore/OkHttp/Hilt) ──> shared (KMP commonMain)
Android data ┘                                                              ↑
iOS CourseApp (SwiftUI + AppModel) ── Kmp.swift / SharedBridge ────────────┘
iOS CourseApp ──> App Group JSON (Courses/<id>.json + widget_snapshot_json)
iOS CourseWidget (WidgetKit) ──> App Group snapshot + Shared ScheduleResolver
```

- `shared/src/commonMain/kotlin/com/enderman112/course/core/`：沿用原包名，包含 model/domain/imports/zf/widget/data/repository/settings/security/byo/adapter，并新增 `bridge/SharedBridge.kt`（Swift 友好的静态门面）。
- `shared/src/commonMain/resources/adapters/huznu_zf.json` 与 `AdapterCatalog` 嵌入的 JSON 保持同步；Android `AdapterConfigSource` 与 iOS `AppModel` 都通过 `AdapterCatalog.configs()` 读取学校入口配置，避免平台文件读取差异。
- `app`：Android Compose 层改用 `shared`；新增 `KmpDates.kt` 把 ISO 字符串 ↔ `kotlinx.datetime.LocalDate` 与原有 `java.time.LocalDate` 互转；ViewModel 使用 `CoreBridge` 调用共享解析/BYO 流程；其余 Android 适配保留在 `data`。
- `iosApp/CourseApp/`：`CourseApp.swift`（入口 + 全局 toast/navigation）、`AppModel.swift`、`Models.swift`（Swift DTO）、`Kmp.swift`（SharedBridge facade）、`Design.swift`、`Navigation.swift`、`HomeView.swift`、`CourseEditorView.swift`、`TimetableEditorView.swift`、`PeriodEditorView.swift`、`SettingsView.swift`、`SettingsExtraViews.swift`、`ImportViews.swift`、`ByoImportView.swift`、`ZhengWebScreen.swift`、`KeychainStore.swift`。
- `iosApp/CourseWidget/CourseWidget.swift`：`CurrentNextProvider`（4×2）+ `WeekTimetableProvider`（4×4），只读取 App Group 快照。
- `iosApp/Config/`：App/Widget `Info.plist` 与 entitlements；ATS 仅对 `huznu.edu.cn` 放行 HTTP 子域。

## 3. 数据与状态

| 领域 | iOS 实现 | 备注 |
|---|---|---|
| 课表/作息版本管理 | `shared` 的 `SettingsVersions` 纯规则（`Kmp` 转发） | 新建、复制、编辑、切换、删除与 Android 相同；节数/课程约束复用纯逻辑 |
| 课程 | `AppModel.courses` 内存数组；按当前课表版本保存到 App Group 容器 `Courses/<timetableId>.json` | 原子写；切换/复制/删除版本时加载对应文件；复制版本会复制课程文件（不共享 ID） |
| 设置 | `AppSettings` 的 JSON 存入 `UserDefaults.standard`（`course_settings_json`） | 与 Android DataStore 相互独立；不导入旧 Android 数据 |
| 小组件快照 | 共享 `WidgetSnapshotCodec.encode` → App Group UserDefaults `widget_snapshot_json` | 每次保存/切换/导入后 `WidgetCenter.reloadAllTimelines()` |
| API Key | `KeychainStore`（Security.framework，generic password，`kSecAttrAccessibleAfterFirstUnlock`，不进备份/导出） | 不存 UserDefaults/文件；更换 baseUrl 需重新输入 Key |
| 文件/备份 | `.fileImporter` + `Data(contentsOf:)`；JSON 备份只含当前版本课程 | 导出用 `.fileExporter` 临时文件 |
| 导入草稿 | 纯内存 `ImportSession`（通过 `Kmp` 桥） | 校对页确认前不调用保存；取消/退出即丢弃 |

说明：iOS 当前没有 SwiftData；用户确认本轮不纳入考试后，保留平台相关存储为 App Group JSON + UserDefaults 是更小且可测试的交付路径。后续若引入 SwiftData，必须同步解决主 App 与 Widget 扩展共享容器与快照一致性问题。

## 4. 功能对齐

| 能力 | iOS 实现 |
|---|---|
| 周/日视图 | `HomeView`：周一至周日固定七列同屏（按每周起始日重排），三档间距（`Design`/本地布局参数），周切换与回到本周，今天高亮，当前/下一节标记，日视图 |
| 课程编辑与拖拽 | `CourseEditorView`（教师、教室、备注、颜色、星期、节次、周次解析、调课/补课、冲突提示、删除）；`HomeView` 长按拖拽（`UILongPressGestureRecognizer` + 坐标命中），冲突弹窗确认；拖拽仅改节次/星期并保留时长 |
| 多课表/多作息 | `TimetableEditorView`、`PeriodEditorView`、`TimetableVersionsView`、`PeriodVersionsView`：新建/复制/编辑/使用/删除，版本数量与课程节数约束复用共享规则 |
| 统一导入 | `ImportViews` 五入口（教务直连/文件/粘贴/BYO/手动），所有解析结果只进入 `ImportSession` 校对页；校对页可逐项编辑/删除/勾选，处理无效项/重复项/冲突；确认才写入 `courses` |
| 教务直连 | `ZhengWebScreen` WKWebView：入口原 WebVPN 门户、像素视口修正、同窗口 target=_blank/window.open、EnUES 加载页唤醒、工作台原生一次自动跳转、适配器 HTTP 域名白名单（`NSAllowsArbitraryLoadsInWebContent=false` + `NSExceptionDomains` huznu.edu.cn） |
| 文件/粘贴 | 支持 `.html/.htm` 正方课表 HTML、`.json` 备份（同样进校对）、管道分隔文本行；共享 `FieldAdapter`/`ZfTimetableParser`/`VisibleTextSanitizer` |
| BYO | `URLChatClient` 使用 URLSession + OpenAI Chat Completions；默认 DeepSeek `deepseek-flash`；只发送脱敏可见表格文本或所选单张图片（压缩为 JPEG/base64）；失败返回回退提示，可重试或改手动编辑 |
| 适配帮助 | `SettingsExtraViews` 生成脱敏报告（共享 `AdaptationReportBuilder`）并提供系统分享；截图需用户自行确认/打码，不上传 |
| 设置/备份 | 主题（跟随系统/浅/深）、课表间距、周起始日、第一周、学校名称、BYO 配置、JSON 导出/导入、版本管理、适配帮助与关于 |
| 小组件 | WidgetKit 两种：现在/下一节（时间线在课程起止/午夜刷新）+ 整周课表（时间线跨周/午夜刷新）；只读 App Group 快照，调度用共享 `ScheduleResolver` |

## 5. 关键共享桥

`SharedBridge`（package `com.enderman112.course.bridge`）向 Swift 提供不带 Kotlin 泛型的接口，包括：

- 配置：`adapterConfigs()`、`defaultSettings()`、`adapterConfig(byId:)`。
- 日期/周次：`courseInWeek`、`courseDates`、`dayOfWeek`、`weekForDate`、`canonicalWeeks`、`weekText`、`weeks()` 等。
- 课程与冲突：`findConflicts`、`findConflicts`（草稿 `Exclusion` 对象）、周/日视图过滤。
- 导入：`newSession(html/plain/backup/structured, previousCourses, periodCount, institutionName)`；`reviewSession`、`updateDraftCourse`、`removeDraftCourse`、`removeIssue`、`toggleValid`、`confirmImport`（仅在确认时返回待保存 `Course` 列表）、`discard`。
- BYO：`buildByoMessagesText/Image`、`parseByoResponse`、`byoConfig`、`applyByoApiKey`。
- 改编帮助：`buildAdaptationReport`；BYO 文本：`forByoApi`。
- 格式：`canonicalWeeks`、`weekSummary`、`periodClock` 等（避免 Swift 重写业务规则）。

Swift 侧 `Kmp.swift` 对 bridge 结果进行 DTO 转换；`Models.swift` 保持 `Course` 字段名与 Android `Course` 一一对应。所有跨桥调用在 `@MainActor` 上执行或只在 `AppModel` 中串行化，后台解析用 `Task.detached` 调用无状态 bridge 方法后再回主线程。

## 6. 分阶段结果

| 阶段 | 任务 | 结果 |
|---|---|---|
| P1 | `core` 迁为 `shared` KMP，替换 `java.time`/Jsoup，保留原包与 55 项 JVM 测试 | 完成：`:shared:jvmTest` 55/55；`:data:testDebugUnitTest` 12/12；Android `assembleDebug` 通过 |
| P2 | 导出 iOS framework；验证 arm64 设备与模拟器 target | 完成：`linkDebugFrameworkIosSimulatorArm64` 与 `linkDebugFrameworkIosArm64` 构建成功（框架位于 `shared/build/bin/.../debugFramework/Shared.framework`） |
| P3 | Xcode 工程生成器与 target/扩展/App Group/ATS 配置 | 完成：`iosApp/project.rb` 生成工程并成功 `xcodebuild`；App + Widget 编译链接通过 |
| P4 | SwiftUI 主流程：周/日、编辑、拖拽、冲突、多版本、设置、主题、间距、长文本 | 代码完成，静态构建、模拟器安装启动与导入成功；真机与 XCUITest 待补 |
| P5 | 统一导入/校对、文件/粘贴/备份、BYO、适配帮助、WKWebView 教务直连 | 模拟器真实教务登录、EnUES 自动跳转与课表导入验证通过；文件/粘贴/BYO 与真机待验收 |
| P6 | Keychain、App Group 快照、WidgetKit 两种微件、备份导出 | 代码完成并随 1.0.3 安装启动；Widget 时间线与 App Group 读写待实测 |
| P7 | CI（Android + iOS 静态构建）、README/PLAN 更新、Android 回归 | 完成：Android 测试/构建/lint 与 iOS 静态构建；CI 新增 ios job；文档已更新 |
| 延后 | 考试列表/倒计时/提醒、SwiftData、XCUITest、真机签名运行 | 考试/通知/SwiftData 按用户确认暂缓；AppIcon 已接入，1.0.3 已完成模拟器运行与真实登录导入验收；XCUITest/真机待补 |

## 7. 验证命令

```bash
./gradlew :shared:jvmTest :data:testDebugUnitTest :data:lintDebug :app:lintDebug :app:assembleDebug
# shared 55 tests / data 12 tests，0 failures；lint 0 errors；Debug APK 通过

./gradlew :shared:linkDebugFrameworkIosSimulatorArm64
GEM_PATH="$(ruby -e 'puts Gem.user_dir')" ruby iosApp/project.rb
xcodebuild -project iosApp/CourseTimetable.xcodeproj -scheme CourseApp \
  -configuration Debug -sdk iphonesimulator -destination 'generic/platform=iOS Simulator' \
  -derivedDataPath /tmp/course-ios-derived \
  FRAMEWORK_SEARCH_PATHS="$PWD/shared/build/bin/iosSimulatorArm64/debugFramework" \
  CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO \
  SKIP_SHARED_BUILD=1 ARCHS=arm64 ONLY_ACTIVE_ARCH=YES build
# ** BUILD SUCCEEDED **（CourseApp.app + CourseWidget.appex）
```

## 8. 待补验收与下一步

1. 继续用 Xcode 模拟器验收两个 Widget 添加/刷新、App Group 读写、三档间距、拖拽、多版本、校对页交互、文件选择、BYO 连接失败回退和 JSON 备份导入导出。
2. 在真实设备选择自己的 Team 与唯一 bundle/App Group；真机验证教务 WebVPN 登录 → 工作台 → 业务直通车 → 师院教务管理系统 → 课表读取/解析 → 校对 → 确认；全程不采集或记录账号、Cookie、完整会话 URL。
3. 补 XCTest（SettingsVersions、备份、BYO 回退、Schema 编解码）和 XCUITest；CI 的 ios job 增加 test（需先确保 runner 上有可用模拟器 runtime）。
4. 同步完善 iOS UI 细节与无障碍；在真机签名后补充物理设备验收。
5. 下一版再评估考试/倒计时/本地通知与 SwiftData 双容器方案，以及包含版本与作息的完整 JSON 备份格式。
