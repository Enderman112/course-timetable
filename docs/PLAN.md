# 课表 App 基础版实施方案

> 状态（2026-12-29 更新）：Android 基础版与 KMP/iOS 原生版均已实现，当前公开版本为 **1.0.3**（Android versionCode 4 / iOS build 4）。模块为 `app → data → shared(KMP)`，`iosApp`（SwiftUI App + WidgetKit）链接 `shared` 导出的 `Shared.framework`。工具链为 Kotlin `2.5.0` / KSP `2.3.16` / Gradle `9.9.4` / AGP `9.5.3`；共享层 `:shared:jvmTest` 55 项、Android `:data:testDebugUnitTest` 12 项、`:app:testDebugUnitTest` 9 项通过，Android Debug/Release 构建与 lint（0 errors）通过；iOS 已在 Xcode 27.3 / iOS Simulator SDK 27.3（arm64）下完成 `CourseApp` + `CourseWidget` 构建，并在 iPhone 18 Pro 模拟器完成安装、启动、真实教务账号登录与课表导入验证。考试/倒计时/本地通知与 SwiftData 本轮暂缓（按用户确认），iOS 采用 App Group JSON 文件保存数据与快照。实际运行、测试和已知限制见 `README.md`、`iosApp/README.md` 与 `docs/iOS_IMPLEMENTATION_PLAN.md`。

## 1. 范围与约束

- 离线优先；Android 8.0（API 26）及以上；已扩展支持多套课表版本（每版对应一套学期信息，课程独立）与多套作息版本，可按需切换。
- 周视图 / 日视图、课程增删改、拖拽移动、冲突提示、节次作息、周起始日、主题、课表间距与 JSON 数据迁移；周视图支持紧凑 / 标准 / 宽松三档间距并始终七列同屏，紧凑档可在常见手机一屏显示全部 12 节；课程卡片按内容自适应高度，教室与备注完整换行；首页标题按当前版本的学校名称显示（留空则为“课表”，长标题自动缩小字号）。
- 所有导入先进入内存草稿和校对页；只有用户确认后才调用统一的落库入口。
- 首个适配器：湖州师范大学正方教务（表格页 + 列表页）。解析器只认识 `ZfAdapterConfig`；登录入口、课表路径、第一周、选择器和字段标签都在配置里。
- BYO API：OpenAI Chat Completions 兼容；默认 DeepSeek `deepseek-flash`，可配置自定义 baseUrl/model；API Key 经 Android Keystore 加密后存储。
- 小组件：原生 `AppWidgetProvider` + `RemoteViews`，只读本地快照，不发起网络请求；提供“现在/下一节”（4×2）与“整周课表”（4×4）两种类型。
- 非目标：社交、成绩、推送运营、批量学校适配、本地 OCR 模型、复杂多学期/多课表；考试/倒计时/本地通知按用户 2026-12-28 确认暂不纳入本版 iOS。
- UI 文案：标题即功能，状态最多一行，只展示必要的错误与操作；不使用营销词、感叹号或破折号后的长解释。

## 2. 模块与依赖

```mermaid
flowchart LR
    APP["app：Compose / ViewModel / AppWidget / Hilt"] --> DATA["data：Room / DataStore / Keystore / OkHttp"]
    APP --> SHARED["shared：KMP commonMain<br/>jvm + iosArm64 + iosSimulatorArm64"]
    DATA --> SHARED
    IOS["iosApp：SwiftUI App + WidgetKit"] --> SHARED
    IOS --> FILES[(App Group JSON 文件)]
    DATA --> ROOM[(Room courses)]
    DATA --> DS[(DataStore settings)]
    DATA --> SNAP[(SharedPreferences widget_snapshot)]
    DATA --> NET["OkHttp BYO"]
    APP --> WEB["Android WebView"]
    IOS --> WK["WKWebView / Keychain / URLSession"]
```

编译依赖是 `:app → :data → :shared`；`:shared` 是 Kotlin Multiplatform 模块（JVM + `iosArm64` + `iosSimulatorArm64`），用 `kotlinx-datetime 0.9.1` 与 `Ksoup 0.2.6` 替代 `java.time`/Jsoup。`:data` 实现 Android 的 Room、DataStore、Keystore、OkHttp、文件与图片适配并提供 Hilt 绑定；`:app` 保留 Android 表现层与宿主；`iosApp/` 是 SwiftUI App + WidgetKit 扩展，用 `AppModel` 管理状态、App Group JSON 文件保存课程与快照、`UserDefaults` 保存设置、Keychain 保存 API Key，所有导入经同一校对流程。Swift 桥接在 `shared/src/commonMain/kotlin/com/enderman112/course/bridge/SharedBridge.kt`。

```text
Course/
├── app/                 Android Compose UI、ViewModel、WebView、AppWidget、KmpDates/CoreBridge
├── data/                Android 适配：Room / DataStore / Keystore / OkHttp / Hilt
├── shared/              Kotlin Multiplatform（原 core 包名保留）
│   ├── src/commonMain/kotlin/com/enderman112/course/core/  模型 / 规则 / 解析 / 端口 / bridge
│   ├── src/commonMain/resources/adapters/huznu_zf.json
│   └── src/commonTest/kotlin/     55 项共享 JVM 测试
├── iosApp/              SwiftUI 课程 App、WidgetKit、Keychain、WKWebView、project.rb
│   ├── CourseApp/       AppModel、Models、Kmp、Design、Home/Editor/Import/Settings/Web 等
│   ├── CourseWidget/    现在/下一节与整周课表微件
│   ├── Config/ Info.plist、entitlements
│   └── CourseTimetable.xcodeproj（由 project.rb 生成）
├── docs/PLAN.md、docs/iOS_IMPLEMENTATION_PLAN.md
├── .github/workflows/android.yml   android + ios 两个 CI job
└── README.md、gradle/libs.versions.toml、settings.gradle.kts、build.gradle.kts
```

## 3. 数据模型

### 3.1 课程（core `Course`，Room 同名字段映射）

| 字段 | 类型 | 说明 |
|---|---|---|
| id | Long | Room 自增主键；导入草稿为 0 |
| name | String | 课程名 |
| teacher / room / note | String | 教师、教室、备注 |
| colorArgb | Long | 预设调色板的 ARGB 值 |
| dayOfWeek | Int | ISO 1=周一 … 7=周日 |
| startPeriod / endPeriod | Int | 起止节次，闭区间 |
| weeks | String | 规范周次表达式，如 `1-8,10-16双` |
| scheduleType | Enum | `REGULAR` / `RESCHEDULED` / `MAKEUP` |
| originCourseId | Long? | 调课/补课关联的原课程 |
| originWeek | Int? | 原周次 |
| originDayOfWeek | Int? | 原星期 |
| originStartPeriod / originEndPeriod | Int? | 原起止节次 |

不设“时间格唯一约束”，同一格允许多门课；冲突由业务层按“同一天 + 节次交集 + 周次交集 + 不同课程记录”计算。日期为 `LocalDate`；星期存储用 ISO，显示顺序由 `weekStart` 决定。

### 3.2 Room

`courses` 表：`id INTEGER PRIMARY KEY AUTOINCREMENT`，其余字段为非空或可空列；不存密码、Cookie、API Key。多课表版本引入 `timetableId INTEGER NOT NULL DEFAULT 1` 归属列，旧数据经 `MIGRATION_1_2` 归入默认课表；数据库当前 `version = 2`。DAO 提供 `observeByTimetable`、`getByTimetable`、`observeCounts`、`getAll`、`getById`、`insert`、`update`、`deleteById`、`insertAll`、`deleteByTimetable`、`clear`。`RoomCourseRepository` 读取当前课表版本并据此过滤课程；`copyCourses` 在同一 Room 事务中把课程深拷贝到新版本并分配新 id，`saveImported` 只在当前版本内替换/追加。

### 3.3 DataStore（`course_settings`）

| Key | 内容 |
|---|---|
| `timetable_versions` | `List<TimetableProfile>` JSON：每套课表的 `id/name/schoolName/semesterName/firstWeekStart/weekStart`；每版独立，旧数据缺 `schoolName` 时默认为空串 |
| `active_timetable_id` | 当前课表版本 id |
| `period_schedules` | `List<PeriodSchedule>` JSON：每套作息的 `id/name/periods`；每套独立 |
| `active_period_schedule_id` | 当前作息版本 id |
| `semester_name` / `first_week_start` / `week_start` | 旧版单课表键，读取时用于迁移默认课表版本；新保存通过版本 JSON 持久化 |
| `theme` | `SYSTEM` / `LIGHT` / `DARK` |
| `timetable_spacing` | `COMPACT` / `STANDARD` / `RELAXED`，默认 `STANDARD`；控制周视图行高、列间距、卡片留白与字号 |
| `periods` | 旧版 `List<PeriodTime>` JSON；读取时迁移为默认作息，默认 12 节 |
| `api_preset` | `DEEPSEEK` / `CUSTOM` |
| `api_base_url` | 默认 `https://api.deepseek.com` |
| `api_model` | 默认 `deepseek-flash` |

`PeriodTime(period, startMinute, endMinute)`，分钟数从 00:00 起。API Key 不在 DataStore。`AppSettings` 暴露当前生效版本的 `semesterName/firstWeekStart/weekStart/periods` 聚合属性；`TimetableProfile` / `PeriodSchedule` 归属与切换由 `SettingsVersions` 纯函数维护。`TimetableProfile.schoolName` 默认空串；适配器的 `ZfTimetableParser` 将配置中的学校名写入 `ImportDraft.institutionName`，确认导入成功后 `AppViewModel` 在后台尝试回填到当前版本（失败不影响导入成功），版本管理编辑页可手动修改或清空，首页标题优先显示 `schoolName`（`>22` 字符用 titleLarge，`>12` 用 headlineSmall，否则 headlineLarge；最多两行）。首次读取若缺少版本键，用旧键构造默认版本（第一周起始日缺省取适配器 `firstWeekStartDate`，当前 `2026-09-07`），旧课程归属 `timetableId=1`。旧的 `updateSemester` / `updateFirstWeekStart` / `updateWeekStart` / `updatePeriods` 仅修改当前生效版本。

### 3.4 小组件快照

`WidgetSnapshot(schemaVersion=1, semesterName, firstWeekStart, weekStart, periods, courses, savedAtEpochMs)` 序列化后写入独立 `widget_snapshot` SharedPreferences。App 进程内观察 Room + DataStore，发生变化就重写快照并刷新两种小组件（现在/下一节、整周课表）；断开网络或进程被杀后仍从磁盘读取。

## 4. 关键接口

```kotlin
// core
data class WeekSpec(val ranges: List<WeekRange>) {
    fun contains(week: Int): Boolean
    fun weeks(): List<Int>
    fun overlap(other: WeekSpec): List<Int>
    fun canonical(): String
    companion object { fun parse(raw: String): WeekSpec }
}
object WeekCalculator {
    fun weekForDate(date: LocalDate, firstWeekStart: LocalDate, weekStart: Int = 1): Int
    fun dateFor(dayOfWeek: Int, week: Int, firstWeekStart: LocalDate, weekStart: Int = 1): LocalDate
    fun weekDates(week: Int, firstWeekStart: LocalDate, weekStart: Int = 1): List<LocalDate>
}
object ConflictDetector { fun detect(candidate: Course, existing: List<Course>): List<ScheduleConflict> }
object ImportReviewer { fun review(draft: ImportDraft, existing: List<Course>, periodCount: Int): ImportReview }
interface ImportStore {
    suspend fun allCourses(): List<Course>
    suspend fun saveImported(courses: List<Course>, replaceExisting: Boolean)
}
class ImportCoordinator(private val store: ImportStore) {
    suspend fun prepare(draft: ImportDraft, periodCount: Int): ImportSession
    fun revise(session: ImportSession, draft: ImportDraft): ImportSession
    suspend fun commit(
        session: ImportSession,
        selectedDraftIds: Set<String>? = null,
        replaceExisting: Boolean = false,
    ): ImportCommitResult
}
data class ZfAdapterConfig(
    val id: String, val schoolName: String, val systemLabel: String,
    val loginMode: String, val entryUrl: String, val timetablePath: String,
    val firstWeekStartDate: String, val timeoutSeconds: Int,
    val selectors: ZfSelectors, val fieldLabels: ZfFieldLabels,
    val loginPageSelector: String? = null, val academicEntryUrl: String? = null,
    val allowedHttpHosts: List<String> = emptyList(),
)
object ZfTimetableParser { fun parse(html: String, config: ZfAdapterConfig): ImportDraft }
object VisibleTableTextExtractor { fun extract(html: String, config: ZfAdapterConfig): String }
object VisibleTextSanitizer { fun forByoApi(raw: String): String }
object AdaptationReportBuilder { fun build(...): String }
object ScheduleResolver {
    fun resolve(snapshot: WidgetSnapshot, now: LocalDateTime): WidgetScheduleState
    fun nextUpdateAt(snapshot: WidgetSnapshot, now: LocalDateTime): LocalDateTime?
}
```

core 端口（Android 实现位于 `:data`，未来 iOS 实现见 `iosApp/README.md`）：

```kotlin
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
interface ApiKeyStore { fun save(key: String); fun load(): String?; fun clear() }
data class ByoApiConfig(val baseUrl: String, val apiKey: String, val model: String)
interface ByoRecognizer {
    suspend fun recognizeText(text: String, config: ByoApiConfig): Result<ImportDraft>
    suspend fun recognizeImage(imageBytes: ByteArray, mimeType: String, config: ByoApiConfig): Result<ImportDraft>
}
sealed interface ByoOutcome {
    data class Ready(val draft: ImportDraft) : ByoOutcome
    data class NeedsManualFallback(val message: String, val canRetry: Boolean = true) : ByoOutcome
}
class ByoImportFlow(private val recognizer: ByoRecognizer) {
    suspend fun recognizeText(text: String, config: ByoApiConfig): ByoOutcome
    suspend fun recognizeImage(imageBytes: ByteArray, config: ByoApiConfig): ByoOutcome
}
```

App 状态集中在 `AppViewModel`（课程、导入会话、BYO 配置/失败态、设置），只面向 `:core` 端口；导入统一通过 `ImportCoordinator`。实现绑定由 `:data` 的 Hilt `DataModule` / `BindingsModule` 提供，学校配置由 `:data` 的 `AdapterConfigSource` 从 app assets 加载一次。当前没有单独的 `ImportViewModel`。

多版本相关 AppViewModel 行为：`createTimetable`（空白或复制；复制时校验源课程可被当前作息容纳，Room 深拷贝成功后切换到新版本）、`updateTimetable`、`switchTimetable`、`deleteTimetable`、`createPeriodSchedule`、`savePeriodSchedule`、`switchPeriodSchedule`、`deletePeriodSchedule`。切换课表/作息、新建并启用、删除当前版本后，会清理导入草稿与待确认拖拽状态并刷新小组件。当前课表课程最高 `endPeriod` 大于目标作息节数时，切换/新建启用/删除替代/缩减当前作息都会被拒绝并提示。日期输入通过 `normalizeDateInput` 兼容中文全角连字符。

## 5. 导入流程

```text
教务 WebView / 文件 HTML / 粘贴文本 / BYO 文字或截图 / JSON 备份
        │
        ▼ 只生成内存 ImportDraft
ImportCoordinator.prepare() ── 读取现有课程用于对比，不写库
        │
        ▼
校对页：课程、未识别项、重复项、周次/节次无效项、冲突；可改可删、可勾选、可切换替换/追加
        │  用户点击确认（替换现有课表时二次确认；冲突/重复只提示，不阻止、不自动合并）
        ▼
ImportCoordinator.commit() ── 仅取有效草稿 → ImportStore.saveImported()
        │
        ▼
Room 单事务写入 → 快照更新 → 小组件刷新
```

- 手动新增/编辑不经过导入协调器，但共用 `ConflictDetector` 与校验函数。
- 教务直连：WebView 由用户手动登录，App 不接收账号密码；检测到课表页后或用户主动点击读取时，仅提取页面中表格的 `outerHTML`。离开页面时清除 WebView Cookie；导入内容不包含 URL/Cookie。
- 文件/粘贴文本：HTML 交给正方适配器；纯文本按 `课程名|星期|节次|周次|教师|教室|备注` 行解析，解析失败进入“未识别项”。
- BYO：只发送 `VisibleTextSanitizer.forByoApi` 产出的可见表格文本（最多 12,000 字符），或用户明确选择的一张截图（压缩为 JPEG）；从不发送完整 HTML、Cookie、密码、页面 URL。请求失败、HTTP 非 2xx、响应非 JSON 或没有课程时返回失败态；界面保留“重试”和“手动编辑”两个出口。缺少 API Key 同样回退手动编辑。更换 baseUrl 时必须重新输入 Key。
- JSON 备份：只包含版本、导出时间和课程；不含设置中的密钥或任何文件/URL。JSON 导入也走校对页。

### 5.1 学校配置示例（`huznu_zf.json`，与仓库实际文件一致）

```json
{
  "id": "huznu-zf",
  "schoolName": "湖州师范大学",
  "systemLabel": "正方教务（新版）",
  "loginMode": "WEBVIEW_MANUAL",
  "entryUrl": "https://webvpn.huznu.edu.cn/",
  "academicEntryUrl": "https://mh.huznu.edu.cn/application-center",
  "timetablePath": "/jwglxt/kbcx/xskbcx_cxXskbcxIndex.html",
  "firstWeekStartDate": "2026-09-07",
  "timeoutSeconds": 25,
  "allowedHttpHosts": ["huznu.edu.cn"],
  "selectors": {
    "table": "#kbgrid_table_0, #kblist_table",
    "gridTable": "#kbgrid_table_0",
    "listTable": "#kblist_table",
    "courseBlock": ".timetable_con",
    "courseTitle": ".title"
  },
  "fieldLabels": {
    "weeks": "节/周",
    "listWeeks": "周数",
    "room": "上课地点",
    "teacher": "教师",
    "note": "选课备注",
    "rescheduledPrefix": "【调】",
    "makeupPrefix": "【补】"
  }
}
```

解析器用 `selectors` 找表格和课程块，用 `fieldLabels` 匹配 `<p>` 的 tooltip 标题。真实 WebVPN 会话 Cookie、账号密码与带凭据的 URL 不写入配置或日志；`academicEntryUrl` 是学校入口配置（登录后自动进入的师院教务管理系统选择页/业务直通车，仅一个入口地址，不含会话 Cookie 或账号凭据，解析器不使用）。`timetablePath` 的文件名段用于检测是否已到课表页；`loginMode` 当前仅支持 `WEBVIEW_MANUAL`，`timeoutSeconds` 当前仅做配置校验。`allowedHttpHosts` 只填写纯域名，`allowsHttpHost` 按精确域名或子域名匹配；Android `network_security_config.xml` 同样只对白名单域名放行明文流量，以支持学校从 HTTPS SSO 跳到 HTTP 教务登录页，其他 HTTP 与混合内容保持禁止。换域名时需同时更新 JSON 与网络安全配置。

WebView 在每次 `onPageFinished` 注入页面助手：当 html/body 或门户 SPA 根容器高度折叠为 0 时，用 `window.innerHeight` 的像素值显式设置高度，并在 resize/orientationchange 时重算；按适配器 `loginPageSelector` 修复统一身份认证登录页容器；为 EnUES 加载页以 500ms 间隔重试调用页面自带的 `window.onload`（最多 12 次，仅在 `/enclient/` 加载页且尚未到 `start.html` 时），修复元素后挂载或未触发导致的“初始化加载中…”卡死；捕获 `target=_blank` 的 http(s) 链接和 `window.open`，改为当前窗口打开。入口仍为原 `https://webvpn.huznu.edu.cn/` 门户；若登录后停在 EnUES 的 `/enclient/start.html#/home/...`，则由原生 `WebViewClient` 在页面内读取 `location.pathname+location.hash`，每个 WebView 实例最多一次调用 `loadUrl(academicEntryUrl)` 进入师院教务管理系统选择页（不再注入 location.replace，也不使用 sessionStorage 标记），因此重复打开导入页或会话过期被门户带回工作台都不会循环跳转。`academicEntryUrl` 来自学校入口配置和已登录门户中观察到的“业务直通车”地址，若门户更换选择页地址需要更新适配器配置。

## 6. 冲突、周次与小组件

- `WeekSpec` 支持 `1-16`、`1-8,10-16双`、`1-3周(单),4-6周`、`第10周`、顿号/中文逗号/分号分隔；解析结果去重排序，非法时报错。
- 冲突判定：不同记录、同一天、节次闭区间相交、周次集合相交；编辑时排除自身 ID。相同课程名不豁免冲突。
- 周计算：`weekStartOf` 把周起始日纳入计算，`floorDiv(天数, 7)+1`；第一周起始日默认为 2026-09-07（周一）。
- 小组件状态：`current` 为当前时间处于起止节次内的课程；`next` 为之后最早开始的课程；同格多课时按开始节次、名称稳定排序。
- 刷新：`nextUpdateAt` 返回当前课结束时间，否则下一节开始时间，否则次日零点。`AlarmManager` 只做本地广播更新；系统授予精确闹钟权限时精确触发，否则使用 `setAndAllowWhileIdle`，并以 AppWidget 的 30 分钟周期更新兜底。开机、改时间、改时区时重排闹钟。
- 周网格：七个星期列按可用宽度等分，不横向滚动；列间距与行高只由 `TimetableSpacing` 档位决定，不改变课表数据；`layoutLanes` 按重叠连通簇计算列数，仅在真正重叠的课程间分栏，同一格里并列课程各自使用完整列宽的等分。紧凑档在 448×997dp 模拟器上可一屏显示 7 天 × 12 节。课程卡片使用 `heightIn(min = 对应节次高度)` 自适应高度：教室 `@room` 与备注不设行数上限并完整换行，名称在窄冲突列单行省略，宽卡可多行，教师只在宽卡显示（单行省略）；长文本会增加卡片高度，极端情况在窄列可能超出原节次高度并遮挡下方课程（已记入已知限制）。
- 整周小组件：读取与“现在/下一节”相同的 `widget_snapshot`；标题显示学期与当前周；按 `WeekCalculator.orderedDays` 的星期起始顺序绘制 7 列 × 全部节次。当前周有效课程在起始节显示课程名（同格多课以 `/` 连接），延续节只填课程背景色；每次更新先对容器 `removeAllViews` 再添加行，避免 AppWidgetHost 复用视图时出现重复网格；课程 ARGB 以 `Int` 重载与浅底混合成可读背景。
- 多版本规则：课表版本与作息版本分别独立保存；删除当前课表版本按原位置优先选择后续版本的 `activeTimetableIdAfterDelete`；删除当前作息时 AppViewModel 从其余作息中按相邻顺序选择节数足够的第一套作为替代，找不到则拒绝。课程按节次编号归属，修改作息只改变钟表时间，不迁移课程节次。

## 7. 分阶段任务与验收

| 阶段 | 产出 | 验收 | 当前状态 |
|---|---|---|---|
| P0 方案 | 本文档、任务看板、Gradle 骨架、Git 仓库 | 文档完整；`:core` 构建通过 | 方案与骨架完成；Git 仓库在 P6 初始化 |
| P1 core | 模型、周次、冲突、校对与导入协调器、正方解析器、BYO 结果解析与流程、快照解析 | `:core:test` 全绿，覆盖周次解析/单双周/冲突/预览不落库/解析器/快照/BYO 回退流程 | 完成，当前 core 55 项通过（含多版本设置纯逻辑 7 项及入口配置校验 3 项） |
| P2 数据层 | Room、DataStore、Repository、Keystore、OkHttp 客户端、文件与图片适配、Hilt 绑定 | `:data:testDebugUnitTest` 与 `:app:compileDebugKotlin` 通过 | 完成，相关实现与 Hilt 绑定位于 `:data`，data 12 项单测通过；连接真实 Keystore 的仪器化测试未做；Room 已加 1→2 迁移 |
| P3 导入 | 统一 AppViewModel + ImportCoordinator、WebView 直连、文件/粘贴/JSON、BYO OkHttp 客户端、适配帮助 | BYO 失败回退与不泄漏测试通过 | 完成，5 项 core 流程测试与 5 项 data 客户端测试通过；真实 BYO 在线调用未执行 |
| P4 UI | 首页周/日视图、拖拽与冲突弹窗、编辑器、导入页/校对页、设置各页、七列同屏与三档间距 | 可安装启动，主要路径可操作 | 已在 Android 17 模拟器人工验收手动增删改、冲突、拖拽、粘贴导入、主题/节次/间距、学校选择、WebView 登录页；其余页面代码与编译完成，未做真机验收 |
| P5 小组件 | 布局、Provider、闹钟、开机广播；现在/下一节（4×2）与整周课表（4×4） | 模拟器桌面显示，断网/结束后台进程仍显示快照 | 已在 Android 17 模拟器验收两种微件；现在/下一节通过断网 + 结束进程，整周微件验证了离线本地渲染、并入课程与重复刷新不重影；开机广播与物理设备未验收 |
| P6 发布 | README（运行、测试、限制、下一步）、构建产物、GitHub 公开仓库、CI 与许可证 | `test`、`assembleDebug`、`lint` 与 CI 通过，代码已推送 | 完成：README、Debug APK、全量单测、`lintDebug`（0 errors）、Android CI、MITNC-1.0 许可证与 DSH 徽章；仓库已公开 |
| P7 iOS 准备分层 | core 收拢模型/用例/端口，Android 适配移入 `:data`，`:app` 保留表现层，添加 `iosApp/` SwiftUI 占位与迁移说明 | `app → data → core` 依赖方向清晰；core/data/app 单测与 Debug 构建通过 | 完成；core 仍为 JVM，KMP target、Xcode 工程与 iOS 实现留待后续 |
| P8 工具链升级 | Kotlin `2.5.0`、KSP `2.3.16`，处理 Hilt 元数据与 Jsoup 空值注解兼容，消除 Kotlin 2.5 新编译警告 | 全量单测、两模块 lint、Debug 构建与 CI 通过 | 完成并复验；临时 KSP 约束与官方兼容范围说明见 README，Android CI 结果以 Actions 为准 |
| P9 模拟器验收后增量 | 课表间距三档与七列同屏、WebView 登录页高度兜底、学校选择子页、周次切换修复、整周课表小组件 | 模拟器端到端操作通过，单测、lint 与 Debug 构建全绿 | 完成并实机（模拟器）验证；新增 UI 仍无仪器化测试，真机/其他 ROM 待补 |
| P10 多课表与多作息版本 | 课表版本新建/复制/编辑/切换/删除、作息版本新建/复制/编辑/切换/删除、Room v2 迁移、节数约束、日期输入归一化、版本测试 | core/data 单测、lint、Debug 构建与 Android 17 模拟器人工验收通过 | 完成：core 55 项、data 12 项全通过；模拟器验证了两版课表复制后各 8 门课隔离、日期全角归一化、作息复制/修改时间后小组件快照同步、节数不足时切换/删除被拒及替代切换；无仪器化测试与物理真机验收 |
| P11 WebView 登录后空白修复 | 登录页与 WebVPN SPA 门户的像素级视口高度兜底；保留原门户入口 | 门户 DOM 与截图恢复显示；演示入口还原；单测、lint 与 Debug 构建通过 | 完成回归构建；复测仍需用户使用真实账号从原门户进入课表，不采集任何凭据 |
| P12 登录后自动进入教务选择页 | 适配器增加可选 `academicEntryUrl`（当前指向 `https://mh.huznu.edu.cn/application-center` 业务直通车）；WebView 同窗口处理 `target=_blank` / `window.open`；EnUES 加载页重试调用 `window.onload`；原生读取页面真实 hash，每个 WebView 实例最多一次 `loadUrl` 进入选择页；保留原门户入口 | 模拟器验证加载页重试后可多次进入登录页、原生自动跳转仅触发一次且过期会话不会循环；core/data 单测、lint、Debug 构建通过 | 完成加载页重试与原生一次性跳转的模拟器日志验证；真实账号登录后在业务直通车点“师院教务管理系统”并进入课表读取仍未验收（不采集凭据） |
| P13 校内 HTTP 登录跳转 | 适配器新增 `allowedHttpHosts`；manifest 接入 `network_security_config.xml`，仅校内域名放行明文；WebView 导航按适配器白名单放行 HTTP，其他 scheme/域名继续拦截 | 校内 HTTP 教务登录页可在 WebView 加载，非白名单 HTTP 被拦截；core/data 单测、lint、Debug 构建通过 | 模拟器已验证 `http://syjw.huznu.edu.cn/jwglxt/xtgl/login_slogin.html` 显示、`http://example.com` 被拦截；真实账号经业务直通车 SSO 的完整链路待用户重新登录复测 |
| P14 学校名称与卡片完整显示 | `TimetableProfile.schoolName` 与编辑 UI、首页长标题、导入解析 `institutionName` 与确认后尝试回填；课程卡片自适应高度并完整展示教室/备注；core 测试补充 | core/data 单测、lint、Debug 构建通过；模拟器验证长标题与长教室/备注完整显示 | 完成：core 55 项、data 12 项通过，lint 0 errors，app 38 warning + 11 hint、data 2 warning；模拟器验收了学校名称编辑/首页标题与长文本卡片。真实账号导入后的自动回填未重测；极端长文本在窄冲突列可能超出原节次高度 |
| P15 iOS 原生版本（历史计划） | 最初扫描仓库与 Xcode 环境并输出含 SwiftData/考试的 iOS 计划 | 计划随后按用户确认的范围调整 | **已被 P16/P17 取代**：实际以 KMP `:shared` + SwiftUI + App Group JSON + WidgetKit 实现，考试/倒计时/通知/SwiftData 暂缓；见 `docs/iOS_IMPLEMENTATION_PLAN.md` |

## 8. 2026-12-28 KMP 与 iOS 扩展记录

| 阶段 | 内容 | 验收 | 状态 |
|---|---|---|---|
| P16 KMP 化 | 把 `core` 迁为 `shared`（保留原包名），加入 `iosArm64`/`iosSimulatorArm64` 目标；用 `kotlinx-datetime 0.9.1`、`Ksoup 0.2.6` 替换 `java.time`/Jsoup；Android `data`/`app` 改用共享模块；新增 Swift 友好桥 `SharedBridge` | `:shared:jvmTest`、`:data:testDebugUnitTest`、`:app:compileDebugKotlin`、`:shared:linkDebugFrameworkIosSimulatorArm64`、`:shared:linkDebugFrameworkIosArm64` 通过 | 完成 |
| P17 iOS 原生 MVP | `iosApp`：SwiftUI 周/日视图、课程增删改与拖拽冲突、三档间距、多课表/多作息版本、学校名称、统一导入校对、文件/粘贴/BYO/教务 WKWebView、JSON 备份、适配帮助、Keychain、App Group JSON 持久化；`CourseWidget`：现在/下一节与整周课表 WidgetKit 扩展 | `xcodebuild` 以 arm64 模拟器 SDK 静态编译链接 App + Widget 成功（`BUILD SUCCEEDED`）；共享逻辑由 55 项 JVM 单测覆盖 | 完成静态构建；本机 `simctl` 缺失，未运行模拟器/真机/XCUITest |
| P18 暂缓项 | 考试、考试倒计时、本地通知与 SwiftData | 按用户 2026-12-28 确认暂不在本版实现 | 延后 |
| P19 图标与 1.0.0 Release | Flat B 应用图标接入 Android / iOS；Android Release 签名配置；tag 触发的签名 Release APK 工作流；发布说明与版本升级规则 | shared 55 / data 12 单测、lint 0 errors、`assembleRelease` 与签名校验通过；GitHub Release `v1.0.0` 上传 APK 与 SHA-256 | 已完成：Release 工作流 `52321483375` 成功；资产 `course-timetable-1.0.0.apk` SHA-256 `96bd26ab9a8caeb873ce73643bf58998252063c5730c149922230e0f2fb2a4a0`，下载后校验通过；流程见 `docs/RELEASING.md` |
| P20 应用内更新与 1.0.1 Release | Android 启动/手动检查 GitHub 最新正式 Release、应用内下载与 SHA-256 校验、APK 包名/版本/签名验证、权限引导与系统安装器交接；Android/iOS 同步 bump 1.0.1（code/build 2）；CI 加入 app 单测 | shared 55 / data 12 / app 9 单测、lint 0 errors、签名 Release 构建通过；Release 工作流发布 `v1.0.1` APK + `.sha256` | 已完成发布：CI `52324763596` 与 Release `52325489224` 均成功；资产 `course-timetable-1.0.1.apk` SHA-256 `16ffb0cf1acedbbcf1fe74848619bef2ed7f3a541381dc9f0bcd1896ae8c8a65`，下载后校验签名与哈希一致；完整安装交接按用户要求由用户自测 |
| P21 私有源码与公开 Release 仓库 | 源码仓库转私有；新建公开 `Enderman112/course-timetable-releases` 与自动发布工作流；应用内更新地址切换到公开仓库；私有仓库通过只授权该公开仓库写的部署密钥镜像发布；Android/iOS 同步 bump 1.0.2（code/build 3）；CI 对纯文档改动跳过、同分支新提交自动取消旧运行 | shared 55 / data 12 / app 9 单测通过、lint 0 errors；Android 签名 Release 与 iOS arm64 模拟器静态编译通过；公开仓库归档 v1.0.1；`v1.0.2` 发布工作流成功并在公开仓库生成正式 Release；源码仓库匿名访问 404，公开 Release 资产匿名可下载 | 历史阶段：CI `52328339270`、私有 Release `52328379588`、公开 Publish `52329023872` 均成功；**已按 P22 撤回**独立公开仓库与 v1.0.2 发布 |
| P22 恢复全开源并合并回源码发布 | 源码仓库恢复公开并更新描述/topics；应用内更新地址改回 `Enderman112/course-timetable`；发布工作流改为在同一仓库使用 `gh release` 创建/更新 GitHub Release，移除镜像 checkout、`RELEASE_DEPLOY_KEY` 与独立发布说明；撤销 `v1.0.2` 标签并删除 `docs/releases/v1.0.2.md`；版本号保留未发布的 1.0.2，下一次发布 bump 后再打 tag | `:app:testDebugUnitTest` 的 9 项更新/校验单测通过；源仓库 PUBLIC；`v1.0.2` 本地与远端 tag 已删除；最新公开 Release 为 v1.0.1；镜像 secret 与独立仓库 `course-timetable-releases` 均已删除 | 已完成：CI `52331250717` 两个任务通过；合并提交 `c51870c`；独立 Release 仓库删除已由用户确认完成 |
| P23 iOS 自动跳转修复与 1.0.3 Release | 修复 iOS 教务 WebView 停在 EnUES 加载页/应用页：WKWebView 增加 `/enclient/` 加载页的 `window.onload` 重试、每 0.5s 读取当前 SPA 路由、一次性原生跳转 `academicEntryUrl` 并在 cleanup 时停止计时器；修复 iOS 设置页和适配报告硬编码 1.0.0，改为读取 Info.plist；Xcode 构建脚本优先复用未过期本地 Shared.framework；两端同步 bump 1.0.3（Android code 4 / iOS build 4），补 v1.0.3 发布说明与文档 | shared 55 / data 12 / app 9 单测、lint 0 errors、Android Debug/Release 构建与 apksigner 校验通过；iOS 模拟器构建成功并安装启动；iOS 经真实教务账号登录后课表导入成功；CI `52336926506`（Android + iOS）与 Release `52336944488` 成功 | 已完成：发布正式 Release [`v1.0.3`](https://github.com/Enderman112/course-timetable/releases/tag/v1.0.3)；GitHub 资产 APK SHA-256 `f7b60c0a2208654c17d8c9937da845ebbf0f61b06d5dafab619a907c377ed850` |

边界与限制已记录在 `README.md` 与 `iosApp/README.md`：Android 与 iOS 各自使用本地存储实现，不共享数据文件；iOS 端目前只有湖州师范大学适配配置；BYO 真实联网与截图识别未验收；iOS 模拟器已完成安装/启动和真实教务登录导入，真机签名、XCUITest 与其余运行时路径仍待验收。
