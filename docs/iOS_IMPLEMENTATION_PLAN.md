# iOS 原生版本实施计划（待确认）

> 状态：规划稿，尚未开始 iOS 代码实现。按用户要求，先完成仓库扫描与方案输出，确认后再实现可编译运行的 iOS MVP。
>
> 扫描基线：`main` 分支 `073557a`（本轮学校名称、卡片完整显示尚未提交）。
>
> 目标：SwiftUI 原生 App + KMP `XCFramework` 共享逻辑，复刻当前 Android 全部可用功能，并新增考试列表、考试编辑、考试倒计时与本地考试提醒。

## 1. 仓库与环境扫描结论

### 1.1 当前仓库

| 检查项 | 现状 | 对 iOS 的影响 |
|---|---|---|
| `shared/` 模块 | **不存在** | 需要新建或把现有 `core` 迁成 KMP |
| `core` 模块 | 纯 Kotlin/JVM（`kotlin("jvm")` + `java-library`），被 `data` 依赖 | 当前**不能**直接导出 iOS `XCFramework` |
| `core` 与 Android SDK 解耦 | 业务代码不依赖 Android SDK；但使用 `java.time` 和 Jsoup | 需替换为 KMP 可用的 `kotlinx-datetime` 与 Ksoup（或自研 HTML 解析） |
| 现有 Xcode 工程 | **不存在** `.xcodeproj` / `.xcworkspace` | 需要新建工程与共享 Scheme |
| `iosApp/` | 只有 `CourseApp.swift`、`ContentView.swift` 占位与 README | 不参与 Gradle、CI 与当前 Android 交付 |
| Android 功能规模 | 多课表版本、多作息版本、学校名称、完整卡片、三档间距、统一校对、两种小组件、BYO、JSON 备份 | iOS 需要全部对齐，并新增考试能力 |
| 考试/Exam | 共享层与 Android 目前均无 Exam 模型 | 需要先扩展共享层，再实现 SwiftData 与 UI |

`core` 已有、可直接成为 KMP `commonMain` 的资产（当前 55 项 JVM 测试覆盖）：

- 模型：`Course`、`PeriodTime`、`ScheduleType`
- 周次：`WeekSpec`、`WeekCalculator`
- 冲突：`ConflictDetector`
- 校对：`ImportModels`、`ImportReviewer`、`ImportCoordinator`
- 导入：`CourseLineParser`、`VisibleTextSanitizer`、`BackupCodec`
- 适配：`ZfAdapterConfig`、`ZfTimetableParser`、`AdaptationReportBuilder`
- BYO：`ByoModels`（含 `ByoRecognizer` 端口）、`ImportDraft`
- 设置与版本：`SettingsModels`、`SettingsVersions`、`SettingsRepository`
- 小组件排程：`WidgetSnapshot`、`WidgetSnapshotCodec`、`ScheduleResolver`
- 端口：`SettingsRepository`、`CourseRepository`、`ApiKeyStore`、`ByoRecognizer`

### 1.2 本机工具链

| 项 | 现状 |
|---|---|
| 系统 | macOS 27.4，arm64 |
| Xcode | `/Applications/Xcode.app`，Xcode 27.3（Build 27C47） |
| Swift | Swift 6.4.4 |
| iOS SDK | 已安装 iPhoneOS / iPhoneSimulator SDK（需在实施第一步用 `xcodebuild -showsdks` 固定具体版本） |
| CoreSimulator / `simctl` | **当前异常**：`xcrun simctl` 指向的 CoreSimulator 私有框架内 `simctl` 文件缺失，无法列出 runtime/device |
| Xcode 工程生成 | 未发现 `xcodegen`、`tuist`、`pod` 等项目生成工具 |
| Java | JDK 17.0.21 可用于 Gradle 与 Kotlin/Native 编译链 |

**结论**：iOS 实施第一件事是修复或重装 Xcode/CoreSimulator 以得到可用模拟器；另外要验证 Kotlin 2.5.0 的 Kotlin/Native 与 Xcode 27.3 / iOS SDK 27.x 的兼容性。如果官方兼容范围不覆盖，再决定升级 Kotlin 或固定使用兼容的 Xcode 工具链；不要盲目改工具链影响 Android 已通过的构建。

## 2. 目标架构与模块依赖

```mermaid
flowchart TD
    IOS["iosApp：SwiftUI + SwiftData + WidgetKit + Keychain + URLSession"]
    IOSW["WidgetExtension：WidgetKit"]
    SHARED["shared（KMP）：pure logic，导出 Shared.xcframework"]
    ANDAPP["Android :app：Compose / AppWidget"]
    ANDDATA["Android :data：Room / DataStore / Keystore / OkHttp"]
    SHARED --> IOS
    SHARED --> IOSW
    SHARED --> ANDDATA
    ANDDATA --> ANDAPP
    IOS --> GROUP["App Group 容器：SwiftData store"]
    IOSW --> GROUP
```

关键规则：

1. **同一套业务规则只有一份**：周次计算、冲突检测、统一校对模型、HTML/文本解析、BYO 结果解析、排程解析、备份编解码都在 `shared`；Swift 不复制规则。
2. **SwiftData 不直接持有 KMP 类型**：`@Model` 只放本地持久化字段；读取时映射成 KMP `Course`/`Exam` 再调用共享函数；写入统一经 `CourseStore` / `ExamStore`。
3. **所有导入统一走校对页**：适配器、文件、粘贴、BYO 都只生成内存草稿；用户确认前不创建/更新 SwiftData，确认后一次事务写入。
4. **主 App 与 Widget 通过 App Group 共享数据**：Widget Extension 自己创建 `ModelContainer`，与主 App 指向同一个 App Group 内的 SwiftData store URL；不能复用主 App 的容器实例，也不依赖后台刷新。
5. **UI 全部 SwiftUI**：不引入 Compose Multiplatform。

## 3. KMP 与 XCFramework 方案

### 3.1 模块命名决策（请确认）

扫描确认当前没有 `shared/`。推荐方案是把现有 `core` 迁为 KMP 并命名为 `:shared`：

- 目录：`core/` → `shared/`
- Gradle：`settings.gradle.kts` 的 `include(":core")` → `include(":shared")`；`:data` 依赖改为 `project(":shared")`
- Kotlin 包名保持 `com.enderman112.course.core.*` 不变，减少业务代码改动
- Android 单测命令由 `:core:test` 变为 `:shared:jvmTest`
- Framework 名：`Shared`，输出 `shared/build/XCFrameworks/release/Shared.xcframework`

若不想动 Android 模块路径，备选方案是保留 `:core` 目录和模块名，只把它改成 KMP，并用 `Shared.xcframework` 作为导出产物；但这样目录名与任务名仍是 `core`，与目标结构不一致。**默认按迁移为 `:shared` 执行，等待确认。**

### 3.2 源码集结构

```text
shared/
  build.gradle.kts
  src/
    commonMain/kotlin/com/enderman112/course/core/
      model/        Course, PeriodTime, Exam, ExamDraft, WeekSpec ...
      domain/       ConflictDetector, ExamReminderPolicy ...
      imports/      ImportModels / ImportReviewer / ImportCoordinator / CourseLineParser / ExamLineParser ...
      settings/     SettingsModels / SettingsVersions / SettingsRepository ...
      widget/       WidgetSnapshot / ScheduleResolver ...
      backup/       BackupCodec（课程 + 考试）
      zf/           ZfAdapterConfig / ZfTimetableParser（Ksoup）
      byo/          ByoModels / ByoPromptBuilder / ByoResultParser
      ports/        CourseRepository / SettingsRepository / ApiKeyStore / ByoRecognizer
    commonTest/kotlin/...      共享逻辑测试（从现有 core 测试迁入）
    jvmMain/kotlin/...         仅 JVM 需要的兼容代码（如有）
    iosMain/kotlin/...         仅 iOS 需要的桥接/导出辅助（尽量少）
  resources/adapters/          huznu_zf.json 等平台无关配置（各端打包）
```

### 3.3 迁移中要处理的 JVM 依赖

| 现状 | 目标 | 迁移要点 |
|---|---|---|
| `java.time.LocalDate/LocalDateTime/DayOfWeek` | `kotlinx-datetime`（最新稳定版 **0.9.1**；若 Kotlin 2.5 兼容性不足则固定 0.6.x 并记录原因） | 周次、周起始日、排程、快照时间全部改 KMP `LocalDate/LocalDateTime/DayOfWeek`；JVM 上现有行为由回归测试锁定 |
| Jsoup | Ksoup（最新稳定版 **0.2.6**，KMP） | `ZfTimetableParser` 的 CSS 选择器、`fieldLabels`、title 属性、表格解析逐项迁移；用现有真实结构夹具和合成夹具做 parity 回归 |
| `java.net`/OkHttp 在 `data` | 不进入 `shared` | `shared` 只保留 `ByoRecognizer` 端口与结果解析；Android 用 OkHttp，iOS 用 `URLSession` 实现客户端与端口 |
| Android Keystore | 不进入 `shared` | `ApiKeyStore` 端口保留；iOS 用 Keychain 实现 |
| Room / DataStore | 不进入 `shared` | 保留 `CourseRepository`/`SettingsRepository` 端口；iOS 用 SwiftData 实现 |

### 3.4 Gradle 导出配置（草案）

```kotlin
// shared/build.gradle.kts
plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.kotlinSerialization)
}

kotlin {
    jvmToolchain(17)
    jvm()
    listOf(
        iosX64(),
        iosArm64(),
        iosSimulatorArm64(),
    ).forEach { target ->
        target.binaries.framework {
            baseName = "Shared"
            isStatic = true
            binaryOption("bundleId", "com.enderman112.course.shared")
        }
    }
    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.datetime)
            implementation(libs.ksoup)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}
```

导出命令（任务名以 `./gradlew :shared:tasks --all` 实际输出为准）：

```bash
./gradlew :shared:assembleSharedReleaseXCFramework
# 产物：shared/build/XCFrameworks/release/Shared.xcframework
```

Xcode 集成方式：

- App 与 Widget 都以静态 `Shared.xcframework` 链接；Release 使用上面的生成物。
- 日常调试可在 Xcode Build Phase 调用 Gradle 的 `embedAndSignAppleFrameworkForXcode`，避免手动拷贝；同时提供纯 XCFramework 的 CI 构建路径。
- 构建脚本固定 `JAVA_HOME`、Gradle 用户目录；Xcode 通过 `Framework Search Paths` / `OTHER_LDFLAGS` 或 SPM binary target 引入。推荐先生成 `.xcodeproj` 并提交，避免要求每位开发者安装 XcodeGen；若采用 XcodeGen，则提交 `project.yml` 并锁定生成器版本。

### 3.5 Android 回归保护

- 迁移 `:shared` 后先跑 Android 全量：`:shared:jvmTest`、`:data:testDebugUnitTest`、`:app:testDebugUnitTest`、`:data:lintDebug`、`:app:lintDebug`、`:app:assembleDebug`。
- Android 现有 55 项 core + 12 项 data 测试必须在新模块下等价通过；测试名称保持可追踪。
- 共享配置从 `app/src/main/assets/adapters/` 迁到 `shared` 资源，Android 的 `AdapterConfigSource` 改为从共享资源加载；iOS `Bundle.main` 读取同一份配置，避免两端各改一份。

## 4. SwiftData / KMP 映射表

| KMP 共享类型 | Swift 侧 | SwiftData `@Model` / 存储 | 说明 |
|---|---|---|---|
| `Course` | `CourseDTO`（Adapter 映射） | `CourseRecord` | `id: Int64`、`name/teacher/room/note/colorArgb/dayOfWeek/startPeriod/endPeriod/weeks/scheduleType/origin*`；归属 `timetableId` 放到 SwiftData 模型，不塞进共享 `Course` |
| `TimetableProfile` | `TimetableProfileDTO` | `TimetableVersionRecord` | `id/name/schoolName/semesterName/firstWeekStart/weekStart`；`firstWeekStart` 以 ISO 字符串持久化，映射成 KMP `LocalDate` |
| `PeriodSchedule` / `PeriodTime` | `PeriodScheduleDTO` | `PeriodScheduleRecord` + `[PeriodTimeRecord]` 关系 | 节次编号从 1 连续；当前作息 id 与当前课表 id 保存在 `AppSettings` |
| `AppSettings` | `AppSettingsDTO` | `AppSettingsRecord` 或 App Group JSON（当前生效 id、主题、间距、BYO 非敏感配置） | 设置与数据需在一个逻辑写入口协调；API Key 不进 SwiftData |
| `ImportDraft` / `ImportIssue` / `ImportConfirmation` | `ImportReviewModel` | 不落盘（校对是内存态） | 确认后由 `CourseStore`/`ExamStore` 写入；App 被回收时草稿丢失，语义与 Android 一致 |
| `Exam`（新增） | `ExamDTO` | `ExamRecord` | 建议字段：`id`、`courseId?`、`name`、`startAt`、`endAt`、`location`、`seat`、`note`、`colorArgb`、`reminderMinutes`、`isEnabled`；无成绩字段 |
| `ExamDraft`（新增） | `ExamReviewModel` | 校对页内存态 | 与课程共用一次校对确认流程 |
| `WidgetSnapshot` | 可选：仅供排程测试 | App Group SwiftData store | iOS Widget 直接使用 App Group 中 SwiftData 记录；`ScheduleResolver` / `ExamReminderPolicy` 共享纯函数生成时间线条目 |
| `Backup`（课程 + 考试） | `BackupDTO` | 文件 JSON | 复用扩展后的 `BackupCodec`；导出/导入往返测试需校验字段一致 |

持久化规则：

- `CourseStore` / `ExamStore` 是唯一写入口，内部用 `ModelContext` 事务；视图、导入、手动编辑、校对确认只能调 Store。
- 从 `CourseRecord` 映射为 KMP `Course` 后再调用 `WeekSpec`、`WeekCalculator`、`ConflictDetector`、`ImportReviewer`。
- SwiftData 容器配置（主 App 与 Widget 各建一个）：

```swift
ModelConfiguration(
    schema: Schema([CourseRecord.self, TimetableVersionRecord.self,
                    PeriodScheduleRecord.self, PeriodTimeRecord.self,
                    ExamRecord.self, AppSettingsRecord.self]),
    url: groupStoreURL,
    cloudKitDatabase: .none
)
```

- App Group 例：`group.com.enderman112.course`（实际 bundle id / 开发团队需确认）。首次启用 App Group 时，如旧版本已有主 App Documents 中的 store，先做一次迁移/拷贝，避免切到 Group 容器后数据看起来“丢失”。
- Widget Extension 不持有主 App 的 `ModelContainer` 引用；自己创建容器并只读查询。

## 5. iOS App 目录结构

```text
iosApp/
  CourseApp.xcodeproj/                  （或 project.yml + 生成的 xcodeproj）
  Config/
    Debug.xcconfig / Release.xcconfig
    Info.plist
  CourseApp/
    App/
      CourseApp.swift                   @main，ModelContainer 注入
      DependencyContainer.swift
      AppRouter.swift
    Models/
      SwiftDataModels.swift             @Model 定义（不含 KMP 类型字段）
      AppGroupStore.swift               容器 URL、首次迁移
      CourseStore.swift / ExamStore.swift
      KMPAdapters.swift                 Course/Exam/Period DTO 双向映射
    Features/
      Timetable/
        TimetableView.swift             周/日切换、周次导航、间距菜单
        WeekGridView.swift              七列同屏、冲突分栏、完整教室/备注卡片
        DayScheduleView.swift
        CourseEditorView.swift          新增/编辑/删除、周次、调补课字段、冲突提示
      Import/
        ImportHomeView.swift
        ImportReviewView.swift          校对、逐项编辑/删除、去重/冲突提示、确认落库
        AdaptationHelpView.swift
        WebLoginView.swift              WKWebView + 学校入口/导航白名单
      Exam/
        ExamListView.swift
        ExamEditorView.swift
        ExamCountdownView.swift
      Settings/
        SettingsView.swift
        TimetableVersionsView.swift
        PeriodSchedulesView.swift
        ByoConfigView.swift
        SettingsSupportViews.swift
    Services/
      KeychainService.swift
      ImportService.swift
      AIService.swift                   URLSession + OpenAI Chat Completions + 严格 JSON Schema
      ExamReminderScheduler.swift       UNUserNotificationCenter 排期/取消
      NotificationPermissionService.swift
      FileService.swift                 fileImporter / fileExporter
      WidgetSyncService.swift           WidgetCenter.shared.reloadAllTimelines()
    Resources/
      Assets.xcassets
  WidgetExtension/
    WidgetBundle.swift
    NowNextWidget.swift
    WeekGridWidget.swift
    ExamWidget.swift
    TimelineProviders.swift
    WidgetModelContainer.swift
  Tests/
    SharedSmokeTests.swift              KMP 周次/冲突/导入映射
    ImportReviewStoreTests.swift        确认前不写 SwiftData
    ByoFallbackTests.swift
    ExamReminderTests.swift
    WidgetContainerTests.swift          App Group 容器创建/查询
    BackupRoundTripTests.swift          JSON 导出/导入课程+考试
```

所有 View 通过轻量 Swift Adapter/Repository 间接调用 KMP；不允许 View 直接 `import Shared` 后散落调用。

## 6. 功能对齐矩阵

| 能力 | Android 现状 | iOS 实现方案 | 共享逻辑 | 阶段 |
|---|---|---|---|---|
| 周/日视图 | 有，七列同屏，三档间距 | SwiftUI `LazyVGrid`/自定义 Grid，固定头部，横向等分 7 列；紧凑档一屏 12 节 | 周次、排序、冲突 | P2/P3 |
| 课程卡片 | 教室/备注完整显示，自动高度，教师可省略 | SwiftUI 卡片同样自适应高度、完整 `@room` 与 note，长标题缩放；可后续加独立详情页 | DTO | P3 |
| 新增/编辑/删除课程 | 有 | `CourseEditorView` + `CourseStore` | 周次解析、冲突检测 | P3 |
| 拖拽改课与冲突 | 长按拖动，弹冲突确认 | SwiftUI 长按拖拽/`DropDelegate`；冲突弹窗复用 `ConflictDetector` 结果 | 冲突检测 | P3 |
| 调课/补课基础字段 | 有 | 表单映射 `scheduleType` + `origin*` | 模型/校验 | P3 |
| 多课表版本 | 有，含 schoolName | `TimetableVersionsView` + `TimetableVersionRecord`；新建空白/复制当前（事务深拷贝）/编辑/切换/删除；删除当前选择相邻版本 | `SettingsVersions` 规则移植到共享层并用 JVM + iOS 测试 | P2/P4 |
| 多作息版本 | 有，节数约束 | `PeriodSchedulesView`；编辑当前/新建/复制/切换/删除时若当前课表 `max endPeriod` 超限则拒绝；编号规范化 | `SettingsVersions` | P2/P4 |
| 学校名称 | 适配器解析后回填，可编辑，首页显示 | 共享 `ZfTimetableParser` 产出 `institutionName`；确认导入成功后回填当前版本；版本编辑页可改；首页复用同一标题逻辑（Swift 仅展示） | parser + `SettingsVersions` | P1/P3 |
| 节次作息/周起始日/主题/间距 | 有 | SwiftUI 设置页；主题 `ColorScheme` 偏好；间距枚举 `TimetableSpacing` | settings 模型 | P4 |
| 统一导入校对 | 有，预览不落库 | 所有入口生成 `ImportDraft` → `ImportReviewView`（课程+考试）；确认后 `CourseStore`/`ExamStore` 事务写入；无效/重复/冲突展示和逐项编辑 | `ImportReviewer` / `ImportCoordinator` | P5 |
| 教务适配器/直连 | 正方教务；WebVPN→业务直通车选择页；HTTP 白名单 | `WKWebView` + 适配器 JSON；`WKNavigationDelegate` 限制 scheme/白名单；`NSAppTransportSecurity` 仅对允许 HTTP 的校内域名开例外；同窗口处理 target=_blank/window.open、视口修复、hash 一次性自动跳转、会话过期不循环 | 解析器/config、sanitizer | P5 |
| 文件导入/粘贴 | 有 | `fileImporter` 读 HTML/文本备份；粘贴板文本；解析后进入同一校对页 | `CourseLineParser`、`ZfTimetableParser` | P5 |
| BYO API | DeepSeek 默认 / 自定义 OpenAI 兼容；Keystore；文本/截图；失败回退 | `SecureField` + Keychain（kSecClassGenericPassword, `.whenUnlocked`）；`URLSession` 调 Chat Completions；严格 JSON Schema 输出 `{courses, exams}`；只发脱敏后可见表格文本或一张用户选择截图；错误立即回退手动编辑、可重试 | `ByoModels` / prompt / result parser / fallback flow | P4/P5 |
| 适配帮助 | 有 | 生成脱敏 HTML/截图/系统类型/说明，调用系统分享提交；不保存敏感信息 | `AdaptationReportBuilder`、sanitizer | P5 |
| JSON 导出/导入 | 当前课表备份（课程） | `fileExporter`/`fileImporter`；共享 `BackupCodec` 扩展为课程 + 考试；导入同样走校对页；往返测试 | `BackupCodec` | P4/P6 |
| 考试列表/编辑/倒计时 | 尚无 | `ExamListView`（按日期分组、倒计时）、`ExamEditorView`（名称/关联课程/起止时间/地点/座位/备注/提醒）；SwiftData `ExamRecord` | 新增 `Exam`、时间/提醒规则 | P6 |
| 考试本地通知 | 尚无 | `UNUserNotificationCenter` 按考试开始前偏移排期；编辑/删除/完成/考试过去时取消旧通知并重排；权限被拒时在 UI 明示，不影响数据 | `ExamReminderPolicy` 纯逻辑 | P6 |
| 课表/考试小组件 | 现在/下一节、整周课表 | WidgetKit：现在/下一节、整周课表、考试小组件；主 App 与 Widget 共用 App Group SwiftData store；Timeline 以课程起止、午夜、考试开始/提醒点为 entry，覆盖离线与 App 被杀；设置提供“显示下一场考试”开关（默认开） | `ScheduleResolver`、`ExamReminderPolicy` | P7 |

## 7. 关键数据与接口设计（草案）

### 7.1 共享新增接口

```kotlin
// shared commonMain 新增/扩展
@Serializable data class Exam(
    val id: Long = 0,
    val courseId: Long? = null,
    val name: String,
    val startAtEpochMs: Long,
    val endAtEpochMs: Long,
    val location: String = "",
    val seat: String = "",
    val note: String = "",
    val colorArgb: Long,
    val reminderMinutes: Int = 30,
    val reminderEnabled: Boolean = true,
)

@Serializable data class ExamDraft(
    val exam: Exam,
    val sourceLabel: String,
    val institutionName: String = "",
)

// ImportDraft 扩展 exams: List<ExamDraft> = emptyList()
// Backup 扩展 exams: List<Exam> = emptyList()
// ByoImportRequest/Result 扩展 exams 解析
// ScheduleResolver / ExamReminderPolicy: 纯函数生成 widget 条目与通知时间
```

实际字段在实现前与用户确认；默认假设“考试不涉及成绩查询”，提醒偏移支持多选（如 10/30/60 分钟/1 天）。

### 7.2 iOS 核心接口

```swift
protocol CourseStore {
    func courses(for timetableID: Int64) throws -> [CourseDTO]
    func save(_ course: CourseDTO, timetableID: Int64) throws
    func delete(id: Int64) throws
    func replace(with courses: [CourseDTO], timetableID: Int64) throws
    func copyCourses(from: Int64, to: Int64) throws
}

final class KeychainService {
    func saveAPIKey(_ key: String, account: String) throws
    func retrieveAPIKey(account: String) throws -> String?
    func deleteAPIKey(account: String) throws
}

protocol ExamReminderScheduling {
    func reschedule(exams: [ExamDTO]) async throws
    func cancelAll() async
}
```

- Keychain：`kSecAttrAccessibleAfterFirstUnlock` 或 `.whenUnlocked`？按需求固定为 **`.whenUnlocked`**；后台小组件不需要读取 API Key。
- BYO 截图只允许 `PhotosPicker` 选择 1 张；不保存原图到相册/日志。
- 学校入口配置：复用 `huznu_zf.json`，字段与 Android 保持一致；`academicEntryUrl` 仍为 `https://mh.huznu.edu.cn/application-center`。iOS 端 ATS 例外仅对 `huznu.edu.cn` 子域开明文，其他保持 HTTPS。

## 8. 分阶段任务与验收

| 阶段 | 内容 | 验收 |
|---|---|---|
| P0 工具链与工程骨架 | 修复 CoreSimulator/`simctl`；确定 Xcode/Swift/Kotlin 兼容版本；创建/生成 Xcode 工程与 Scheme；配置 App Group entitlement、Bundle ID 占位 | `xcodebuild -showsdks`、`simctl list` 正常；空 SwiftUI App 能在 iOS 18+ 模拟器编译运行 |
| P1 共享层 KMP 化 | `core` → `shared`（或保留模块名备选），`commonMain/jvmMain/iosMain`；`java.time` → `kotlinx-datetime`，Jsoup → Ksoup；迁移适配器资源；导出 `Shared.xcframework` | Android 全量测试/lint/build 仍绿；`:shared:iosSimulatorArm64Test` 通过；XCFramework 可被 Swift 空工程 import 并完成冒烟调用 |
| P2 SwiftData 与适配层 | `CourseRecord`、`TimetableVersionRecord`、`PeriodScheduleRecord`、`ExamRecord`、`AppSettingsRecord`；Store；App Group 容器；KMP DTO 映射；首次容器迁移 | SwiftData 单测/Store 测试通过（含确认前不写库）；Widget 容器可创建与查询 |
| P3 课表与编辑器 UI | 周/日视图、七列同屏、三档间距、完整教室/备注卡片与长标题、周次导航、课程编辑器、拖拽/冲突弹窗、调课/补课 | 模拟器可完成手动增删改、拖拽冲突、周次与学校名称展示；Swift 冒烟测试通过 |
| P4 多版本与设置 | 课表版本、作息版本、学校名称、节次、周起始日、主题、间距、备份导出/导入课程（后续扩展考试） | 共享版本规则测试在 iOS 侧通过；模拟器可新建/复制/切换/删除版本并保持课程隔离 |
| P5 导入与 BYO | 导入入口、校对页、适配器 WKWebView、文件/粘贴、BYO（Keychain + URLSession + 严格 JSON Schema + 失败回退）、适配帮助 | 预览确认前不写库、确认后写入；BYO 失败回退手动编辑测试；模拟器验证无凭据发送（请求体测试） |
| P6 考试与通知 | 考试列表、编辑、倒计时、Exam 导入、JSON 备份课程+考试、`UNUserNotificationCenter` 排期/取消 | 考试通知排期/取消测试；JSON 往返一致；模拟器手动创建考试并收到/取消本地通知（需权限） |
| P7 WidgetKit | 三种小组件（现在/下一节、整周课表、考试）与时间线；App Group ModelContainer；显示下一场考试开关 | Widget 可在模拟器添加；断网/杀 App 仍读本地；容器查询测试通过；深色/浅色与紧凑档检查 |
| P8 CI 与发布 | GitHub Actions macOS 工作流（XCFramework + xcodebuild test/build）、文档、已知限制、交付清单 | Android CI 不回归；iOS 模拟器 build/test 全绿；README 与计划状态更新 |

## 9. 测试清单

共享逻辑（`shared/commonTest`，JVM 与 iOS 模拟器目标都跑）：

- 周次解析与单双周（原 `WeekSpecTest`）
- 周次计算与周起始日（原 `WeekCalculatorTest`）
- 冲突检测（原 `ConflictDetectorTest`）
- 导入预览不落库、确认写入、无效项跳过、提交复校（原 `ImportPreviewTest`，确认回调改成跨平台接口）
- 正方解析器学校名称、课节、周次、表格/列表夹具（原 `ZfTimetableParserTest`）
- 设置版本规则与学校名称（原 `SettingsVersionsTest`）
- 可见文本脱敏与 BYO 回退流程（原 `VisibleTextSanitizerTest`、`ByoImportFlowTest`）
- 新增：Exam 提醒时间计算、备份课程+考试往返、BYO JSON Schema 解析

Swift 侧（XCTest / Swift Testing）：

- KMP 调用冒烟：周次判断、冲突检测、`Course`/`Exam` DTO 映射
- 校对页确认前不写入 SwiftData；确认后课程/考试正确入库
- BYO 失败（无 Key、网络错误、空结果）回退手动编辑
- 考试通知排期、编辑重排、删除取消
- Widget 读取 App Group SwiftData store：容器可创建、可查询、无数据不崩溃
- JSON 导出/导入（课程 + 考试）往返一致
- 设置/版本 UI 单元测试按需要追加，不把 UI 逻辑塞进 View

## 10. 明确的前置阻塞与确认点

1. **CoreSimulator 损坏**：当前 `xcrun simctl` 无法运行且无模拟器 runtime。需要先修复/重装 Xcode 或 Command Line Tools 以得到可用模拟器；否则只能做到编译 `XCFramework` 与 `xcodebuild build`，无法完成运行/Widget 验收。
2. **Kotlin 2.5.0 + Xcode 27.3 兼容性**：实施前先用 Kotlin/Native 编译一个空 iOS target 验证；若 Kotlin 2.5.0 不支持该 Xcode/iOS SDK，需要先确定升级 Kotlin 或降级 Xcode 的方案。
3. **Apple 开发者签名与 App Group**：真机/部分模拟器功能依赖可用的 Team、Bundle ID 与 App Group entitlement；需要用户提供/在 Xcode 中选择自己的 Team。计划中用占位 `com.enderman112.course` 与 `group.com.enderman112.course`。
4. **模块命名**：是否接受把 `core/` 迁移为 `shared/` 并改 Gradle 模块名 `:shared`（Android 代码包名不变），还是保留 `:core` 只导出 `Shared.xcframework`。
5. **考试字段与提醒默认值**：当前计划假设考试字段为名称、关联课程、开始/结束时间、地点、座位、备注、颜色、提醒开关/提前分钟；不包含成绩、考场照片等。若需要多个提醒偏移或考试地点/座位展示细节，请在确认时补充。
6. **首期范围**：按用户要求先复刻 Android 全部可用功能并新增考试；如果希望先做“能编译运行的最小 iOS MVP”，可在确认时缩小到课表 + 导入校对 + 小组件，考试与 BYO 放后续阶段（当前计划全部包含，按阶段交付）。
7. **真实教务账号验证**：iOS 端 WebView 登录同样不使用自动化账号；真实登录后的业务直通车/教务选择页与课表读取需用户在模拟器/真机手工确认，不收集凭据。
8. **CI macOS Runner**：GitHub Actions 是否能提供 Xcode 27.3 / iOS 18+ runtime 需在 P0 确认；不足时用固定版本 Xcode 或 self-hosted runner，Android CI 保持现有 ubuntu 流程。

## 11. 交付边界（确认后实施）

- 所有 UI 用 SwiftUI 原生；不引入 Compose Multiplatform。
- `shared` 只放共享纯逻辑与端口，不依赖 Android/iOS SDK；Swift 侧不复制周次/冲突/解析/校对规则。
- 任何导入结果（课程或考试）都先进入统一校对页，确认前不写 SwiftData。
- API Key 仅存 Keychain (`kSecClassGenericPassword`, `.whenUnlocked`)；不进入 SwiftData、备份、小组件快照或日志。
- 小组件时间线以本地数据变化点生成，断网/App 被杀后仍能读取 App Group 本地数据；不依赖联网刷新作为正确性链路。
- 每个阶段交付：实现、可运行构建/测试、文档更新、已知限制/阻塞说明；不得声称未执行的 iOS 构建/测试已通过。

---

**等待确认**：确认以上方案（尤其第 10 节 1-6 项）后，按 P0 → P8 实施，并在每个阶段给出可复现的构建与测试结果。
