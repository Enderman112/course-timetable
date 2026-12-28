# 课表 App 基础版实施方案

> 状态：基础版已实现，JVM 单元测试（core 41 + app 10）、Debug 构建与 `lintDebug`（0 errors）通过，并已配置 GitHub Actions CI、MITNC-1.0 许可证与 DSH 徽章；尚未在真机/模拟器上验收界面与桌面小组件。实际运行、测试和已知限制见根目录 `README.md`。

## 1. 范围与约束

- 单课表、单学期、离线优先；Android 8.0（API 26）及以上。
- 周视图 / 日视图、课程增删改、拖拽移动、冲突提示、节次作息、周起始日、主题、JSON 数据迁移。
- 所有导入先进入内存草稿和校对页；只有用户确认后才调用统一的落库入口。
- 首个适配器：湖州师范大学正方教务（表格页 + 列表页）。解析器只认识 `ZfAdapterConfig`；登录入口、课表路径、第一周、选择器和字段标签都在配置里。
- BYO API：OpenAI Chat Completions 兼容；默认 DeepSeek `deepseek-flash`，可配置自定义 baseUrl/model；API Key 经 Android Keystore 加密后存储。
- 小组件：原生 `AppWidgetProvider` + `RemoteViews`，只读本地快照，不发起网络请求。
- 非目标：社交、成绩、推送运营、批量学校适配、本地 OCR 模型、iOS、多学期/多课表。
- UI 文案：标题即功能，状态最多一行，只展示必要的错误与操作；不使用营销词、感叹号或破折号后的长解释。

## 2. 模块与依赖

```mermaid
flowchart TD
    A["app：Compose / Room / DataStore / Hilt / OkHttp / AppWidget"] --> C[":core：纯 Kotlin/JVM"]
    A --> B["assets/adapters/*.json：学校入口与选择器配置"]
    A --> R[(Room courses)]
    A --> D[(DataStore settings)]
    A --> K[Android Keystore]
    A --> S[(widget_snapshot SharedPreferences)]
    W[AppWidgetProvider / AlarmManager] --> S
    W --> C
    B --> P["core：ZfTimetableParser"]
    C --> C1["Schedule models"]
    C --> C2["WeekSpec + WeekCalculator"]
    C --> C3["ConflictDetector + ImportReviewer"]
    C --> C4["ImportCoordinator + parsers"]
    C --> C5["WidgetScheduleResolver + BackupCodec"]
```

`:core` 不依赖 Android API。`java.time` 和 Jsoup 仅用于基础版 JVM；后续 KMP 可按现有接口替换为 `kotlinx-datetime` 和 KMP HTML 解析器。

```text
Course/
├── app/
│   ├── src/main/assets/adapters/huznu_zf.json
│   ├── src/main/java/com/enderman112/course/
│   │   ├── data/            Room、DataStore、Repository、Keystore、快照
│   │   ├── importing/       BYO 模型与流程、OkHttp 客户端、文件与图片工具
│   │   ├── ui/              home / editor / import / settings / theme
│   │   ├── widget/          AppWidgetProvider、布局更新、本地闹钟
│   │   ├── MainActivity.kt、CourseApp.kt、AppViewModel.kt
│   └── src/test/            BYO 流程与 MockWebServer 客户端测试
├── core/
│   ├── src/main/kotlin/com/enderman112/course/core/...
│   └── src/test/kotlin/... 周次、冲突、校对、解析、快照、备份、脱敏单测
├── docs/PLAN.md
├── README.md
├── gradle/libs.versions.toml
└── settings.gradle.kts、build.gradle.kts、gradlew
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

`courses` 表：`id INTEGER PRIMARY KEY AUTOINCREMENT`，其余字段为非空或可空列；不存密码、Cookie、API Key。DAO 提供 `observeAll`、`getAll`、`insert`、`update`、`deleteById`、`insertAll`、`replaceAll`。

### 3.3 DataStore（`course_settings`）

| Key | 内容 |
|---|---|
| `semester_name` | 学期名称，默认“2026-2027 学年第 1 学期” |
| `first_week_start` | 第一周起始日 ISO 字符串；未设置时使用适配器 `firstWeekStartDate`（当前 `2026-09-07`） |
| `week_start` | 周起始日 1..7，默认周一 |
| `theme` | `SYSTEM` / `LIGHT` / `DARK` |
| `periods` | `List<PeriodTime>` JSON，默认 12 节 |
| `api_preset` | `DEEPSEEK` / `CUSTOM` |
| `api_base_url` | 默认 `https://api.deepseek.com` |
| `api_model` | 默认 `deepseek-flash` |

`PeriodTime(period, startMinute, endMinute)`，分钟数从 00:00 起。API Key 不在 DataStore。
`first_week_start` 未设置时默认使用适配器配置的 `firstWeekStartDate`，用户可在设置中覆盖。

### 3.4 小组件快照

`WidgetSnapshot(schemaVersion=1, semesterName, firstWeekStart, weekStart, periods, courses, savedAtEpochMs)` 序列化后写入独立 `widget_snapshot` SharedPreferences。App 进程内观察 Room + DataStore，发生变化就重写快照并触发 widget 刷新；断开网络或进程被杀后仍从磁盘读取。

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

App 层：

```kotlin
interface CourseRepository : ImportStore {
    val courses: Flow<List<Course>>
    suspend fun getById(id: Long): Course?
    suspend fun add(course: Course): Long
    suspend fun update(course: Course)
    suspend fun delete(id: Long)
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

App 状态集中在 `AppViewModel`（课程、导入会话、BYO 配置/失败态、设置），导入统一通过 `ImportCoordinator`；学校配置由 `AdapterConfigSource` 从 assets 加载一次。当前没有单独的 `ImportViewModel`。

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
  "timetablePath": "/jwglxt/kbcx/xskbcx_cxXskbcxIndex.html",
  "firstWeekStartDate": "2026-09-07",
  "timeoutSeconds": 25,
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

解析器用 `selectors` 找表格和课程块，用 `fieldLabels` 匹配 `<p>` 的 tooltip 标题。真实 WebVPN 会话 URL 不写入配置或日志。`timetablePath` 的文件名段用于检测是否已到课表页；`loginMode` 当前仅支持 `WEBVIEW_MANUAL`，`timeoutSeconds` 当前仅做配置校验。

## 6. 冲突、周次与小组件

- `WeekSpec` 支持 `1-16`、`1-8,10-16双`、`1-3周(单),4-6周`、`第10周`、顿号/中文逗号/分号分隔；解析结果去重排序，非法时报错。
- 冲突判定：不同记录、同一天、节次闭区间相交、周次集合相交；编辑时排除自身 ID。相同课程名不豁免冲突。
- 周计算：`weekStartOf` 把周起始日纳入计算，`floorDiv(天数, 7)+1`；第一周起始日默认为 2026-09-07（周一）。
- 小组件状态：`current` 为当前时间处于起止节次内的课程；`next` 为之后最早开始的课程；同格多课时按开始节次、名称稳定排序。
- 刷新：`nextUpdateAt` 返回当前课结束时间，否则下一节开始时间，否则次日零点。`AlarmManager` 只做本地广播更新；系统授予精确闹钟权限时精确触发，否则使用 `setAndAllowWhileIdle`，并以 AppWidget 的 30 分钟周期更新兜底。开机、改时间、改时区时重排闹钟。

## 7. 分阶段任务与验收

| 阶段 | 产出 | 验收 | 当前状态 |
|---|---|---|---|
| P0 方案 | 本文档、任务看板、Gradle 骨架、Git 仓库 | 文档完整；`:core` 构建通过 | 方案与骨架完成；Git 仓库在 P6 初始化 |
| P1 core | 模型、周次、冲突、校对与导入协调器、正方解析器、BYO 结果解析、快照解析 | `:core:test` 全绿，覆盖周次解析/单双周/冲突/预览不落库/解析器/快照 | 完成，core 41 项通过 |
| P2 数据层 | Room、DataStore、Repository、Keystore、快照存储与同步、Hilt | `:app:compileDebugKotlin` 或装配测试通过 | 完成，编译通过；连接真实 Keystore 的仪器化测试未做 |
| P3 导入 | 统一 AppViewModel + ImportCoordinator、WebView 直连、文件/粘贴/JSON、BYO OkHttp 客户端、适配帮助 | BYO 失败回退与不泄漏测试通过 | 完成，app 10 项单测通过；真实 BYO 在线调用未执行 |
| P4 UI | 首页周/日视图、拖拽与冲突弹窗、编辑器、导入页/校对页、设置各页 | 可安装启动，主要路径可操作 | 代码与编译完成；未在真机/模拟器上验收 |
| P5 小组件 | 布局、Provider、闹钟、开机广播 | 模拟器桌面显示，断网/重启 App 后仍显示快照 | 代码与编译完成；缺少可用设备/系统镜像，未实机验收 |
| P6 发布 | README（运行、测试、限制、下一步）、构建产物、GitHub 公开仓库、CI 与许可证 | `test`、`assembleDebug`、`lint` 与 CI 通过，代码已推送 | 完成：README、Debug APK、51 项单测、`lintDebug`（0 errors）、Android CI、MITNC-1.0 许可证与 DSH 徽章；仓库已推送并公开 |

以上边界与限制已记录在 `README.md`：安卓系统可能延迟非精确本地闹钟；WebView 登录取决于学校页面本身的兼容性；粘贴文本仅支持约定的行格式；截图识别依赖所配置的 BYO 服务；当前没有真机验收。
