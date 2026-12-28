import SwiftUI
import PhotosUI
import UIKit

struct ByoImportView: View {
    @EnvironmentObject private var model: AppModel
    let startWithScreenshot: Bool

    @State private var useImage: Bool
    @State private var text = ""
    @State private var pickedItem: PhotosPickerItem?
    @State private var imageData: Data?
    @State private var imageError: String?
    @State private var apiKeyInput = ""
    @State private var busy = false
    @State private var localError: String?

    init(startWithScreenshot: Bool) {
        self.startWithScreenshot = startWithScreenshot
        _useImage = State(initialValue: startWithScreenshot)
    }

    private var baseUrl: String { model.settings.apiBaseUrl }
    private var modelName: String { model.settings.apiModel }

    var body: some View {
        ZStack {
            ScreenBackground()
            VStack(spacing: 0) {
                BackButton(title: "用户 API 识别") { model.pop() }
                ScrollView {
                    VStack(alignment: .leading, spacing: 12) {
                        NoticeBanner(text: "这是教务直连失败或学校未适配时的回退路径。识别结果不会直接入库，仍会进入校对页，由你确认后保存。")
                        CardSurface {
                            VStack(alignment: .leading, spacing: 8) {
                                HStack {
                                    Text(model.settings.apiPreset == "DEEPSEEK" ? "DeepSeek · \(modelName)" : "自定义服务 · \(modelName)")
                                        .font(.system(size: 15, weight: .semibold))
                                    Spacer()
                                    Button("修改配置") { model.path.append(AppRoute.byo) }
                                        .font(.system(size: 12, weight: .semibold))
                                }
                                Text("Base URL：\(baseUrl)").font(.system(size: 11)).foregroundStyle(.secondary)
                                Text("接口：OpenAI 兼容的 Chat Completions").font(.system(size: 11)).foregroundStyle(.secondary)
                                if model.apiKeyConfigured {
                                    Label("API Key 已加密保存；留空则继续使用已保存的 Key", systemImage: "lock.fill")
                                        .font(.system(size: 11)).foregroundStyle(Brand.green)
                                } else {
                                    SecureField("API Key（需要先填写并保存）", text: $apiKeyInput)
                                        .textInputAutocapitalization(.never)
                                        .autocorrectionDisabled()
                                        .padding(.horizontal, 12).padding(.vertical, 10)
                                        .background(Color.white.opacity(0.78), in: RoundedRectangle(cornerRadius: 10))
                                        .overlay(RoundedRectangle(cornerRadius: 10).stroke(Color.black.opacity(0.1)))
                                        .accessibilityIdentifier("byo_api_key")
                                    if !apiKeyInput.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                                        Text("保存时将使用 Android 等价的系统安全存储（iOS Keychain）加密保存。")
                                            .font(.system(size: 11)).foregroundStyle(.secondary)
                                    }
                                }
                                Text("只发送下面脱敏后的可见表格文本，或你明确选择的一张截图；不发送 Cookie、密码、完整 HTML 或网址。")
                                    .font(.system(size: 11)).foregroundStyle(.secondary)
                            }
                        }

                        HStack(spacing: 8) {
                            ChoiceChip(title: "发送表格文本", selected: !useImage) { useImage = false }
                            ChoiceChip(title: "发送一张截图", selected: useImage) { useImage = true }
                        }

                        if useImage {
                            CardSurface {
                                VStack(alignment: .leading, spacing: 8) {
                                    PhotosPicker(selection: $pickedItem, matching: .images) {
                                        Label(imageData == nil ? "选择课表截图" : "更换截图", systemImage: "photo")
                                            .font(.system(size: 14, weight: .semibold))
                                            .frame(maxWidth: .infinity).padding(.vertical, 10)
                                    }
                                    if let imageData, let uiImage = UIImage(data: imageData) {
                                        Image(uiImage: uiImage)
                                            .resizable().scaledToFit()
                                            .frame(maxHeight: 210)
                                            .clipShape(RoundedRectangle(cornerRadius: 12))
                                    }
                                    if let imageError {
                                        Text(imageError).font(.system(size: 12)).foregroundStyle(Brand.red)
                                    }
                                    Text("只显示当前课表表格区域，避免包含账号信息。截图会压缩为 JPEG 后仅发送给上方配置的 API。")
                                        .font(.system(size: 11)).foregroundStyle(.secondary)
                                }
                            }
                        } else {
                            ZStack(alignment: .topLeading) {
                                TextEditor(text: $text)
                                    .font(.system(size: 13))
                                    .frame(minHeight: 190)
                                    .scrollContentBackground(.hidden)
                                    .padding(6)
                                    .background(Color.white.opacity(0.75), in: RoundedRectangle(cornerRadius: 14))
                                    .overlay(RoundedRectangle(cornerRadius: 14).stroke(Color.black.opacity(0.1)))
                                    .accessibilityIdentifier("byo_text")
                                if text.isEmpty {
                                    Text("粘贴课表页上可见的表格文字（不含账号、Cookie 或完整 HTML）")
                                        .font(.system(size: 13)).foregroundStyle(.secondary).padding(16).allowsHitTesting(false)
                                }
                            }
                        }

                        if let error = localError ?? model.byoErrorMessage {
                            VStack(alignment: .leading, spacing: 8) {
                                Text("识别失败：\(error)").font(.system(size: 13, weight: .semibold)).foregroundStyle(Brand.red)
                                Text("可以重试，或改用其他方式继续录入；任何失败都不会改动本地课程。")
                                    .font(.system(size: 12)).foregroundStyle(.secondary)
                                HStack(spacing: 8) {
                                    Button("手动添加课程") {
                                        model.byoErrorMessage = nil
                                        model.path.append(AppRoute.courseEditor(editId: nil))
                                    }
                                    .buttonStyle(SecondaryButtonStyle())
                                    Button("修改 API 配置") {
                                        model.byoErrorMessage = nil
                                        model.path.append(AppRoute.byo)
                                    }
                                    .buttonStyle(SecondaryButtonStyle())
                                }
                            }
                            .padding(12)
                            .background(Color(hex: 0xFCEDEA), in: RoundedRectangle(cornerRadius: 12))
                        }
                    }
                    .padding(.horizontal, 18).padding(.bottom, 24)
                }
                Button(action: recognize) {
                    if busy {
                        HStack(spacing: 8) {
                            ProgressView().tint(.white)
                            Text("正在调用 API 识别…")
                        }
                    } else {
                        Text("调用 API 并生成校对预览")
                    }
                }
                .buttonStyle(PrimaryButtonStyle())
                .disabled(busy || (useImage ? imageData == nil : text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty))
                .opacity((busy || (useImage ? imageData == nil : text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)) ? 0.45 : 1)
                .padding(.horizontal, 18).padding(.bottom, 12)
                .accessibilityIdentifier("byo_call_api")
            }
        }
        .toolbar(.hidden, for: .navigationBar)
        .navigationBarBackButtonHidden(true)
        .onAppear {
            if text.isEmpty, let prefill = model.byoPrefill { text = prefill }
        }
        .onChange(of: pickedItem) { _, item in
            guard let item else { return }
            imageError = nil
            Task {
                do {
                    let raw = try await item.loadTransferable(type: Data.self)
                    guard let raw, let image = UIImage(data: raw) else {
                        imageError = "无法读取所选图片"
                        return
                    }
                    imageData = Self.compressedJpeg(image)
                } catch {
                    imageError = "读取图片失败：\(error.localizedDescription)"
                }
            }
        }
    }

    private func recognize() {
        localError = nil
        model.byoErrorMessage = nil
        let key = apiKeyInput.trimmingCharacters(in: .whitespacesAndNewlines)
        if !key.isEmpty {
            if let error = model.saveApiConfig(
                preset: model.settings.apiPreset,
                baseUrl: model.settings.apiBaseUrl,
                model: model.settings.apiModel,
                newKey: key,
            ) {
                localError = error
                return
            }
            apiKeyInput = ""
        }
        if !model.apiKeyConfigured {
            localError = "请先填写并保存 API Key"
            return
        }
        guard let url = Self.chatEndpoint(baseUrl: baseUrl), url.scheme?.lowercased() == "https" else {
            localError = "Base URL 必须以 https:// 开头，且应是有效的 OpenAI 兼容服务地址"
            return
        }
        guard !modelName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else {
            localError = "Model 不能为空，请先修改 API 配置"
            return
        }
        guard let apiKey = KeychainStore.readKey(), !apiKey.isEmpty else {
            localError = "无法读取已保存的 API Key，请重新填写"
            return
        }

        var messages: [[String: Any]] = [["role": "system", "content": Kmp.byoSystemPrompt()]]
        if useImage, let imageData {
            messages.append([
                "role": "user",
                "content": [
                    ["type": "text", "text": "请识别这张课表截图中的课程，并只返回规定的 JSON。"],
                    ["type": "image_url", "image_url": ["url": "data:image/jpeg;base64,\(imageData.base64EncodedString())"]],
                ],
            ])
        } else {
            messages.append(["role": "user", "content": Kmp.prepareByoText(text)])
        }
        guard let body = try? JSONSerialization.data(withJSONObject: [
            "model": modelName,
            "messages": messages,
            "temperature": 0.0,
        ]) else {
            localError = "无法构造请求"
            return
        }
        var request = URLRequest(url: url)
        request.httpMethod = "POST"
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.setValue("Bearer \(apiKey)", forHTTPHeaderField: "Authorization")
        request.timeoutInterval = 90
        request.httpBody = body
        busy = true
        Task {
            do {
                let (data, response) = try await URLSession.shared.data(for: request)
                let status = (response as? HTTPURLResponse)?.statusCode ?? 0
                guard (200..<300).contains(status) else {
                    await MainActor.run {
                        busy = false
                        model.finishByoResponse("", imageSource: useImage, failure: "服务返回 HTTP \(status)，请检查 Key、Base URL 与模型名称")
                    }
                    return
                }
                guard let root = try JSONSerialization.jsonObject(with: data) as? [String: Any],
                      let choices = root["choices"] as? [[String: Any]],
                      let message = choices.first?["message"] as? [String: Any],
                      let content = message["content"] as? String
                else {
                    await MainActor.run {
                        busy = false
                        model.finishByoResponse("", imageSource: useImage, failure: "服务响应不是 OpenAI Chat Completions 格式")
                    }
                    return
                }
                await MainActor.run {
                    busy = false
                    model.finishByoResponse(content, imageSource: useImage)
                }
            } catch {
                await MainActor.run {
                    busy = false
                    model.finishByoResponse("", imageSource: useImage, failure: "网络或调用失败：\(error.localizedDescription)")
                }
            }
        }
    }

    private static func chatEndpoint(baseUrl: String) -> URL? {
        let trimmed = baseUrl.trimmingCharacters(in: .whitespacesAndNewlines).trimmingCharacters(in: CharacterSet(charactersIn: "/"))
        let endpoint = trimmed.hasSuffix("/chat/completions") ? trimmed : trimmed + "/chat/completions"
        return URL(string: endpoint)
    }

    private static func compressedJpeg(_ image: UIImage) -> Data? {
        let maxSide: CGFloat = 1600
        let longest = max(image.size.width, image.size.height)
        guard longest > 0 else { return nil }
        let scale = min(1, maxSide / longest)
        let size = CGSize(width: image.size.width * scale, height: image.size.height * scale)
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        let rendered = UIGraphicsImageRenderer(size: size, format: format).image { _ in
            image.draw(in: CGRect(origin: .zero, size: size))
        }
        return rendered.jpegData(compressionQuality: 0.72)
    }
}
