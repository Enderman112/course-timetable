# 课表（Course）

> 源码仓库：[Enderman112/course-timetable](https://github.com/Enderman112/course-timetable)（私有） ·
> 公开发布与下载：[Enderman112/course-timetable-releases](https://github.com/Enderman112/course-timetable-releases)

[![Release](https://img.shields.io/github/v/release/Enderman112/course-timetable-releases?display_name=tag)](https://github.com/Enderman112/course-timetable-releases/releases)

一个纯净、离线优先、导入可靠的 Android + iOS 课表 App。支持周/日视图、手动增删改、拖拽调课与冲突提示、统一预览校对流程、正方教务适配、BYO API 识别、本地 JSON 备份、多套课表版本与多套作息版本（新建、复制、编辑、切换、删除），以及只读本地快照的桌面小组件。每个课表版本可保存学校名称并在首页标题展示；Android 支持从 GitHub Release 应用内检查、下载并验证更新包。核心模型、周次、冲突、导入校对、解析与设置版本规则统一放在 KMP `shared` 模块，由 Android 和 iOS 共同使用。

> **当前验证状态**：KMP `:shared` 的 55 项 JVM 单测、`:data` 的 12 项 Android 单测、`:app` 的 9 项更新检查/下载/校验单测通过，Android Debug/Release APK 构建与 `:data:lintDebug`、`:app:lintDebug`（0 errors）通过；iOS `CourseApp` + `CourseWidget` 已在 Xcode 27.3 / iOS Simulator SDK 27.3（arm64）下完成静态编译与链接（`BUILD SUCCEEDED`）。**Android 17（API 37）模拟器**已人工验收周/日视图、课程增删改、时间/拖拽冲突、三档间距与七列同屏、长教室/长备注完整显示、多课表与多作息版本、学校名称、导入预览/确认、主题、教务 WebView 门户/登录/EnUES 自动跳转、校内 HTTP 白名单与两种桌面小组件；应用内更新检查/下载/哈希校验已有 9 项 app 单测，完整安装交接由用户自测。**iOS 端**实现了 SwiftUI 课表/日视图、课程编辑、统一导入校对、文件/粘贴/BYO/教务 WebView、多课表与多作息、JSON 备份、Keychain、适配帮助、App Group 快照和“现在/下一节”+“整周课表”WidgetKit 扩展；Android 与 iOS 均已接入 Flat B 应用图标。1.0.2 起源码仓库为私有，发布产物与应用内更新源为公开仓库 `Enderman112/course-timetable-releases`。本机 CoreSimulator 工具损坏，尚未做 iOS 运行时/真机验收，也尚未完成真实教务账号登录后的课表读取验收。[已知限制](#已知限制)列出了当前边界。

## 功能

- **首页**：周视图 / 日视图；周视图始终将周一至周日七列同屏显示，提供紧凑 / 标准 / 宽松三档间距（在首页右上角或设置中切换），紧凑档在 448×997dp 模拟器上可一屏显示 12 节；上一周、下一周、回到本周；网格内课程按真实节次时间定位；当前课程与下一节课标记；点按课程编辑；长按课程进入拖拽移动，遇到冲突时先弹出冲突详情再决定是否移动。课程卡片按内容自适应高度，教室和备注完整换行展示，教师等次要信息不强制全部显示；首页标题优先显示当前课表版本的学校名称（为空则显示“课表”），超长时自动缩小字号。
- **课程编辑**：课程名、教师、教室、备注、颜色、星期、起止节次、周次（单/双周、多段、如 `1-8,10-16双`、`1-3周(单),4-6周`）；调课/补课类型及原课周次、原课星期、原课节次。
- **统一导入**：教务直连、文件导入、粘贴文本、用户 API 识别、手动添加五种入口；所有解析/识别结果只生成内存草稿，先进入校对页，用户确认后才写入数据库。
- **校对页**：课程列表、无效项、重复项、时间冲突；逐项修改/删除、勾选要导入的课程；替换现有课表需二次确认；确认前不写库。
- **教务适配器**：湖州师范大学正方教务（表格页 + 列表页）。登录方式、原门户入口、教务深层入口、课表页标记、第一周起始日、登录页选择器、字段标签均在配置中，解析器不包含学校硬编码；教务直连先进入学校选择子页。
- **适配帮助**：为未适配学校生成脱敏后的 HTML + 系统类型 + 页面说明，可选附带用户确认过的截图，由用户通过系统分享面板提交；App 不自动上传。
- **BYO API**：兼容 OpenAI Chat Completions；默认 DeepSeek `https://api.deepseek.com` + `deepseek-flash`；可配置自定义 `baseUrl` / `apiKey` / `model`。只发送可见课表表格文本或用户选择的一张截图，失败可重试或回退手动编辑。
- **设置**：课表版本、学期名称、第一周起始日、周起始日、主题、课表间距、作息版本、节次作息、BYO API、JSON 备份导出/导入、适配帮助、检查更新。
- **应用内更新（Android）**：App 启动时静默检查 GitHub 最新正式 Release，也可在设置 → 检查更新手动检查。发现更高版本后显示版本号、更新说明、APK 大小与 SHA-256 校验值；用户确认后在应用内下载，校验 SHA-256、APK 包名、更高 versionCode 与当前安装签名，再交给系统安装器完成覆盖安装。未授予“安装未知应用”权限时引导到系统设置并可在返回应用后继续安装。只接受公开仓库 `Enderman112/course-timetable-releases` 的正式 Release，忽略 draft / pre-release；不下载 IPA，不绕过系统安装确认。iOS 当前通过源码 / TestFlight / App Store 升级，不在应用内检查 GitHub APK。
- **多课表版本**：每个版本独立保存名称、学校名称、学期名称、第一周起始日、每周起始日与全部课程；支持新建空白课表、复制当前课表（复制课程并立即切换，原版不变）、编辑、切换使用、删除。设置页中的学期/周设置修改**当前课表版本**；删除当前版本时自动切到相邻版本，并校验目标节次能容纳全部课程。首页、周/日视图和两种桌面小组件都跟随当前版本。
- **多作息版本**：每套作息独立保存名称与全部节次起止时间；支持新建、复制、编辑、切换、删除。当前作息用于周/日视图、课程编辑器、导入预览的节数限制和小组件快照。编辑当前作息、新建并启用、切换或删除当前作息时，若当前课表的课程超出目标作息节数，会明确拒绝并提示先调整课程或选择更长的作息。
- **桌面小组件**：原生 `AppWidgetProvider` + `RemoteViews`，提供两种类型：**现在/下一节**（4×2，显示当前课程、下一节课和周次）与**整周课表**（4×4，按星期起始日展示周一至周日 × 全部节次的整周网格；当前周有效课程显示在对应星期与节次，同格多课以 `/` 合并名称并延续到结束节）。两者都只读本地快照，不发起网络请求。

## 模块依赖

```mermaid
flowchart TD
    IOS["iosApp：SwiftUI App + WidgetKit<br/>AppModel / Keychain / JSON 快照"]
    APP["app：Compose Material 3 / ViewModel / AppWidget / Hilt 入口"]
    DATA["data：Android 适配库<br/>Room / DataStore / Keystore / OkHttp / 文件与图片"]
    SHARED[":shared：Kotlin Multiplatform<br/>JVM + iosArm64 + iosSimulatorArm64"]
    ASSET["AdapterCatalog / huznu_zf.json<br/>学校入口、第一周、选择器、字段映射"]
    ROOM[(Room `courses`)]
    DS[(DataStore `settings`)]
    KEY["Android Keystore<br/>EncryptedSharedPreferences"]
    SNAP[(SharedPreferences<br/>`widget_snapshot`)]
    WIDGET["AppWidgetProvider / AlarmManager / BootReceiver"]
    NET["OkHttp BYO 客户端"]
    WEB["WebView 教务直连"]
    IOSFILES[(App Group 文件<br/>courses / settings.json)]
    WKWIDGET["WidgetKit TimelineProvider"]

    IOS --> SHARED
    IOS --> IOSFILES
    WKWIDGET --> IOSFILES
    WKWIDGET --> SHARED
    APP --> SHARED
    APP --> DATA
    APP --> WEB
    APP --> WIDGET
    DATA --> SHARED
    DATA --> ASSET
    DATA --> ROOM
    DATA --> DS
    DATA --> KEY
    DATA --> NET
    WIDGET --> SNAP
    WIDGET --> SHARED
    SHARED --> M["模型 / 周次计算 / 冲突检测"]
    SHARED --> IMP["ImportCoordinator / Reviewer / Parser / BYO / 脱敏"]
    SHARED --> W["ScheduleResolver / WidgetSnapshotCodec"]
    SHARED --> BAK["CourseBackupCodec"]
    SHARED --> VER["多课表 / 多作息设置规则"]
    SHARED --> ZF["ZfAdapterConfig + ZfTimetableParser"]
```

编译依赖是 `:app → :data → :shared`，iOS 的 App 与 Widget 链接同一个 `Shared.framework`；`:app` 与 `:data` 也直接使用共享模型和端口。`ImportCoordinator` 只依赖 `ImportStore` 接口，`:data` 中的 `RoomCourseRepository` 负责 Room 事务写入；iOS 通过 `AppModel` + `@MainActor` 状态与 App Group JSON 文件实现同一套“预览 → 校对 → 确认后保存”语义。Room、DataStore、Keystore、OkHttp 与 Android 文件/图片适配留在 `:data`；iOS 的平台实现（Keychain、URLSession、WKWebView、文件导入、WidgetKit 等）在 `iosApp/`。Hilt 绑定由 `:data` 的 `DataModule` / `BindingsModule` 提供，Android UI 状态集中在 `AppViewModel`；跨平台桥接见 `shared/src/commonMain/kotlin/com/enderman112/course/bridge/SharedBridge.kt`。

## 目录结构

```text
Course/
├── app/
│   ├── build.gradle.kts
│   ├── proguard-rules.pro
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── assets/adapters/huznu_zf.json
│       ├── java/com/enderman112/course/
│       │   ├── AppViewModel.kt           # 状态入口：课程、导入会话、BYO、设置
│       │   ├── CourseApp.kt / MainActivity.kt
│       │   ├── ui/                       # 周/日视图、编辑器、导入校对、设置、版本管理、帮助
│       │   └── widget/                   # Provider、快照同步、闹钟、广播
│       └── res/                          # 主题、组件布局、图标
├── shared/                                 # KMP：jvm + iosArm64 + iosSimulatorArm64
│   ├── build.gradle.kts                    # kotlinx-datetime 0.9.1、Ksoup 0.2.6、静态 framework "Shared"
│   └── src/
│       ├── commonMain/kotlin/com/enderman112/course/core/
│       │   ├── model/                      # Course、PeriodTime、WeekSpec、WeekCalculator（kotlinx-datetime）
│       │   ├── domain/ConflictDetector.kt
│       │   ├── imports/                    # ImportModels/Coordinator/Reviewer、文本解析与脱敏、适配报告
│       │   ├── zf/                         # ZfAdapterConfig、ZfTimetableParser、Ksoup 可见文本提取
│       │   ├── widget/                     # WidgetSnapshot 与 ScheduleResolver
│       │   ├── data/BackupCodec.kt
│       │   ├── repository/CourseRepository.kt
│       │   ├── settings/                   # AppSettings、TimetableProfile、PeriodSchedule、SettingsVersions
│       │   ├── security/ApiKeyStore.kt
│       │   ├── byo/ByoModels.kt            # ByoRecognizer 端口、ByoImportFlow
│       │   ├── adapter/AdapterCatalog.kt   # 内置 huznu_zf.json 入口配置（避免移动端文件读取差异）
│       │   └── bridge/SharedBridge.kt      # Swift 友好桥：DTO、周次/冲突/校对/解析/适配报告
│       ├── commonMain/resources/adapters/  # huznu_zf.json
│       └── commonTest/kotlin/              # 55 项 JVM 单测（周次、冲突、导入不落库、解析、快照、备份、BYO、版本）
├── data/                                   # Android 适配库
│   ├── build.gradle.kts
│   └── src/
│       ├── main/AndroidManifest.xml
│       ├── main/java/com/enderman112/course/data/
│       │   ├── db/                        # Room AppDatabase、CourseDao、CourseEntity、Migrations
│       │   ├── repository/RoomCourseRepository.kt
│       │   ├── settings/DataStoreSettingsRepository.kt
│       │   ├── security/KeystoreApiKeyStore.kt
│       │   ├── adapter/AdapterConfigSource.kt
│       │   ├── importing/                 # ImportFileReader、ImagePreparer
│       │   ├── byo/OpenAiCompatibleByoRecognizer.kt
│       │   └── di/DataModule.kt           # Hilt 绑定与提供
│       └── test/java/                     # 12 项：OkHttp MockWebServer 客户端测试、多版本设置与序列化测试
├── iosApp/                                 # SwiftUI App + WidgetKit 扩展
│   ├── project.rb                          # 用 xcodeproj gem 生成 CourseTimetable.xcodeproj
│   ├── README.md
│   ├── CourseApp/                          # AppModel/Kmp/Models/KeychainStore/Design 与全部页面
│   ├── CourseWidget/                       # 现在/下一节与整周课表 WidgetKit 扩展
│   ├── Config/                             # Info.plist、entitlements（App Group）等
│   └── CourseTimetable.xcodeproj/          # 生成物（已提交，可直接 xcodebuild）
├── docs/PLAN.md                          # 方案与实际实现状态
├── gradle/libs.versions.toml
├── gradlew / gradlew.bat / gradle/wrapper/
└── build.gradle.kts / settings.gradle.kts / gradle.properties
```

## KMP 共享模块与 iOS 端

`shared` 是 Kotlin Multiplatform 模块：`commonMain` 承载全部纯逻辑，JVM target 供 Android 与 55 项 `jvmTest` 使用，同时导出 `iosArm64` / `iosSimulatorArm64` 静态 framework（basename `Shared`）。已用 `kotlinx-datetime 0.9.1` 取代 `java.time`、用 `Ksoup 0.2.6` 取代 Jsoup；线程敏感的 `System.currentTimeMillis` 在共享代码中避免使用，时间与星期计算均为纯函数。Android 端通过 `KmpDates.kt` 与 `CoreBridge` 接入共享逻辑；原 `core` 包名保留为 `com.enderman112.course.core`，避免无谓 rename。

`iosApp` 是 SwiftUI 原生端：App 使用 `AppModel` 管理设置/多课表/多作息版本和课程；课程按课表版本保存为 App Group 容器（`group.com.enderman112.course`）中 `Courses/<timetableId>.json`，设置以 JSON 保存在应用 `UserDefaults`，小组件快照写入 App Group `UserDefaults`（`widget_snapshot_json`）；API Key 仅存 Keychain。统一导入（教务 WKWebView、HTML/文件、粘贴文本、BYO 文本/截图、JSON 备份）全部进入同一校对页，确认后才保存。WidgetKit 扩展只读取 App Group 快照，不访问网络。iOS 暂未包含考试/倒计时/本地通知（本版按用户确认暂缓）；教务适配目前只有湖州师范大学。

## 数据模型

### 课程（`shared` 的 `Course`，Room 同名字段映射）

| 字段 | 类型 | 说明 |
|---|---|---|
| `id` | `Long` | Room 自增主键；导入草稿固定为 `0` |
| `name` / `teacher` / `room` / `note` | `String` | 课程名、教师、教室、备注 |
| `colorArgb` | `Long` | 预设调色板中的 ARGB 颜色 |
| `dayOfWeek` | `Int` | ISO 星期，1=周一 … 7=周日 |
| `startPeriod` / `endPeriod` | `Int` | 起止节次，闭区间；同一格允许多门课，不做唯一约束 |
| `weeks` | `String` | 周次表达式，规范化为 `1-8,10-16双` 形式 |
| `scheduleType` | `ScheduleType` | `REGULAR` / `RESCHEDULED`（调课）/ `MAKEUP`（补课） |
| `originCourseId` | `Long?` | 调课/补课关联的原课程 |
| `originWeek` | `Int?` | 原课周次 |
| `originDayOfWeek` | `Int?` | 原课星期 |
| `originStartPeriod` / `originEndPeriod` | `Int?` | 原课起止节次 |

`PeriodTime(period, startMinute, endMinute)` 表示自定义节次作息，时间为当天 00:00 起的分钟数。

Room 的 `courses` 表额外保存 `timetableId` 归属列（`INTEGER NOT NULL DEFAULT 1`），核心 `Course` 仍保持平台无关、不携带归属字段。核心多版本元数据：

- `TimetableProfile(id, name, schoolName, semesterName, firstWeekStart, weekStart)`：一套课表的名称、学校名称（默认空串，导入适配器后自动回填，可手动编辑/清空）、学期、第一周起始日（ISO 字符串）与每周起始日。
- `PeriodSchedule(id, name, periods)`：一套作息版本。
- `AppSettings`：同时保存 `timetableVersions` / `activeTimetableId`、`periodSchedules` / `activePeriodScheduleId`、主题、课表间距和 BYO 配置；`semesterName`、`firstWeekStart`、`weekStart`、`periods` 是当前生效版本的聚合属性。
- `SettingsVersions`（`shared` 纯 Kotlin，Android 与 iOS 共用）：`uniqueName`、`normalizePeriods`、`createTimetable`、`updateTimetable`、`switchTimetable`、`deleteTimetable`、`activeTimetableIdAfterDelete`、`createPeriodSchedule`、`updatePeriods`、`updatePeriodSchedule`、`switchPeriodSchedule`、`deletePeriodSchedule`；Android DataStore 与 iOS `AppModel` 只负责读写，不复制这些规则。

### 持久化

- **Room**：数据库 `course.db`，表 `courses`，字段与上表对应并增加 `timetableId`。当前 `version = 2`，`MIGRATION_1_2` 通过 `ALTER TABLE courses ADD COLUMN timetableId INTEGER NOT NULL DEFAULT 1` 把旧课程归入默认课表。DAO 支持 `observeByTimetable`、`getByTimetable`、`observeCounts`、`getAll`、`getById`、`insert`、`insertAll`、`update`、`deleteById`、`deleteByTimetable`、`clear`。`RoomCourseRepository` 注入 `SettingsRepository`，按当前课表版本提供 `courses`、`courseCounts` 与 `allCourses()`；新增/编辑/删除/导入只作用于当前版本，`saveImported(courses, replaceExisting)` 在事务内清空并插入当前版本，`copyCourses(fromId, toId)` 事务内深拷贝课程（新 id、归属目标版本），`deleteCoursesForTimetable` 删除整版课程。
- **DataStore Preferences**：`course_settings`。兼容旧键 `semester_name`、`first_week_start`、`week_start`、`periods`（JSON）以及继续使用的 `theme`、`timetable_spacing`、`api_preset`、`api_base_url`、`api_model`；新增版本键 `timetable_versions`（JSON 列表，每个 `TimetableProfile` 含 `schoolName`，旧数据缺省为空串）、`active_timetable_id`、`period_schedules`（JSON 列表）、`active_period_schedule_id`。首次读取若没有版本键，会以旧键构造默认课表版本与默认作息；第一周起始日缺省取适配器配置的 `firstWeekStartDate`。旧的学期/周/节次更新接口只修改当前生效版本；版本管理接口负责新增、复制后的元数据、编辑、切换与删除。确认教务导入成功后，`AppViewModel` 会在后台尝试把草稿中的学校名称回填到当前版本（失败不影响导入成功）；也可以在学校名称留空以显示普通“课表”标题。
- **API Key**：`KeystoreApiKeyStore` 使用 Android Keystore 中的 AES256-GCM MasterKey 与 `EncryptedSharedPreferences` 保存密文，不进入 DataStore、Room、备份或日志；更换识别服务地址时必须重新输入 Key。
- **小组件快照**：`WidgetSnapshot(schemaVersion=1, semesterName, firstWeekStart, weekStart, periods, courses, savedAtEpochMs)` 写入 `widget_snapshot` SharedPreferences（`commit` 同步落盘），内容始终取当前课表版本的元数据与课程、当前作息。新增/编辑/删除课程、拖拽移动、确认导入、保存作息、切换/编辑课表版本后会主动同步；App 进程内同时监听 Room + DataStore 变化（150 ms 防抖）刷新快照与两种小组件。

## 关键接口

```kotlin
// core：周次与冲突
data class WeekSpec(val ranges: List<WeekRange>) {
    fun contains(week: Int): Boolean
    fun weeks(): List<Int>
    fun overlap(other: WeekSpec): List<Int>
    fun canonical(): String
    companion object { fun parse(raw: String): WeekSpec }
}
object WeekCalculator {
    fun weekStartOf(date: LocalDate, weekStart: Int = 1): LocalDate
    fun weekForDate(date: LocalDate, firstWeekStart: LocalDate, weekStart: Int = 1): Int
    fun dateFor(dayOfWeek: Int, week: Int, firstWeekStart: LocalDate, weekStart: Int = 1): LocalDate
    fun weekDates(week: Int, firstWeekStart: LocalDate, weekStart: Int = 1): List<LocalDate>
}
object ConflictDetector {
    fun detect(candidate: Course, existing: List<Course>): List<ScheduleConflict>
    fun detectPair(first: Course, second: Course): ScheduleConflict?
}

// core：导入统一路径（prepare/revise 不调用 saveImported）
class ImportCoordinator(private val store: ImportStore) {
    suspend fun prepare(draft: ImportDraft, periodCount: Int): ImportSession
    fun revise(session: ImportSession, draft: ImportDraft): ImportSession
    suspend fun commit(
        session: ImportSession,
        selectedDraftIds: Set<String>? = null,
        replaceExisting: Boolean = false,
    ): ImportCommitResult
}
interface ImportStore {
    suspend fun allCourses(): List<Course>
    suspend fun saveImported(courses: List<Course>, replaceExisting: Boolean)
}

// core：教务适配与小组件
object ZfTimetableParser { fun parse(html: String, config: ZfAdapterConfig): ImportDraft }
object VisibleTableTextExtractor { fun extract(html: String, config: ZfAdapterConfig): String }
object VisibleTextSanitizer { fun forByoApi(raw: String): String }
object AdaptationReportBuilder { fun build(/* … */): String }
object ScheduleResolver {
    fun resolve(snapshot: WidgetSnapshot, now: LocalDateTime): WidgetScheduleState
    fun nextUpdateAt(snapshot: WidgetSnapshot, now: LocalDateTime): LocalDateTime?
}
object CourseBackupCodec {
    fun encode(courses: List<Course>, exportedAtEpochMs: Long): String
    fun decode(text: String): List<Course>
}

// shared 端口：Android 实现位于 data，iOS 实现位于 iosApp/
interface CourseRepository : ImportStore {
    val courses: Flow<List<Course>>
    val courseCounts: Flow<Map<Long, Int>>
    suspend fun getById(id: Long): Course?
    suspend fun add(course: Course): Long
    suspend fun update(course: Course)
    suspend fun delete(id: Long)
    suspend fun allCoursesFor(timetableId: Long): List<Course>
    suspend fun copyCourses(fromTimetableId: Long, toTimetableId: Long): Int
    suspend fun deleteCoursesForTimetable(timetableId: Long)
}
interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun current(): AppSettings
    suspend fun updateSemester(name: String)
    suspend fun updateFirstWeekStart(date: LocalDate)
    suspend fun updateWeekStart(isoDay: Int)
    suspend fun updateTheme(mode: ThemeMode)
    suspend fun updateTimetableSpacing(spacing: TimetableSpacing)
    suspend fun updatePeriods(periods: List<PeriodTime>)
    suspend fun updateApiConfig(preset: ApiPreset, baseUrl: String, model: String)

    suspend fun createTimetable(
        name: String, semesterName: String, firstWeekStart: LocalDate,
        weekStart: Int, activate: Boolean = true,
    ): TimetableProfile
    suspend fun switchTimetable(id: Long)
    suspend fun updateTimetable(id: Long, name: String, semesterName: String, firstWeekStart: LocalDate, weekStart: Int)
    suspend fun deleteTimetable(id: Long): Long
    suspend fun createPeriodSchedule(name: String, periods: List<PeriodTime>, activate: Boolean = true): PeriodSchedule
    suspend fun updatePeriodSchedule(id: Long, name: String, periods: List<PeriodTime>)
    suspend fun switchPeriodSchedule(id: Long)
    suspend fun deletePeriodSchedule(id: Long, replacementId: Long? = null)
}
interface ApiKeyStore { fun save(apiKey: String); fun load(): String?; fun clear() }
interface ByoRecognizer {
    suspend fun recognizeText(text: String, config: ByoApiConfig): Result<ImportDraft>
    suspend fun recognizeImage(imageBytes: ByteArray, mimeType: String, config: ByoApiConfig): Result<ImportDraft>
}
class ByoImportFlow(private val recognizer: ByoRecognizer) {
    suspend fun recognizeText(text: String, config: ByoApiConfig): ByoOutcome
    suspend fun recognizeImage(imageBytes: ByteArray, config: ByoApiConfig): ByoOutcome
}
```

`ByoOutcome` 只有两种：`Ready(draft)` 进入校对；`NeedsManualFallback(message, canRetry)` 保留重试入口并始终提供“手动编辑”回退。`:data` 分别以 `RoomCourseRepository`、`DataStoreSettingsRepository`、`KeystoreApiKeyStore`、`OpenAiCompatibleByoRecognizer` 实现这些端口；`:app` 通过接口使用它们。

## 导入的统一收敛路径

```text
教务 WebView / HTML 文件 / 粘贴文本 / BYO 文字或截图 / JSON 备份
                         │ 解析或识别（不代表入库）
                         ▼
                 内存 ImportDraft
                         │ ImportCoordinator.prepare（读取现有课程，只计算校对）
                         ▼
校对页：课程 / 无效项 / 重复项 / 冲突 → 逐项修改、删除、勾选
                         │ 用户点击“确认导入 N 门课程”
                         ▼
ImportCoordinator.commit：重新读取并复校 → 仅保存有效且勾选的项
                         │
                         ▼
RoomCourseRepository.saveImported：单个事务
                         │
                         ▼
WidgetSnapshotSyncer.syncNow → 快照落盘 + 更新小组件 + 重排本地闹钟
```

- 五种入口（含“手动添加”作为第六个操作路径）中，所有**导入**结果都调用同一个 `presentDraft()`，再经 `ImportCoordinator`；没有解析器直接写 Room。
- **校对页规则**：无效应项不可勾选；重复与冲突作为明确提示展示，不自动删除或合并课程；替换现有课表有独立二次确认；放弃草稿只清内存。
- **手动添加/编辑/拖拽移动**不经过导入协调器，但复用同一套课程校验与 `ConflictDetector`：新增/编辑时列出冲突课程；拖拽时若存在冲突，弹窗展示具体课程、星期、重叠节次与周次，由用户决定移动或取消。
- **文件/粘贴**：`.json` 或 `{` 开头按本 App 备份解析；`.html`、`.htm` 或包含表格标记的文本按正方适配器在本机解析；其余按文本课程行解析。
- **文本课程行格式**：`课程名|星期|节次|周次|教师|教室|备注`，后三列可省略；`#` 开头为注释；解析失败的行进入“未识别项”。
- **JSON 备份**：只包含 `schemaVersion`、`exportedAtEpochMs`、`courses`，不包含设置、API Key 或任何 URL；导入同样先进入校对页。

## 教务适配器（湖州师范大学 · 正方教务）

配置文件：`app/src/main/assets/adapters/huznu_zf.json`。

- `loginMode`：`WEBVIEW_MANUAL`。App 打开配置的 `entryUrl`（原 WebVPN 门户），由用户自己完成登录；App 不读取或保存账号密码，也不保存会话 Cookie。
- `academicEntryUrl`：登录 EnUES 后要自动进入的学校页面（配置在适配器 JSON 中），当前为 `https://mh.huznu.edu.cn/application-center`（业务直通车/师院教务管理系统选择页，不再使用旧的 WebVPN 深层教务链接）。当页面加载完成且 URL 为 EnUES 工作台时，App 在页面内读取真实 `location.hash`，确认是 `/enclient/start.html#/home/...` 后才用同一 WebView 原生 `loadUrl` 跳转；每个 WebView 实例最多跳一次，不依赖注入定时器或 `sessionStorage`，因此不会循环。该页里的“师院教务管理系统”链接以及 `target=_blank` / `window.open` 会在当前 WebView 打开，避免新窗口被拦截。它是学校入口配置，不含会话 Cookie 或账号凭据；若学校更换选择页地址，只需更新适配器配置。
- `timetablePath`：`/jwglxt/kbcx/xskbcx_cxXskbcxIndex.html`。从路径文件名提取 `xskbcx` 作为“已检测到课表页”的标记，不保存任何真实会话 URL；自动跳转目标由 `academicEntryUrl` 显式配置，不按会话动态拼接。
- `firstWeekStartDate`：`2026-09-07`。作为 App 第一周起始日的默认值；用户可在设置中修改为校历实际日期。
- `selectors` / `fieldLabels`：表格、课程块、标题选择器，以及节/周、周数、上课地点、教师、选课备注、调/补课前缀。解析器只读取 `ZfAdapterConfig`。
- `allowedHttpHosts`：允许在 WebView 导航中加载 HTTP 的校内域名列表（当前为 `huznu.edu.cn`，匹配其子域名）。只配置纯域名；Android `network_security_config.xml` 同步仅对这些域名放行明文，其他 HTTP、HTTPS 混合内容与非 http(s) scheme 仍被拦截。
- 数据获取：仅在已检测到课表页（或用户主动点击“读取当前课表”）时，通过页面脚本读取当前页面 `<table>` 的 `outerHTML`，再交给解析器。`WebView` 禁止文件访问、混合内容与 JavaScript 弹窗；仅放行适配器 `allowedHttpHosts` 中的校内 HTTP 跳转；离开页面时停止加载、销毁 WebView 并清除 WebView Cookie。
- 适配器模型支持表格页和列表页；已用一份真实表格页样本验证出 15 门课程且无问题项。列表页解析路径已实现，但未拿到真实列表页样本做端到端验证。

真实下载的学校页面样本、会话地址与个人数据不进入仓库、日志或单元测试；仓库内只有合成的测试夹具。

## BYO API 识别与隐私

- 默认配置：`DEEPSEEK_BASE_URL = https://api.deepseek.com`，`DEEPSEEK_MODEL = deepseek-flash`。客户端向 `baseUrl + "/chat/completions"` 发送 OpenAI 兼容的 Chat Completions 请求（也可直接填写以 `/chat/completions` 结尾的地址）；保存时要求 https。
- **保存**：Key 经 Android Keystore 加密后写入 `EncryptedSharedPreferences`；配置页不回显已有 Key；更换 baseUrl 必须重新输入 Key，避免把旧 Key 发送到新地址；Key 输入框使用不可保存的临时状态，不进入 SavedState。
- **发送范围**：
  - 文本：`VisibleTextSanitizer.forByoApi` 将 HTML 解析为第一张 `<table>` 的可见文本，移除 script/style/form/input/link/meta 等，并移除文本中的 http(s) URL，截断到 12,000 字符；纯文本只做空白规范化与 URL 移除。BYO 文本界面只接受可见表格文本，不接收 Cookie 或完整 HTML。
  - 截图：只发送用户明确选择的一张截图，经 `ImagePreparer` 压缩为 JPEG；不附带文件路径、URL 或任何页面 HTML。
- **失败回退**：缺少 Key/地址/模型、网络错误、非 2xx、响应不是合法 JSON、课程为空等均返回 `NeedsManualFallback`；界面显示“重试”与“手动编辑”，不会卡住流程。
- 超时：OkHttp connect 15 s、read/write 45 s、call 60 s。仅真实调用才会联网，离线或未配置时所有课程数据仍可本地使用。
- 说明：默认模型名由需求指定为 `deepseek-flash`。若你的服务商账号使用其他模型名，在“API 识别配置”中改为实际可用模型；真实 DeepSeek 在线调用未在本次构建中执行，已用本地 MockWebServer 验证成功、鉴权失败、非 JSON、空课程与网络异常。

## 适配帮助

入口：设置 → 适配帮助。

1. 填写系统类型（必填）、页面说明（可选，建议只描述结构，不写账号与完整网址）。
2. 选择课表页 HTML 文件（可选）与/或一张课表页截图（可选，截图需用户自行核对/打码）。
3. App 本机生成反馈文本：仅保留课表中的表格内容；移除脚本、表单、链接、元数据、课表标题个人信息、URL、查询参数、学号/工号等模式；超长时截断。截图不会被自动脱敏，界面会明确提示。
4. 用户点击“生成反馈”后可复制或通过系统分享面板发送。App 不保存 Cookie、密码、完整敏感 URL，也不自动上传任何材料。

## 环境与构建

已验证环境：

- macOS (arm64)，OpenJDK `17.0.21.1`，Gradle `9.9.4`，Android Gradle Plugin `9.5.3`，Kotlin `2.5.0`，KSP `2.3.16`（2026-12-28 升级并复验）。
- Android SDK Platform `37`（`compileSdk = 37`，`targetSdk = 37`，`minSdk = 26`）。
- 依赖版本见 `gradle/libs.versions.toml`：Compose BOM `2025.12.01`、Material 3、Room `2.8.3`、DataStore `1.1.7`、Hilt `2.61`、OkHttp `5.1.0`、Kotlinx Serialization `1.9.0`、`kotlinx-datetime 0.9.1`、Ksoup `0.2.6` 等；`shared` 声明 `jvm()`、`iosArm64()`、`iosSimulatorArm64()`。JVM 测试通过 `kotlin("test")` + JUnit。Android 小组件使用原生 AppWidget/RemoteViews；iOS 小组件使用 WidgetKit。
- iOS 已验证环境：macOS (arm64)、Xcode `27.3`、Swift `6.4.4`、iOS Simulator SDK `27.3`、OpenJDK `17.0.21.1`、Kotlin/Native `2.5.0`、`xcodeproj` gem `1.28.1`。iOS deployment target 为 `18.0`；工程未启用签名（模拟器/CI 静态构建可用，真机运行需在 Xcode 选择自己的 Team 与 bundle id）。本机 CoreSimulator 的 `simctl` 可执行文件缺失，因此本机只能完成 `xcodebuild` 静态编译链接，未启动模拟器或跑 XCUITest；CI 的 macOS job 会做同样的 `xcodebuild` 构建。

在项目根目录：

```bash
# local.properties 仅本机使用，已被 .gitignore 忽略
echo 'sdk.dir=/path/to/Android/sdk' > local.properties

# 首次运行 wrapper 需要能访问 services.gradle.org 下载 Gradle 9.9.4
./gradlew :shared:jvmTest :data:testDebugUnitTest :app:assembleDebug

# 仅构建
./gradlew :app:assembleDebug

# 仅共享 KMP 的 JVM 测试 / 仅 Android 数据层测试 / 仅 Android 编译
./gradlew :shared:jvmTest
./gradlew :data:testDebugUnitTest
./gradlew :app:assembleDebug

# iOS：构建模拟器静态 framework（Kotlin/Native 首次会下载工具链）
./gradlew :shared:linkDebugFrameworkIosSimulatorArm64

# 重新生成 Xcode 工程（需要 Ruby gem xcodeproj）
GEM_PATH="$(ruby -e 'puts Gem.user_dir')" ruby iosApp/project.rb

# 静态编译并链接 App + Widget（需要 Xcode；签名关闭）
xcodebuild -project iosApp/CourseTimetable.xcodeproj -scheme CourseApp \
  -configuration Debug -sdk iphonesimulator \
  -destination 'generic/platform=iOS Simulator' \
  -derivedDataPath /tmp/course-ios-derived \
  FRAMEWORK_SEARCH_PATHS="$PWD/shared/build/bin/iosSimulatorArm64/debugFramework" \
  CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO \
  SKIP_SHARED_BUILD=1 ARCHS=arm64 ONLY_ACTIVE_ARCH=YES build
```

已有本地 Gradle 9.9.4 且依赖缓存齐全时可离线构建 Android：`./gradlew --offline :shared:jvmTest :data:testDebugUnitTest :app:assembleDebug`。首次构建需要网络下载 Gradle、Maven 依赖；首次 Kotlin/Native 构建还需下载对应工具链。Xcode 工程也可直接用 Xcode 打开，但需先构建好 `Shared.framework`；工程内的 `Build Shared framework` 阶段也可调用 Gradle（本机验证时使用 `SKIP_SHARED_BUILD=1` 指向预构建框架）。

- **Kotlin 2.5 临时兼容措施**：Hilt `2.61` 暂时不能读取 Kotlin 2.5 的元数据（dagger#5415），因此 `app`、`data` 的 KSP classpath 约束了 `org.jetbrains.kotlin:kotlin-metadata-jvm:2.5.0`。Hilt 发布兼容版本后应移除该约束。
- **官方兼容范围**：Kotlin `2.5.0` 的兼容表列出完全支持的上限为 Gradle `9.8.1` / AGP `9.4.1`；本项目保留最新稳定版 Gradle `9.9.4` / AGP `9.5.3`（调研时 AGP 9.6 仍为 RC），并在该组合上完成全量测试、lint 与 Debug 构建。AGP 9.6 稳定后应优先升级并复查兼容性。
- **Android Studio**：用支持 AGP `9.5.3` / Gradle `9.9.4` 的近期版本打开仓库根目录，使用 JDK 17 或受支持的新版 JDK 同步。较旧的 Android Studio 可能提示插件版本不兼容；此时可先在命令行完成构建。
- **构建产物**：Debug 为 `app/build/outputs/apk/debug/app-debug.apk`（本工作区副本 `artifacts/course-timetable-debug.apk`）；Android Release 由 GitHub Release 工作流生成带签名的 `course-timetable-X.Y.Z.apk` 与 `.sha256`。本地签名配置位于被 Git 忽略的 `.release/`，详见 [docs/RELEASING.md](docs/RELEASING.md)。
- **安装**：连接设备后 `adb install -r artifacts/course-timetable-debug.apk`，或直接运行构建产物；设备需 Android 8.0（API 26）及以上。
- 本次验证时工作区位于 OneDrive 同步目录，Gradle 直接执行受到文件写入限制，因此测试与构建是在临时目录副本中设置 `GRADLE_USER_HOME` 完成的；仓库源码本身没有为此做特殊改动。正常本地磁盘目录不受影响。

## 测试

| 范围 | 测试类 | 覆盖 |
|---|---|---|
| shared JVM（55 项） | `WeekSpecTest`、`WeekCalculatorTest` | 单/双周、多段周次、常见中文写法、非法输入、周起始日与日期计算 |
| | `ConflictDetectorTest` | 同格不同周不冲突、同周节次相交、自身排除、边界与多课冲突 |
| | `ImportPreviewTest` | 预览/校对不调用落库、确认才写入、无效项跳过、替换与追加、提交时复校 |
| | `ZfTimetableParserTest` | 适配器配置解码、真实表格结构夹具（节/周、单双周、教师、教室、调课/补课、同格多课、列表页）、学校名称映射、脱敏适配报告 |
| | `WidgetResolverTest` | 当前/下一节、同格多课、非当前周、节次时间、下次刷新时间、快照与 JSON 备份编解码 |
| | `VisibleTextSanitizerTest` | BYO 文本只保留可见表格文本并移除 URL/脚本等 |
| | `ByoImportFlowTest` | 缺 Key 等配置失败回退、空课程回退、空截图回退、成功进入草稿 |
| | `SettingsVersionsTest` | 默认版本与聚合属性、唯一命名、全角日期归一化、学校名称默认值/保存/清空/更新时保留、作息编号规范与非法时间、课表版本新建/编辑/切换/删除、作息版本新建/编辑/切换/删除与替换约束 |
| data（12 项） | `OpenAiCompatibleByoRecognizerTest` | OkHttp MockWebServer 验证请求体（含文字与图片消息）、不泄漏 HTML/Cookie/URL、非 2xx、非 JSON、空课程、403 等失败路径 |
| | `SettingsVersionsTest` | 多课表版本独立元数据、删除当前版本后的邻接选择、删除唯一版本被拒、作息版本编号与替换、非法节次/重复 id、`AppSettings` 多版本 JSON 编解码往返 |
| app（9 项） | `GitHubUpdateFeedTest` | 语义版本比较、读取 GitHub latest Release 并选择新版 APK、相同/旧版/预发布/草稿忽略、SHA-256 资产回退、缺 APK 或校验值失败、HTTP 错误不暴露响应体、下载校验/进度/哈希失败清理、截断响应 |

`ByoImportFlowTest` 已归入 `:shared`（流程只依赖 `ByoRecognizer` 端口），OkHttp 客户端测试在 `:data`，GitHub Release 更新检查/下载/校验的纯 JVM 测试在 `:app`。`shared` 的同一套逻辑同时编译到 iOS target；iOS 侧当前没有 XCTest 测试目标，Swift 层通过编译链接与共享 JVM 单测验证，运行时测试待 CoreSimulator 恢复后补充。

命令与本次结果：

```bash
./gradlew :shared:jvmTest :data:testDebugUnitTest :app:testDebugUnitTest :app:assembleDebug
# BUILD SUCCESSFUL；shared JVM 55 tests / data 12 tests / app 9 tests，failures=0 errors=0 skipped=0
```

`./gradlew :data:lintDebug :app:lintDebug` 已通过（0 errors；`app` 38 条 warning + 11 条 hint，`data` 2 条 warning，包含整周小组件小字号/文字资源与既有非阻塞提示）；报告在 `app/build/reports/lint-results-debug.html` 与 `data/build/reports/lint-results-debug.html`。未包含 Android Instrumentation/UI 自动化测试；目前有一轮 Android 17 模拟器人工验收记录（见“已知限制”），物理设备、真实教务账号登录与提示音/通知权限仍需人工验收。

## CI

GitHub Actions 工作流位于 `.github/workflows/android.yml`（名称已改为 **CI**），在推送到 `main`、针对 `main` 的 Pull Request 以及手动触发时运行两个 job：

- **android**：使用 JDK 17，安装 Android SDK 组件 `platforms;android-37.0`、`build-tools;36.0.0` 与 `platform-tools`；执行 `./gradlew --no-daemon :shared:jvmTest :data:testDebugUnitTest :app:testDebugUnitTest :data:lintDebug :app:lintDebug :app:assembleDebug`；上传 shared/data/app 测试报告、两模块 lint 报告与 Debug APK。
- **ios**：`macos-latest` + JDK 17；构建 `:shared:linkDebugFrameworkIosSimulatorArm64`，安装 `xcodeproj` gem 并执行 `iosApp/project.rb` 生成工程，然后调用 `xcodebuild` 以 arm64 模拟器目标静态构建 `CourseApp` 与 `CourseWidget`（关闭代码签名，`SKIP_SHARED_BUILD=1` 使用预构建 framework）。该 job 不做模拟器运行与 UIKit 交互测试。

当前 CI 结果见顶部徽章或仓库的 Actions 页面。

发布由独立工作流 `.github/workflows/release.yml` 处理：推送形如 `vX.Y.Z` 的 tag 时，校验 Android / iOS 版本号与 tag 及发布说明一致，注入发布签名，执行 shared/data/app 单测、lint、`assembleRelease` 与 `apksigner verify`，然后创建 GitHub Release 并上传 APK 与 SHA-256。版本升级规则与签名密钥管理见 [docs/RELEASING.md](docs/RELEASING.md)；iOS 源码随同一 tag 发布，不提供未经 Apple 签名的 IPA。除支付、系统小组件等平台专属实现外，共享功能升级时 Android 与 iOS 同时 bump 版本号。

## 使用方式

1. 首次打开 App：在“设置”中核对第一周起始日（默认取适配器配置的 `2026-09-07`，请按学校校历调整）、周起始日与节次作息。
2. 首页右下角“导入课表”进入导入页，或“添加课程”直接手动录入。
3. 教务直连：选择“教务直连”，在学校选择页点选已适配学校，在 WebView 中自行完成学校门户登录。登录后若停留在 EnUES 应用界面，App 会自动跳到业务直通车（师院教务管理系统选择页）；在该页选择“师院教务管理系统”完成校内 SSO/登录后，打开个人课表页，检测到课表页后点击读取，解析结果进入校对页。若提示门户会话过期，请点提示中的确认并重新登录；此时未登录的会话即使自动跳转也会被门户带回工作台，并且不会再次循环跳转。若页面不可用，改用文件、粘贴文本、用户 API 或手动添加。
4. 文件导入：选择 `.html/.htm` 课表页、`.json` 备份或文本文件。粘贴文本：支持直接粘贴正方课表 HTML 或按 `课程名|星期|节次|周次|教师|教室|备注` 编写的文本行。
5. 用户 API：可先在 BYO 配置中填写 DeepSeek 或自定义 OpenAI 兼容服务；再在导入页粘贴表格可见文字或选择截图，点击识别。识别失败可重试或用“手动编辑”回退。
6. 校对页逐项检查并勾选；确认导入后返回首页。需要先清空旧课表时，在校对页切换“替换现有课表”并完成二次确认。
7. 设置 → “导出 JSON 备份”可保存**当前课表版本**的全部课程；“导入 JSON 备份”同样先进入校对页，并只作用于当前课表版本。
8. 多课表版本：设置 → “课表版本”。点“新建空白课表”创建并启用一套新版本；或点“复制”预填新名称/学期/日期后可创建副本，保存后自动切换、原版不变。列表中的“使用 / 编辑 / 复制 / 删除”可切换或管理版本；删除当前版本会自动选用相邻版本，且目标作息必须能容纳目标版本的课程。设置页顶部的学期名称、第一周起始日、每周起始日修改的是当前版本。
9. 多套作息：设置 → “作息版本”可新建、复制、编辑、切换或删除整套节次时间；也可从“编辑当前作息”右上角进入版本管理。编辑当前作息时不能把节次减少到当前课表最高节次以下；切到节数更少的作息、或删除当前作息而没有足够节数的替代品时会被拒绝并说明原因。课程按节次编号存储，作息版本只改变每节对应的钟表时间。
10. 添加小组件：长按桌面 → 小组件 → 找到“课表”，可选“现在/下一节”（4×2）或“整周课表”（4×4），拖到桌面。先打开一次 App 或完成一次导入，让本地快照生成。
11. 应用内更新（仅 Android）：打开 App 时自动检查 GitHub 最新正式版；也可在设置 → 检查更新手动检查。确认更新后等待下载与 SHA-256 校验；若提示安装权限，按引导开启“允许安装未知应用”，返回 App 后继续交给系统安装器覆盖安装。应用内更新不会清除课表数据。

## 已知限制

- **设备验收范围**：已完成 Android 17（API 37）Pixel 风格模拟器的人工验收，覆盖首页周/日视图、课程增删改、时间/拖拽冲突、粘贴导入预览与确认、设置（主题/节次/课表间距）、学校选择页、教务登录页显示、桌面小组件显示与断网 + 结束后台进程。**尚未完成**：本次修复后使用真实账号从门户进入课表并读取解析的全链路、真实 BYO 在线调用、物理设备（含 Android 12/14）兼容性、开机广播与桌面重启后的自动恢复；也没有仪器化/UI 自动化测试。
- **WebView 视口与门户跳转适配**：Android WebView 会把学校页面依赖的 `100vh`/百分比根高度算成 0，导致学校统一身份认证页只露出页头、登录后的 WebVPN 单页门户整页空白。现在每次页面加载完成都会按 `window.innerHeight` 以像素为单位修复折叠的根节点，并继续用适配器配置 `loginPageSelector` 兜底登录页容器；入口仍使用原 WebVPN 门户。WebVPN 的 EnUES 加载页可能因自己的 `window.onload` 依赖外部桥而一直停在“初始化加载中…”，App 会在 `/enclient/` 加载页短暂重试调用页面自带的 `window.onload`，每次打开 WebView 都会重试，连续多次打开导入页不再卡死。登录后停在 EnUES 工作台 `/enclient/start.html#/home/...` 时，App 由原生代码在页面内读取真实 `location.hash`，每个 WebView 实例最多执行一次 `loadUrl(academicEntryUrl)` 进入师院教务管理系统选择页（业务直通车），不依赖注入 JS 定时器或 sessionStorage，因此不会循环；若会话过期未登录，跳转后可能被门户带回工作台，此时不会再次自动跳转，用户需点门户提示确认并重新登录。学校部分系统会从 HTTPS SSO 跳到 HTTP，App 通过适配器 `allowedHttpHosts` 与 `network_security_config.xml` 仅放行校内域名的明文登录页，其他 HTTP 与混合内容仍被拦截。模拟器已验证加载页重试后可连续多次进入统一身份认证登录页、`http://syjw.huznu.edu.cn/jwglxt/xtgl/login_slogin.html` 正常显示、非校内 HTTP 被拦截；也通过日志确认工作台 hash 检测后原生自动跳转确实触发一次（未登录的测试会话被门户带回工作台，不再循环）。但**尚未完成真实账号登录后在师院教务管理系统选择页点选并打开课表页读取解析的验收**。若学校改了页面结构、选择页地址或使用非白名单域名，需更新适配器配置或改用其他导入路径。
- **小组件刷新时机依赖系统**：小组件内容始终读取本地快照，不依赖网络；“当前/下一节”的自动切换由 `AlarmManager` 本地闹钟 + 系统 AppWidget 更新共同驱动，整周课表只在数据同步或系统更新时重绘，不承担时刻切换。非精确闹钟可能被 Android Doze 延迟，精确闹钟权限未授予时使用 `setAndAllowWhileIdle`；不同 ROM 的省电策略可能进一步延后刷新。模拟器验证：断网并结束后台进程后，“现在/下一节”仍显示已保存内容；整周课表同样只读本地快照。**注意**：通过系统“强行停止”把应用置为 stopped 状态时，Pixel Launcher 会把小组件重置为加载占位，直到再次打开 App 才恢复；这是系统/桌面侧行为，App 无法在被强行停止时执行刷新，正常后台进程回收不受此影响。
- **整周小组件显示范围**：4×4 微件使用固定的小字号在单屏展示 7 天 × 全部节次；同格多课名称以 `/` 合并，超长名称会省略，需点按微件回到 App 查看完整信息。它按当前周显示，非当前周或未配置节次时显示空网格；未对所有第三方桌面做适配验收。
- **教务适配范围**：基础版仅内置当前学校正方教务；`loginMode` 当前只支持 `WEBVIEW_MANUAL`，`entryUrl` 保留原 WebVPN 门户，`academicEntryUrl` 显式配置登录后进入的师院教务管理系统选择页（业务直通车），`timetablePath` 只用于页面识别，不自动拼接 WebVPN 会话 URL；`allowedHttpHosts` 仅列出允许加载 HTTP 的校内域名；`timeoutSeconds` 当前只做配置校验，尚未强制 WebView 加载超时。自动跳转目标来自学校入口配置，不含会话 Cookie/密码；如学校更换选择页地址或教务系统迁移到其他域名需同时更新 `app/src/main/assets/adapters/huznu_zf.json` 与 `app/src/main/res/xml/network_security_config.xml`。列表页解析未用真实列表页样本验证。其他学校需按“适配帮助”提供脱敏材料后扩展配置/解析器。
- **BYO 在线服务未实际联网验收**：真实 DeepSeek 调用取决于账号可用模型名、额度与网络；默认模型名由需求指定为 `deepseek-flash`，若服务端不识别需在设置中更换。截图识别依赖所选 BYO 模型的视觉能力；本地没有 OCR。识别结果仍需人工在校对页检查。
- **WebView 兼容性**：部分学校登录页依赖旧版 WebView、银行/U盾插件或验证码，可能无法在 WebView 中登录；本 App 仅对适配器白名单内的校内域名放行 HTTP，其他明文与 HTTPS 页面内的混合内容仍禁止，这类学校请改用文件/粘贴/BYO/手动路径。
- **文本行格式限制**：只支持约定的管道分隔行格式；粘贴文本中的 HTML 仅按内置正方适配器解析。未适配学校页面请走 BYO（可见表格文本/截图）或手动添加。
- **多版本范围**：课表与作息版本保存在本机；每套课表版本只保存一套当前学期信息、学校名称、每周起始日和课程，不支持同一版本内再分子学期。版本名称目前只要求非空与不重名，没有数量上限或归档排序。JSON 备份仍只包含当前课表版本的课程，不含其他版本、作息设置与 API Key；复制课表时课程在 Room 事务中完成，但 DataStore 元数据与 Room 不是同一个跨存储事务。Room 已由 version 1 迁移到 version 2，新增字段或索引时仍需补充新的 Migration。当前课程按节次编号引用作息；课程不会自动随作息节数增加而移动。
- **周视图卡片高度**：课程卡片的教室与备注不截断，卡片高度随内容增长；普通课程可完整显示，但同一格多门冲突课被分到很窄的列时，长文本会频繁换行、卡片会变得很高，极端情况下可能超出原本的节次高度并覆盖下方课程。需要稳定网格时可缩短备注、使用日视图或后续加入详情页/最大高度展开策略。
- **导入草稿只在内存**：App 进程被系统回收后，未确认的校对草稿会丢失，需要重新导入；已确认的课程不受影响。
- **主题与界面**：使用单一 Material 3 配色体系，未提供多套皮肤或字体大小设置。
- **iOS 尚未运行时验收**：本机 CoreSimulator/`simctl` 损坏（系统私有框架中缺少 `simctl`），没有可用 simulator device/runtime，因此 iOS 交付只完成 Kotlin/Native framework 构建、`xcodebuild` 对 `CourseApp` + `CourseWidget`（arm64 模拟器）的静态编译与链接，未安装到模拟器、未点按界面、未跑 XCUITest/真机；Swift 数据直接以 App Group JSON 文件保存（未用 SwiftData，原因是避免主 App/扩展双容器同步复杂度），与 Android 的 Room/DataStore 不共享数据文件。iOS 当前不包含考试/倒计时/本地通知，按用户确认暂缓；适配器只有湖州师范大学，BYO 真实联网与照片识别未验收。`iosApp/CourseTimetable.xcodeproj` 由 `iosApp/project.rb` 生成，修改工程配置后需重新生成并提交。先看 [iosApp/README.md](iosApp/README.md) 的构建步骤与限制。
- **应用内更新范围（Android）**：只检查 GitHub Release API（公开仓库 `Enderman112/course-timetable-releases`）并只安装其中的正式 Release 中带 SHA-256 校验值的 APK；忽略 draft 与 pre-release。更新依赖系统安装器，用户会看到系统确认页面；需要允许当前 App 安装未知应用。GitHub API 未认证调用受 IP 限额影响，失败不会打断 App 启动或影响手动使用；只覆盖 Debug / Release 中 versionCode 更高的版本。iOS 不提供应用内下载安装，需通过源码 / TestFlight / App Store 更新。下载与校验逻辑已有 9 项 app 单测；完整安装流程依赖 Android 系统 UI，按用户要求由用户自行在真机/模拟器测试。**迁移例外**：1.0.1 及更早版本内置的是旧仓库地址，无法感知 1.0.2 的更新；已安装 1.0.1 的设备请手动安装一次 1.0.2，之后即可恢复应用内检查与更新。

## 下一步建议

1. 修复本机 CoreSimulator 后在 iOS 模拟器/真机完整验收：登录 → 业务直通车 → SSO → 课表读取、文件/粘贴/BYO 导入、周/日视图与多版本、两种 WidgetKit 与 App Group 写入、深链与无障碍；补充 XCUITest/XCTest 与模拟器 UI 自动化。后续再按需要评估 SwiftData 与考试/本地通知。
2. 在真机（至少 Android 12/14 各一台）补做物理设备验收，重点覆盖登录后的正方页面读取、不同 ROM 的闹钟/联想与强行停止行为、重启恢复，并补充仪器化测试与截图。
3. 用真实登录后的正方表格页与列表页样本回归 `huznu_zf.json`，确认校历 `firstWeekStartDate`、调/补课前缀与桌面小组件显示；补充列表页夹具。
4. 已建立私有源码 → 公开 `course-timetable-releases` 仓库的发布链路（Android 签名 APK + SHA-256）；后续考虑添加 Dependabot 依赖更新，继续妥善离线备份 `.release/` 中的发布签名密钥（它不能轮换）；公开仓库镜像用部署密钥可随时重新生成替换。
5. 接入真实 BYO 服务做提示词效果评估，补充 JSON 解析鲁棒性与多模态模型降级；如有需要再考虑本地 OCR，基础版保持手动回退。
6. 后续迭代：版本归档/排序与包含全部版本、作息设置的完整备份导出，学期内子课表、从适配帮助反馈中沉淀第二所学校配置、小组件尺寸/字号与显示样式配置页，以及更细的闹钟权限引导。

## 许可证

本项目采用 [MIT + NO CLAUDE License (MITNC-1.0)](LICENSE)，SPDX 标识为 `LicenseRef-MITNC-1.0`。该许可证以 MIT 为基础，但明确排除 Anthropic 及其关联方，以及为其运营或控制的 Claude 等系统使用本项目；它不是 OSI 认可的开源许可证。具体定义、排除范围和条款以 [LICENSE](LICENSE) 原文为准。

---

[![](https://img.shields.io/badge/powered_by-dsh-4D6BFE?style=flat-square&logo=deepseek&logoColor=white)](https://github.com/deepseek-ai/deepseek-harness)
