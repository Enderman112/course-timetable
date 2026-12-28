# 课表（Course）

> 仓库：[Enderman112/course-timetable](https://github.com/Enderman112/course-timetable)

[![Android CI](https://github.com/Enderman112/course-timetable/actions/workflows/android.yml/badge.svg?branch=main)](https://github.com/Enderman112/course-timetable/actions/workflows/android.yml)

一个纯净、离线优先、导入可靠的 Android 课表基础版。支持周/日视图、手动增删改、拖拽调课与冲突提示、统一预览校对流程、正方教务适配、BYO API 识别、本地 JSON 备份，以及只读本地快照的桌面小组件。

> **当前验证状态**：`:core` 41 项单测、`:app` 10 项单测全部通过，Debug APK 构建通过，`:app:lintDebug` 通过（0 errors，17 warnings）。**尚未在真机或模拟器上验收界面与桌面小组件**：当前开发机没有连接设备，SDK 中缺少可用的 Android 系统镜像。详见[已知限制](#已知限制)。

## 功能

- **首页**：周视图 / 日视图；上一周、下一周、回到本周；网格内课程按真实节次时间定位；当前课程与下一节课标记；点按课程编辑；长按课程进入拖拽移动，遇到冲突时先弹出冲突详情再决定是否移动。
- **课程编辑**：课程名、教师、教室、备注、颜色、星期、起止节次、周次（单/双周、多段、如 `1-8,10-16双`、`1-3周(单),4-6周`）；调课/补课类型及原课周次、原课星期、原课节次。
- **统一导入**：教务直连、文件导入、粘贴文本、用户 API 识别、手动添加五种入口；所有解析/识别结果只生成内存草稿，先进入校对页，用户确认后才写入数据库。
- **校对页**：课程列表、无效项、重复项、时间冲突；逐项修改/删除、勾选要导入的课程；替换现有课表需二次确认；确认前不写库。
- **教务适配器**：湖州师范大学正方教务（表格页 + 列表页）。登录方式、入口、课表页标记、第一周起始日、选择器、字段标签均在配置中，解析器不包含学校硬编码。
- **适配帮助**：为未适配学校生成脱敏后的 HTML + 系统类型 + 页面说明，可选附带用户确认过的截图，由用户通过系统分享面板提交；App 不自动上传。
- **BYO API**：兼容 OpenAI Chat Completions；默认 DeepSeek `https://api.deepseek.com` + `deepseek-flash`；可配置自定义 `baseUrl` / `apiKey` / `model`。只发送可见课表表格文本或用户选择的一张截图，失败可重试或回退手动编辑。
- **设置**：学期名称、第一周起始日、周起始日、主题、节次作息、BYO API、JSON 备份导出/导入、适配帮助。
- **桌面小组件**：原生 `AppWidgetProvider` + `RemoteViews`，显示当前课程、下一节课和周次；只读本地快照，不发起网络请求。

## 模块依赖

```mermaid
flowchart TD
    APP["app：Compose Material 3 / Room / DataStore / Hilt / OkHttp / AppWidget"]
    CORE[":core：纯 Kotlin/JVM，不依赖 Android API"]
    ASSET["assets/adapters/huznu_zf.json<br/>学校入口、第一周、选择器、字段映射"]
    ROOM[(Room `courses`)]
    DS[(DataStore `settings`)]
    KEY["Android Keystore<br/>EncryptedSharedPreferences"]
    SNAP[(SharedPreferences<br/>`widget_snapshot`)]
    WIDGET["AppWidgetProvider / AlarmManager / BootReceiver"]
    NET["OkHttp / WebView<br/>仅 BYO API 与教务直连使用"]

    APP --> CORE
    APP --> ASSET
    APP --> ROOM
    APP --> DS
    APP --> KEY
    APP --> SNAP
    APP --> NET
    WIDGET --> SNAP
    WIDGET --> CORE
    ASSET --> ZF["core: ZfAdapterConfig + ZfTimetableParser"]
    CORE --> M["模型 / 周次计算 / 冲突检测"]
    CORE --> IMP["ImportCoordinator / ImportReviewer / 解析器"]
    CORE --> W["ScheduleResolver / WidgetSnapshotCodec"]
    CORE --> BAK["CourseBackupCodec"]
```

`ImportCoordinator` 只依赖 `ImportStore` 接口，Room 实现负责事务写入；`ScheduleResolver` 只接收快照对象和当前时间。核心模块目前使用 JVM 的 `java.time` 与 Jsoup，后续迁移 KMP 时可在保持接口语义的前提下替换日期库与 HTML 解析实现。

## 目录结构

```text
Course/
├── app/
│   ├── build.gradle.kts
│   ├── proguard-rules.pro
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── assets/adapters/huznu_zf.json
│       │   ├── java/com/enderman112/course/
│       │   │   ├── AppViewModel.kt       # 单一状态入口：课程、导入会话、BYO、设置
│       │   │   ├── CourseApp.kt / MainActivity.kt
│       │   │   ├── data/                 # Room、DataStore、Keystore、适配器配置源
│       │   │   ├── di/AppModule.kt       # Hilt 绑定
│       │   │   ├── importing/            # BYO 模型、流程、OkHttp 客户端、文件与图片
│       │   │   ├── ui/                   # 周/日视图、编辑器、导入校对、设置、帮助
│       │   │   └── widget/               # Provider、快照、同步、闹钟、广播
│       │   └── res/                      # 主题、组件布局、图标
│       └── test/                         # BYO 流程与 OkHttp MockWebServer 测试
├── core/
│   ├── build.gradle.kts
│   └── src/
│       ├── main/kotlin/com/enderman112/course/core/
│       │   ├── model/                    # Course、PeriodTime、WeekSpec、WeekCalculator
│       │   ├── domain/ConflictDetector.kt
│       │   ├── imports/                  # ImportCoordinator/Reviewer、文本与脱敏工具
│       │   ├── zf/                       # 适配配置、正方解析器、可见文本提取、脱敏报告
│       │   ├── widget/                   # WidgetSnapshot 与 ScheduleResolver
│       │   └── data/BackupCodec.kt
│       └── test/                         # 周次、冲突、校对、解析、快照、脱敏单测
├── docs/PLAN.md                          # 方案与实际实现状态
├── gradle/libs.versions.toml
├── gradlew / gradlew.bat / gradle/wrapper/
└── build.gradle.kts / settings.gradle.kts / gradle.properties
```

## 数据模型

### 课程（`core` 的 `Course`，Room 同名字段映射）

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

### 持久化

- **Room**：数据库 `course.db`，表 `courses`，字段与上表对应；DAO 支持 `observeAll`、`getAll`、`insert`、`update`、`deleteById`、`insertAll`、`clear`。`RoomCourseRepository.saveImported(courses, replaceExisting)` 在单个事务内完成“清空（可选）+ 批量插入”。当前 `version = 1`，尚无迁移。
- **DataStore Preferences**：`course_settings`，键为 `semester_name`、`first_week_start`、`week_start`、`theme`、`periods`（JSON）、`api_preset`、`api_base_url`、`api_model`。未手动改过第一周起始日时，默认取适配器配置的 `firstWeekStartDate`。
- **API Key**：`KeystoreApiKeyStore` 使用 Android Keystore 中的 AES256-GCM MasterKey 与 `EncryptedSharedPreferences` 保存密文，不进入 DataStore、Room、备份或日志；更换识别服务地址时必须重新输入 Key。
- **小组件快照**：`WidgetSnapshot(schemaVersion=1, semesterName, firstWeekStart, weekStart, periods, courses, savedAtEpochMs)` 编码后写入 `widget_snapshot` SharedPreferences（`commit` 同步落盘）。新增/编辑/删除课程、拖拽移动、确认导入、保存节次后会主动同步；App 进程内同时监听 Room + DataStore 变化（150 ms 防抖）更新快照。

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

// app
interface CourseRepository : ImportStore { /* courses: Flow<List<Course>>, add/update/delete/getById */ }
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

`ByoOutcome` 只有两种：`Ready(draft)` 进入校对；`NeedsManualFallback(message, canRetry)` 保留重试入口并始终提供“手动编辑”回退。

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

- `loginMode`：`WEBVIEW_MANUAL`。App 打开配置的 `entryUrl`（WebVPN 入口），由用户自己登录并点击进入课表；App 不接触账号密码。
- `timetablePath`：`/jwglxt/kbcx/xskbcx_cxXskbcxIndex.html`。从路径文件名提取 `xskbcx` 作为“已检测到课表页”的标记，不保存任何真实会话 URL，也不自动拼接待签名的 WebVPN 地址。
- `firstWeekStartDate`：`2026-09-07`。作为 App 第一周起始日的默认值；用户可在设置中修改为校历实际日期。
- `selectors` / `fieldLabels`：表格、课程块、标题选择器，以及节/周、周数、上课地点、教师、选课备注、调/补课前缀。解析器只读取 `ZfAdapterConfig`。
- 数据获取：仅在已检测到课表页（或用户主动点击“读取当前课表”）时，通过页面脚本读取当前页面 `<table>` 的 `outerHTML`，再交给解析器。`WebView` 禁止文件访问、混合内容与 JavaScript 弹窗；拦截非 https 跳转；离开页面时停止加载、销毁 WebView 并清除 WebView Cookie。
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

- macOS (arm64)，OpenJDK `17.0.21.1`，Gradle `9.9.4`，Android Gradle Plugin `9.5.3`，Kotlin `2.2.10`。
- Android SDK Platform `37`（`compileSdk = 37`，`targetSdk = 37`，`minSdk = 26`）。
- 依赖版本见 `gradle/libs.versions.toml`：Compose BOM `2025.12.01`、Material 3、Room `2.8.3`、DataStore `1.1.7`、Hilt `2.61`、OkHttp `5.1.0`、Jsoup `1.21.2` 等。小组件使用原生 AppWidget/RemoteViews（未使用 Glance）。

在项目根目录：

```bash
# local.properties 仅本机使用，已被 .gitignore 忽略
echo 'sdk.dir=/path/to/Android/sdk' > local.properties

# 首次运行 wrapper 需要能访问 services.gradle.org 下载 Gradle 9.9.4
./gradlew :core:test :app:testDebugUnitTest :app:assembleDebug

# 仅构建
./gradlew :app:assembleDebug

# 仅核心测试 / 仅 App 单测
./gradlew :core:test
./gradlew :app:testDebugUnitTest
```

已有本地 Gradle 9.9.4 且依赖缓存齐全时可离线构建：`gradle --offline :core:test :app:testDebugUnitTest :app:assembleDebug`。首次构建需要网络下载 Gradle 与 Maven 依赖。

- **Android Studio**：用支持 AGP `9.5.3` / Gradle `9.9.4` 的近期版本打开仓库根目录，使用 JDK 17 或受支持的新版 JDK 同步。较旧的 Android Studio 可能提示插件版本不兼容；此时可先在命令行完成构建。
- **构建产物**：`app/build/outputs/apk/debug/app-debug.apk`。本次交付的副本位于工作区 `artifacts/course-timetable-debug.apk`（`artifacts/` 被 Git 忽略，不推送到仓库）。
- **安装**：连接设备后 `adb install -r artifacts/course-timetable-debug.apk`，或直接运行构建产物；设备需 Android 8.0（API 26）及以上。
- 本次验证时工作区位于 OneDrive 同步目录，Gradle 直接执行受到文件写入限制，因此测试与构建是在临时目录副本中设置 `GRADLE_USER_HOME` 完成的；仓库源码本身没有为此做特殊改动。正常本地磁盘目录不受影响。

## 测试

| 范围 | 测试类 | 覆盖 |
|---|---|---|
| core（41 项） | `WeekSpecTest`、`WeekCalculatorTest` | 单/双周、多段周次、常见中文写法、非法输入、周起始日与日期计算 |
| | `ConflictDetectorTest` | 同格不同周不冲突、同周节次相交、自身排除、边界与多课冲突 |
| | `ImportPreviewTest` | 预览/校对不调用落库、确认才写入、无效项跳过、替换与追加、提交时复校 |
| | `ZfTimetableParserTest` | 适配器配置解码、真实表格结构夹具（节/周、单双周、教师、教室、调课/补课、同格多课、列表页）、脱敏适配报告 |
| | `WidgetResolverTest` | 当前/下一节、同格多课、非当前周、节次时间、下次刷新时间、快照与 JSON 备份编解码 |
| | `VisibleTextSanitizerTest` | BYO 文本只保留可见表格文本并移除 URL/脚本等 |
| app（10 项） | `ByoImportFlowTest` | 缺 Key 等配置失败回退、空课程回退、空截图回退、成功进入草稿 |
| | `OpenAiCompatibleByoRecognizerTest` | OkHttp MockWebServer 验证请求体（含文字与图片消息）、不泄漏 HTML/Cookie/URL、非 2xx、非 JSON、空课程、403 等失败路径 |

命令与本次结果：

```bash
./gradlew :core:test :app:testDebugUnitTest :app:assembleDebug
# BUILD SUCCESSFUL；core 41 tests / app 10 tests，failures=0 errors=0 skipped=0
```

`./gradlew :app:lintDebug` 已通过（0 errors，17 warnings，10 hints）；警告主要是 `UseKtx`、小组件布局硬编码文案、`ModifierParameter` 等非阻塞项，完整报告在 `app/build/reports/lint-results-debug.html`。未包含 Android Instrumentation/UI 测试；真实设备上的交互、通知权限与桌面小组件仍需人工验收。

## CI

GitHub Actions 工作流位于 `.github/workflows/android.yml`，在推送到 `main`、针对 `main` 的 Pull Request 以及手动触发时运行：

- 使用 JDK 17，安装 Android SDK 组件 `platforms;android-37.0`、`build-tools;36.0.0` 与 `platform-tools`。
- 执行 `./gradlew --no-daemon :core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`。
- 上传 core/app 测试报告与 lint 报告（保留 7 天）；构建成功时同时上传 Debug APK 构建产物。

当前 CI 结果见顶部徽章或仓库的 Actions 页面。

## 使用方式

1. 首次打开 App：在“设置”中核对第一周起始日（默认取适配器配置的 `2026-09-07`，请按学校校历调整）、周起始日与节次作息。
2. 首页右下角“导入课表”进入导入页，或“添加课程”直接手动录入。
3. 教务直连：选择“教务直连”，在 WebView 中自行完成学校登录并打开个人课表页；检测到课表页后点击读取，解析结果进入校对页。若登录页或页面不可用，改用文件、粘贴文本、用户 API 或手动添加。
4. 文件导入：选择 `.html/.htm` 课表页、`.json` 备份或文本文件。粘贴文本：支持直接粘贴正方课表 HTML 或按 `课程名|星期|节次|周次|教师|教室|备注` 编写的文本行。
5. 用户 API：可先在 BYO 配置中填写 DeepSeek 或自定义 OpenAI 兼容服务；再在导入页粘贴表格可见文字或选择截图，点击识别。识别失败可重试或用“手动编辑”回退。
6. 校对页逐项检查并勾选；确认导入后返回首页。需要先清空旧课表时，在校对页切换“替换现有课表”并完成二次确认。
7. 设置 → “导出 JSON 备份”可保存全部课程；“导入 JSON 备份”同样先进入校对页。
8. 添加小组件：长按桌面 → 小组件 → 找到“课表”，拖到桌面。先打开一次 App 或完成一次导入，让本地快照生成。

## 已知限制

- **未实机/模拟器验收**：本次只完成编译、JVM 单测与代码静态检查；界面布局、手势拖拽、WebView 实际登录流程、桌面小组件显示、开机/闹钟广播均未在设备上运行验证。首次真机测试应按上述使用方式逐条验收。
- **未做仪器化/UI 测试**；自动验证目前只有 JVM 单元测试、Debug 构建与 lint 静态检查。
- **小组件刷新时机依赖系统**：小组件内容始终读取本地快照；但“当前/下一节”的自动切换由 `AlarmManager` 本地闹钟 + 系统 AppWidget 更新共同驱动。非精确闹钟可能被 Android Doze 延迟，精确闹钟权限未授予时使用 `setAndAllowWhileIdle`；不同 ROM 的省电策略可能进一步延后刷新。App 被杀或断网不影响读取快照，但系统闹钟被清理时状态切换可能滞后，重新打开 App 或系统刷新后会恢复。未在真机上测试这些场景。
- **教务适配范围**：基础版仅内置当前学校正方教务；`loginMode` 当前只支持 `WEBVIEW_MANUAL`，`timetablePath` 只用于页面识别，不自动拼接 WebVPN 会话 URL；`timeoutSeconds` 当前只做配置校验，尚未强制 WebView 加载超时。列表页解析未用真实列表页样本验证。其他学校需按“适配帮助”提供脱敏材料后扩展配置/解析器。
- **BYO 在线服务未实际联网验收**：真实 DeepSeek 调用取决于账号可用模型名、额度与网络；默认模型名由需求指定为 `deepseek-flash`，若服务端不识别需在设置中更换。截图识别依赖所选 BYO 模型的视觉能力；本地没有 OCR。识别结果仍需人工在校对页检查。
- **WebView 兼容性**：部分学校登录页依赖旧版 WebView、银行/U盾插件、验证码或 http 资源，可能无法在 WebView 中登录；本 App 已禁止 http 跳转与混合内容，这类学校请改用文件/粘贴/BYO/手动路径。
- **文本行格式限制**：只支持约定的管道分隔行格式；粘贴文本中的 HTML 仅按内置正方适配器解析。未适配学校页面请走 BYO（可见表格文本/截图）或手动添加。
- **单课表、单学期**：没有多学期/多课表切换；JSON 备份仅含课程，不含设置与 API Key；Room 尚无迁移，后续升级数据结构需要提供 Migration。
- **导入草稿只在内存**：App 进程被系统回收后，未确认的校对草稿会丢失，需要重新导入；已确认的课程不受影响。
- **主题与界面**：使用单一 Material 3 配色体系，未提供多套皮肤或字体大小设置。

## 下一步建议

1. 在真机（至少 Android 12/14 各一台）完成 UI、WebView 登录、导入校对、拖拽冲突、桌面小组件断网/杀进程/重启场景验收，并补充仪器化测试与截图。
2. 用真实登录后的正方表格页与列表页样本回归 `huznu_zf.json`，确认校历 `firstWeekStartDate`、调/补课前缀与桌面小组件显示；补充列表页夹具。
3. 在现有 CI 上增加依赖更新（Dependabot）与 Release 构建；添加签名配置前不要把 keystore 提交仓库。
4. 接入真实 BYO 服务做提示词效果评估，补充 JSON 解析鲁棒性与多模态模型降级；如有需要再考虑本地 OCR，基础版保持手动回退。
5. 后续迭代：多课表/多学期与 Room Migration、从适配帮助反馈中沉淀第二所学校配置、小组件配置页（选择显示当前/下一节样式）与更细的闹钟权限引导。

## 许可证

本项目采用 [MIT + NO CLAUDE License (MITNC-1.0)](LICENSE)，SPDX 标识为 `LicenseRef-MITNC-1.0`。该许可证以 MIT 为基础，但明确排除 Anthropic 及其关联方，以及为其运营或控制的 Claude 等系统使用本项目；它不是 OSI 认可的开源许可证。具体定义、排除范围和条款以 [LICENSE](LICENSE) 原文为准。

---

[![](https://img.shields.io/badge/powered_by-dsh-4D6BFE?style=flat-square&logo=deepseek&logoColor=white)](https://github.com/deepseek-ai/deepseek-harness)
