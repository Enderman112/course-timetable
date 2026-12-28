# iosApp（iOS 占位）

这里是未来 SwiftUI 端的占位，不是可运行工程：还没有 `.xcodeproj`、共享 Kotlin 框架、iOS 数据实现或 WidgetKit 扩展，也不参与当前的 Gradle 构建和 Android CI。`CourseApp.swift` 与 `ContentView.swift` 只是入口和占位页面。

## 当前依赖方向

```text
app (Android Compose / DI / AppWidget) ──> data (Room / DataStore / Keystore / OkHttp) ──> core (模型 / 用例 / 端口)
iosApp (SwiftUI 占位) ···> 未来的共享 core / Swift 平台实现
```

`core` 里的模型、`ImportCoordinator`、`ScheduleResolver`、`ByoImportFlow` 和以下接口不依赖 Android 类型，是未来 iOS 继续复用或实现边界的落点：

| 边界 | core 接口 | 未来 iOS 实现方向 |
|---|---|---|
| 课程存储 | `core.repository.CourseRepository` | SQLDelight / Core Data / 文件实现，替换 Room |
| 设置 | `core.settings.SettingsRepository` | UserDefaults 或共享 KMP 设置实现，替换 DataStore |
| API Key | `core.security.ApiKeyStore` | Keychain 实现，禁止 UserDefaults / 明文文件 |
| BYO 识别 | `core.byo.ByoRecognizer` | URLSession 实现 OpenAI 兼容请求；复用 `ByoImportFlow` 的输入限制、结果与回退语义 |
| 课表解析 | `core.zf.ZfTimetableParser` / `ZfAdapterConfig` | 复用适配器配置与导入校对；先处理 Jsoup 与 `java.time` 的跨平台替代 |
| 小组件 | `core.widget.ScheduleResolver` / `WidgetSnapshot` | WidgetKit + App Group 读取本地快照，不走网络 |

Android 专属实现留在 `data`：`RoomCourseRepository`、`DataStoreSettingsRepository`、`KeystoreApiKeyStore`、`OpenAiCompatibleByoRecognizer`、`AdapterConfigSource`、`ImportFileReader`、`ImagePreparer`。iOS 的文件选择、图片压缩、WebView 登录和截图能力应各自用平台 API 实现，不要把 Android 类型带入 `core`。

## 后续接入顺序

1. 把 `core` 迁为 Kotlin Multiplatform（保留 JVM target，供 Android 与现有单测使用），补 `iosArm64` / `iosSimulatorArm64`，以 XCFramework 或 Swift Package 暴露。
2. 将 `java.time` 换为 `kotlinx-datetime`，将 Jsoup 换为跨平台 HTML 解析或平台实现；保持周次、节次、冲突、校对与快照的接口语义不变。
3. 在 Xcode 新建 `iosApp` 工程，引入共享框架；先实现 SwiftUI 的周/日视图与手动编辑。
4. 按上表用 Keychain / URLSession / 本地存储实现 core 端口，所有导入仍只进入核对页，确认后落库。
5. 最后补 WidgetKit 扩展与 App Group 快照，并用模拟器 / 真机回归断网、杀进程后的当前/下一节显示。

在完成这些步骤前，Android 构建、测试与交付不依赖本目录。
