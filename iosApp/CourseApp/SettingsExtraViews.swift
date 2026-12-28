import SwiftUI
import PhotosUI
import UniformTypeIdentifiers
import UIKit

struct ByoConfigView: View {
    @EnvironmentObject private var model: AppModel
    @State private var loaded = false
    @State private var preset = "DEEPSEEK"
    @State private var baseUrl = "https://api.deepseek.com"
    @State private var modelName = "deepseek-flash"
    @State private var apiKey = ""

    var body: some View {
        ZStack {
            ScreenBackground()
            VStack(spacing: 0) {
                BackButton(title: "用户 API 识别") { model.pop() }
                ScrollView {
                    VStack(alignment: .leading, spacing: 12) {
                        NoticeBanner(text: "这是教务直连失败或学校未适配时的回退路径。识别结果不会直接入库，仍会进入校对页，由你确认后保存。")
                        FieldLabel(text: "服务类型")
                        HStack(spacing: 8) {
                            ChoiceChip(title: "DeepSeek（默认）", selected: preset == "DEEPSEEK") {
                                preset = "DEEPSEEK"
                                baseUrl = Kmp.defaultByoBaseUrl()
                                modelName = Kmp.defaultByoModel()
                            }
                            ChoiceChip(title: "自定义兼容服务", selected: preset == "CUSTOM") {
                                preset = "CUSTOM"
                            }
                        }
                        CardSurface {
                            VStack(alignment: .leading, spacing: 10) {
                                if preset == "DEEPSEEK" {
                                    Text("DeepSeek · \(modelName)").font(.system(size: 17, weight: .semibold))
                                    Text("Base URL：\(baseUrl)").font(.system(size: 12)).foregroundStyle(.secondary)
                                    Text("Model：\(modelName)").font(.system(size: 12)).foregroundStyle(.secondary)
                                } else {
                                    InputField(title: "Base URL *", text: $baseUrl, keyboard: .URL)
                                    InputField(title: "Model *", text: $modelName)
                                }
                                Text("接口：OpenAI 兼容的 Chat Completions（\(preset == "DEEPSEEK" ? "DeepSeek 默认接入 deepseek-flash" : "自定义服务")）")
                                    .font(.system(size: 12)).foregroundStyle(.secondary)
                            }
                        }
                        CardSurface {
                            VStack(alignment: .leading, spacing: 8) {
                                SecureField(model.apiKeyConfigured ? "已保存 API Key（输入新 Key 可覆盖）" : "API Key", text: $apiKey)
                                    .textInputAutocapitalization(.never)
                                    .autocorrectionDisabled()
                                    .padding(.horizontal, 12).padding(.vertical, 11)
                                    .background(Color.white.opacity(0.78), in: RoundedRectangle(cornerRadius: 12))
                                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color.black.opacity(0.1)))
                                    .accessibilityIdentifier("byo_config_key")
                                Text(model.apiKeyConfigured ? "API Key 已保存在系统 Keychain 中；留空保存不会修改已有 Key。" : "尚未保存 API Key；没有 Key 时无法调用识别。")
                                    .font(.system(size: 12)).foregroundStyle(.secondary)
                                if model.apiKeyConfigured {
                                    Button("清除已保存的 API Key") {
                                        model.clearApiKey()
                                        model.showToast("已清除 API Key")
                                    }
                                    .font(.system(size: 12, weight: .semibold)).foregroundStyle(Brand.red)
                                }
                            }
                        }
                        VStack(alignment: .leading, spacing: 6) {
                            Label("Key 与隐私", systemImage: "lock.fill").font(.system(size: 15, weight: .semibold))
                            Text("API Key 只通过系统 Keychain 加密保存，不进入课程数据、导出文件、日志或小组件快照。\n\n识别时只发送脱敏后的课表页可见表格文本，或你明确选择的一张截图；不发送 Cookie、密码、完整 HTML 或网址。")
                                .font(.system(size: 12)).foregroundStyle(.secondary)
                                .fixedSize(horizontal: false, vertical: true)
                        }
                        .padding(14).frame(maxWidth: .infinity, alignment: .leading)
                        .background(Color.white.opacity(0.65), in: RoundedRectangle(cornerRadius: 14))
                    }
                    .padding(.horizontal, 18).padding(.bottom, 24)
                }
                Button {
                    save()
                } label: {
                    Text("保存配置")
                }
                .buttonStyle(PrimaryButtonStyle())
                .padding(.horizontal, 18).padding(.bottom, 12)
                .accessibilityIdentifier("byo_config_save")
            }
        }
        .toolbar(.hidden, for: .navigationBar)
        .navigationBarBackButtonHidden(true)
        .onAppear {
            guard !loaded else { return }
            loaded = true
            preset = model.settings.apiPreset
            baseUrl = model.settings.apiBaseUrl
            modelName = model.settings.apiModel
        }
    }

    private func save() {
        if preset == "CUSTOM" {
            guard baseUrl.trimmingCharacters(in: .whitespacesAndNewlines).lowercased().hasPrefix("https://") else {
                model.showToast("Base URL 必须以 https:// 开头")
                return
            }
        }
        guard !modelName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else {
            model.showToast("Model 不能为空")
            return
        }
        if let error = model.saveApiConfig(preset: preset, baseUrl: baseUrl, model: modelName, newKey: apiKey) {
            model.showToast(error)
        } else {
            model.showToast("API 配置已保存")
            model.pop()
        }
    }
}

struct AdaptHelpView: View {
    @EnvironmentObject private var model: AppModel
    @State private var systemType = "正方教务（新版）"
    @State private var descriptionText = ""
    @State private var includeHtml = false
    @State private var htmlText = ""
    @State private var includeScreenshot = false
    @State private var pickedItem: PhotosPickerItem?
    @State private var screenshotData: Data?
    @State private var screenshotError: String?
    @State private var showHtmlImporter = false
    @State private var report: String?
    @State private var shareItems: [Any] = []
    @State private var showShare = false

    private let systemTypes = ["正方教务（新版）", "正方教务（旧版）", "强智教务", "其他未知系统"]

    var body: some View {
        ZStack {
            ScreenBackground()
            VStack(spacing: 0) {
                BackButton(title: "适配帮助") { model.pop() }
                ScrollView {
                    VStack(alignment: .leading, spacing: 12) {
                        NoticeBanner(text: "帮助适配未支持的学校。请只提供脱敏后的课表页 HTML 或截图 + 系统类型 + 说明；不要提供账号、密码、Cookie、Token 或带票据的完整网址。")
                        CardSurface {
                            VStack(alignment: .leading, spacing: 10) {
                                FieldLabel(text: "系统类型 *")
                                Picker("系统类型", selection: $systemType) {
                                    ForEach(systemTypes, id: \.self) { Text($0).tag($0) }
                                }
                                .pickerStyle(.menu)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                InputField(title: "说明（页面路径、字段差异、失败现象等）", text: $descriptionText, axis: .vertical)
                            }
                        }
                        Toggle(isOn: $includeHtml) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text("附带课表页 HTML").font(.system(size: 14, weight: .semibold))
                                Text("可粘贴，或选择 .html / .txt 文件；报告生成时会自动移除脚本、表单与敏感属性。")
                                    .font(.system(size: 11)).foregroundStyle(.secondary)
                            }
                        }
                        .padding(12).background(Color.white.opacity(0.68), in: RoundedRectangle(cornerRadius: 14))
                        if includeHtml {
                            VStack(alignment: .leading, spacing: 8) {
                                Button("选择 HTML / 文本文件") { showHtmlImporter = true }
                                    .buttonStyle(SecondaryButtonStyle())
                                TextEditor(text: $htmlText)
                                    .font(.system(size: 11, design: .monospaced))
                                    .frame(height: 190)
                                    .scrollContentBackground(.hidden)
                                    .padding(4)
                                    .background(Color.white.opacity(0.75), in: RoundedRectangle(cornerRadius: 12))
                                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color.black.opacity(0.1)))
                                    .accessibilityIdentifier("adapt_html")
                            }
                        }
                        Toggle(isOn: $includeScreenshot) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text("附带课表页截图").font(.system(size: 14, weight: .semibold))
                                Text("请先裁掉或遮挡姓名、学号、账号等个人信息；只选择一张图片。")
                                    .font(.system(size: 11)).foregroundStyle(.secondary)
                            }
                        }
                        .padding(12).background(Color.white.opacity(0.68), in: RoundedRectangle(cornerRadius: 14))
                        if includeScreenshot {
                            CardSurface {
                                VStack(alignment: .leading, spacing: 8) {
                                    PhotosPicker(selection: $pickedItem, matching: .images) {
                                        Label(screenshotData == nil ? "选择脱敏后的课表截图" : "更换截图", systemImage: "photo")
                                            .font(.system(size: 14, weight: .semibold))
                                    }
                                    if let screenshotData, let image = UIImage(data: screenshotData) {
                                        Image(uiImage: image).resizable().scaledToFit().frame(maxHeight: 180)
                                            .clipShape(RoundedRectangle(cornerRadius: 12))
                                    }
                                    if let screenshotError {
                                        Text(screenshotError).font(.system(size: 12)).foregroundStyle(Brand.red)
                                    }
                                }
                            }
                        }
                        if let report {
                            SectionLabel(text: "脱敏后的帮助报告")
                            Text(report)
                                .font(.system(size: 11, design: .monospaced))
                                .textSelection(.enabled)
                                .padding(12)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .background(Color.white.opacity(0.78), in: RoundedRectangle(cornerRadius: 12))
                                .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color.black.opacity(0.08)))
                            Button {
                                shareReport()
                            } label: {
                                Label("通过系统分享提交反馈", systemImage: "square.and.arrow.up")
                            }
                            .buttonStyle(PrimaryButtonStyle())
                        } else {
                            Button(action: generateReport) {
                                Label("生成脱敏帮助报告", systemImage: "checkmark.shield")
                            }
                            .buttonStyle(PrimaryButtonStyle())
                            .accessibilityIdentifier("adapt_generate")
                        }
                    }
                    .padding(.horizontal, 18).padding(.bottom, 24)
                }
            }
        }
        .toolbar(.hidden, for: .navigationBar)
        .navigationBarBackButtonHidden(true)
        .fileImporter(isPresented: $showHtmlImporter, allowedContentTypes: [.html, .plainText]) { result in
            if case .success(let url) = result {
                let accessed = url.startAccessingSecurityScopedResource()
                defer { if accessed { url.stopAccessingSecurityScopedResource() } }
                if let text = try? String(contentsOf: url, encoding: .utf8) {
                    htmlText = text
                } else {
                    model.showToast("无法读取 HTML 文件")
                }
            }
        }
        .onChange(of: pickedItem) { _, item in
            guard let item else { return }
            screenshotError = nil
            report = nil
            Task {
                do {
                    let raw = try await item.loadTransferable(type: Data.self)
                    guard let raw, let image = UIImage(data: raw) else {
                        screenshotError = "无法读取所选图片"
                        return
                    }
                    screenshotData = image.jpegData(compressionQuality: 0.82)
                } catch {
                    screenshotError = "读取图片失败：\(error.localizedDescription)"
                }
            }
        }
        .onChange(of: includeHtml) { _, _ in report = nil }
        .onChange(of: includeScreenshot) { _, _ in report = nil }
        .onChange(of: htmlText) { _, _ in report = nil }
        .onChange(of: systemType) { _, _ in report = nil }
        .onChange(of: descriptionText) { _, _ in report = nil }
        .sheet(isPresented: $showShare) {
            ActivitySheet(items: shareItems)
        }
    }

    private func generateReport() {
        let description = descriptionText.trimmingCharacters(in: .whitespacesAndNewlines)
        let html = includeHtml ? htmlText : nil
        guard !description.isEmpty || (html?.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty == false) ||
                (includeScreenshot && screenshotData != nil) else {
            model.showToast("请至少填写说明，或提供 HTML / 截图")
            return
        }
        report = Kmp.buildAdaptationReport(
            systemType: systemType,
            description: description,
            html: html,
            screenshotIncluded: includeScreenshot && screenshotData != nil,
            nowText: DateUtils.localDateTimeString(Date()),
        )
    }

    private func shareReport() {
        guard let report else { return }
        var items: [Any] = [report]
        if includeScreenshot, let screenshotData {
            let file = FileManager.default.temporaryDirectory.appendingPathComponent("course-adapt-screenshot.jpg")
            if (try? screenshotData.write(to: file, options: .atomic)) != nil {
                items.append(file)
            }
        }
        shareItems = items
        showShare = true
    }
}
