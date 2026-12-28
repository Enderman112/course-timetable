# iosApp（iOS 占位）

这里是未来 SwiftUI 端的占位，不是可运行工程：还没有 `.xcodeproj`、共享 Kotlin 框架、iOS 数据实现或 WidgetKit 扩展，也不参与当前的 Gradle 构建和 Android CI。`CourseApp.swift` 与 `ContentView.swift` 只是入口和占位页面。完整的 iOS 原生方案（SwiftUI + KMP XCFramework + SwiftData + 考试/本地通知 + WidgetKit）见 [docs/iOS_IMPLEMENTATION_PLAN.md](../docs/iOS_IMPLEMENTATION_PLAN.md)，目前等待确认后再实现。

## 当前依赖方向

```text
app (Android Compose / DI / AppWidget) ──> data (Room / DataStore / Keystore / OkHttp) ──> core (模型 / 用例 / 端口)
iosApp (SwiftUI 占位) ···> 未来的 shared (KMP XCFramework) + Swift 平台实现
```

`core` 里的模型、`ImportCoordinator`、`ScheduleResolver`、`ByoImportFlow` 和以下接口不依赖 Android 类型，是未来 iOS 继续复用或实现边界的落点：

| 边界 | core 接口 | 未来 iOS 实现方向 |
|---|---|---|
| 课程/考试存储 | `core.repository.CourseRepository`（扩展考试端口） | SwiftData `@Model`（`CourseRecord` / `ExamRecord` 等）+ `CourseStore` / `ExamStore`；@Model 不直接持有 KMP 类型 |
| 设置 | `core.settings.SettingsRepository` | SwiftData / App Group 设置存储，替换 DataStore；版本规则复用 `SettingsVersions` |
| API Key | `core.security.ApiKeyStore` | Keychain 实现，禁止 UserDefaults / 明文文件 |
| BYO 识别 | `core.byo.ByoRecognizer` | URLSession 实现 OpenAI 兼容请求；复用 `ByoImportFlow` 的输入限制、结果与回退语义 |
| 课表解析 | `core.zf.ZfTimetableParser` / `ZfAdapterConfig` | 复用适配器配置与导入校对；先处理 Jsoup 与 `java.time` 的跨平台替代 |
| 小组件 | `core.widget.ScheduleResolver` / `WidgetSnapshot`（新增考试排程） | WidgetKit 自建 `ModelContainer`，与主 App 经 App Group 指向同一 SwiftData store；时间线由课程/考试起止点与午夜生成，不依赖网络或后台刷新 |

Android 专属实现留在 `data`：`RoomCourseRepository`、`DataStoreSettingsRepository`、`KeystoreApiKeyStore`、`OpenAiCompatibleByoRecognizer`、`AdapterConfigSource`、`ImportFileReader`、`ImagePreparer`。iOS 的文件选择、图片压缩、WebView 登录和截图能力应各自用平台 API 实现，不要把 Android 类型带入 `core`。

## 后续接入顺序

1. 修复本机 CoreSimulator/`simctl`，确认 Kotlin/Native 与 Xcode 27.3/iOS SDK 的兼容性；确认方案中的模块命名（推荐把 `core` 迁为 KMP `shared`）与考试字段。
2. 把共享逻辑迁为 Kotlin Multiplatform（保留 JVM target，供 Android 与现有单测使用），用 `kotlinx-datetime` 替代 `java.time`、Ksoup 替代 Jsoup，导出 `Shared.xcframework`。
3. 新建 Xcode 工程与 App Group，先实现 SwiftData Store（课程、版本、作息、考试）和 KMP DTO 映射；所有导入确认前不写库。
4. 用 SwiftUI 实现课表周/日视图（七列同屏、三档间距、完整教室/备注、长标题）、课程编辑与多版本设置，随后实现统一导入校对页、WKWebView 适配器、文件/粘贴、BYO（Keychain + URLSession + 失败回退）与适配帮助。
5. 增加考试列表/编辑/倒计时、Exam 导入与 JSON 备份，以及 `UNUserNotificationCenter` 本地考试提醒；最后补 WidgetKit 的当前/下一节、整周课表、考试小组件，并用模拟器/真机回归断网、杀进程后的本地显示。

在完成这些步骤前，Android 构建、测试与交付不依赖本目录。
