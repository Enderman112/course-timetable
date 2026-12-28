import SwiftUI
import WebKit
import UIKit

struct ZhengWebScreen: View {
    @EnvironmentObject private var model: AppModel
    let adapterId: String
    @StateObject private var controller: ZhengWebController
    @State private var parsing = false
    @State private var parsingByo = false

    init(adapterId: String) {
        self.adapterId = adapterId
        let adapter = Kmp.adapterConfigs().first(where: { $0.id == adapterId }) ?? Kmp.defaultAdapter()
        _controller = StateObject(wrappedValue: ZhengWebController(adapter: adapter))
    }

    private var adapter: AdapterConfig? { controller.adapter }

    var body: some View {
        ZStack {
            ScreenBackground()
            VStack(spacing: 0) {
                HStack {
                    BackButton(title: "教务直连") {
                        controller.cleanup()
                        model.pop()
                    }
                    Spacer()
                    Button("网页后退") { controller.webView.goBack() }
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundStyle(controller.canGoBack ? Brand.primary : .gray.opacity(0.6))
                        .disabled(!controller.canGoBack)
                }
                .padding(.trailing, 18)
                HStack(spacing: 8) {
                    Pill(text: "请登录并打开个人课表查询", foreground: Brand.red, background: Color(hex: 0xFCEDEA))
                    Spacer()
                    Text(controller.pageTitle.isEmpty ? controller.host : controller.pageTitle)
                        .font(.system(size: 12, weight: .medium))
                        .foregroundStyle(.secondary)
                        .lineLimit(1)
                }
                .padding(.horizontal, 18).padding(.bottom, 6)
                if let url = controller.url {
                    Text(url)
                        .font(.system(size: 10)).foregroundStyle(.secondary)
                        .lineLimit(1).truncationMode(.middle)
                        .padding(.horizontal, 18).padding(.bottom, 4)
                }
                Divider().opacity(0.35)
                ZStack {
                    ZhengWebContainer(controller: controller)
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                    if controller.isLoading && controller.url == nil {
                        ProgressView("正在打开学校教务系统…")
                    }
                    if parsing || parsingByo {
                        Color.white.opacity(0.7).ignoresSafeArea()
                        VStack(spacing: 10) {
                            ProgressView()
                            Text(parsingByo ? "正在提取可见课表文本…" : "正在解析当前课表…")
                                .font(.system(size: 13, weight: .semibold))
                        }
                    }
                }
                if let notice = controller.notice {
                    Text(notice)
                        .font(.system(size: 12, weight: .medium))
                        .foregroundStyle(Brand.red)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(.horizontal, 16).padding(.top, 8)
                }
                VStack(alignment: .leading, spacing: 8) {
                    HStack(spacing: 10) {
                        Button {
                            parseCurrent()
                        } label: {
                            Text("解析当前课表")
                                .font(.system(size: 15, weight: .semibold))
                                .frame(maxWidth: .infinity).padding(.vertical, 12)
                                .foregroundStyle(.white)
                                .background(Brand.primary, in: Capsule())
                        }
                        .buttonStyle(.plain)
                        .disabled(parsing || parsingByo)
                        .accessibilityIdentifier("zheng_parse")

                        Button {
                            useByo()
                        } label: {
                            Text("API 识别")
                                .font(.system(size: 15, weight: .semibold))
                                .frame(maxWidth: .infinity).padding(.vertical, 12)
                                .foregroundStyle(Brand.primary)
                                .background(Color.white.opacity(0.85), in: Capsule())
                                .overlay(Capsule().stroke(Brand.primary.opacity(0.25)))
                        }
                        .buttonStyle(.plain)
                        .disabled(parsing || parsingByo)
                    }
                    Text("网页由学校教务系统提供，登录与查询都在网页内进行。App 不读取或保存账号密码、Cookie，只读取当前课表表格；退出本页时清理本次网页会话。")
                        .font(.system(size: 11)).foregroundStyle(.secondary)
                        .fixedSize(horizontal: false, vertical: true)
                }
                .padding(.horizontal, 16).padding(.top, 8).padding(.bottom, 8)
                .background(.ultraThinMaterial)
            }
        }
        .toolbar(.hidden, for: .navigationBar)
        .navigationBarBackButtonHidden(true)
        .onAppear {
            controller.startRouteMonitor()
            controller.onAutoRedirect = {
                model.showToast("统一门户已登录，正在自动进入教务系统…")
            }
        }
        .onDisappear {
            controller.cleanupIfLeaving()
        }
    }

    private func parseCurrent() {
        guard let adapter else {
            model.showToast("缺少教务适配器配置")
            return
        }
        parsing = true
        controller.extractTables { html in
            parsing = false
            guard let html, !html.isEmpty else {
                model.showToast("未找到课表表格：请先登录并打开个人课表查询页面")
                return
            }
            do {
                let draft = try Kmp.parseZfHtml(html, config: adapter)
                model.openReview(draft)
            } catch {
                model.showToast("未能识别课表表格，请确认已打开个人课表查询页面；也可以改用 API 识别或手动添加")
            }
        }
    }

    private func useByo() {
        parsingByo = true
        controller.extractVisibleText { text in
            parsingByo = false
            model.byoPrefill = Kmp.prepareByoText(text)
            model.path.append(AppRoute.importByo(useScreenshot: false))
        }
    }
}

private struct ZhengWebContainer: UIViewRepresentable {
    @ObservedObject var controller: ZhengWebController

    func makeUIView(context: Context) -> WKWebView {
        controller.webView
    }

    func updateUIView(_ webView: WKWebView, context: Context) {}
}

@MainActor
final class ZhengWebController: NSObject, ObservableObject, WKNavigationDelegate, WKUIDelegate {
    let adapter: AdapterConfig?
    let webView: WKWebView
    @Published var pageTitle = ""
    @Published var host = ""
    @Published var url: String?
    @Published var canGoBack = false
    @Published var isLoading = true
    @Published var notice: String?
    var onAutoRedirect: (() -> Void)?

    private var didAutoRedirect = false
    private var visible = true
    private var routeTimer: Timer?

    init(adapter: AdapterConfig?) {
        self.adapter = adapter
        let configuration = WKWebViewConfiguration()
        configuration.websiteDataStore = .nonPersistent()
        configuration.preferences.javaScriptCanOpenWindowsAutomatically = true
        configuration.defaultWebpagePreferences.allowsContentJavaScript = true
        let script = WKUserScript(
            source: Self.helpersScript(loginSelector: adapter?.loginPageSelector),
            injectionTime: .atDocumentEnd,
            forMainFrameOnly: false,
        )
        configuration.userContentController.addUserScript(script)
        let view = WKWebView(frame: .zero, configuration: configuration)
        view.allowsBackForwardNavigationGestures = true
        view.isOpaque = false
        view.backgroundColor = .white
        self.webView = view
        super.init()
        view.navigationDelegate = self
        view.uiDelegate = self
        if let adapter {
            load(urlString: adapter.entryUrl)
        }
        startRouteMonitor()
    }

    deinit {
        routeTimer?.invalidate()
        // WKWebView owns its configuration; non-persistent data is released with the web view.
    }

    func cleanup() {
        visible = false
        stopRouteMonitor()
        webView.stopLoading()
        webView.loadHTMLString("", baseURL: nil)
    }

    func cleanupIfLeaving() {
        if !visible { return }
        stopRouteMonitor()
        let pending = webView.isLoading
        if !pending {
            // Keep an in-page login session if the review page is pushed on top.
            return
        }
        webView.stopLoading()
    }

    private func load(urlString: String) {
        guard let url = URL(string: urlString) else {
            notice = "教务入口地址无效"
            isLoading = false
            return
        }
        var request = URLRequest(url: url)
        request.setValue(
            "Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1",
            forHTTPHeaderField: "User-Agent",
        )
        isLoading = true
        webView.load(request)
    }

    func startRouteMonitor() {
        guard routeTimer == nil else { return }
        let timer = Timer(timeInterval: 0.5, repeats: true) { [weak self] _ in
            Task { @MainActor in self?.checkPortalRoute() }
        }
        RunLoop.main.add(timer, forMode: .common)
        routeTimer = timer
    }

    func stopRouteMonitor() {
        routeTimer?.invalidate()
        routeTimer = nil
    }

    func webView(_ webView: WKWebView, didStartProvisionalNavigation navigation: WKNavigation!) {
        isLoading = true
    }

    func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
        isLoading = false
        updateState()
        webView.evaluateJavaScript(Self.helperScript, completionHandler: nil)
        checkPortalRoute()
    }

    func webView(_ webView: WKWebView, didFail navigation: WKNavigation!, withError error: Error) {
        isLoading = false
        notice = "网页加载失败：\(error.localizedDescription)"
    }

    func webView(_ webView: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!, withError error: Error) {
        isLoading = false
        if (error as NSError).code != NSURLErrorCancelled {
            notice = "网页加载失败：\(error.localizedDescription)"
        }
    }

    func webViewWebContentProcessDidTerminate(_ webView: WKWebView) {
        isLoading = false
        notice = "网页进程已被系统回收，可点“网页后退”或返回后重新进入"
    }

    private func updateState() {
        let current = webView.url
        url = current?.absoluteString
        host = current?.host ?? ""
        pageTitle = webView.title ?? ""
        canGoBack = webView.canGoBack
    }

    /// EnUES switches from the loading page to the workbench inside its own SPA, so
    /// `didFinish` is not fired again for the hash route change. Poll the live route so
    /// an already logged-in portal lands in the academic system on iOS as it does on Android.
    private func checkPortalRoute() {
        guard !didAutoRedirect, let adapter, let target = adapter.academicEntryUrl,
              let current = webView.url, visible else { return }
        guard current.host?.lowercased() == "webvpn.huznu.edu.cn" else { return }
        guard current.path.hasPrefix("/enclient/") else { return }
        webView.evaluateJavaScript("(location.pathname+location.hash)") { [weak self] result, _ in
            guard let self, let value = result as? String else { return }
            Task { @MainActor in
                guard self.visible, !self.didAutoRedirect,
                      value.contains("/enclient/start.html#/home/"),
                      let targetUrl = URL(string: target) else { return }
                self.didAutoRedirect = true
                self.onAutoRedirect?()
                self.webView.load(URLRequest(url: targetUrl))
            }
        }
    }

    func webView(
        _ webView: WKWebView,
        decidePolicyFor navigationAction: WKNavigationAction,
        decisionHandler: @escaping (WKNavigationActionPolicy) -> Void,
    ) {
        guard let target = navigationAction.request.url else {
            decisionHandler(.allow)
            return
        }
        let scheme = target.scheme?.lowercased() ?? ""
        if scheme == "https" || scheme == "about" || scheme == "data" || scheme == "blob" {
            if navigationAction.targetFrame?.isMainFrame ?? true {
                notice = nil
            }
            decisionHandler(.allow)
            return
        }
        if scheme == "http" {
            if adapter?.allowsHttp(host: target.host) == true {
                if navigationAction.targetFrame?.isMainFrame ?? true {
                    notice = nil
                }
                decisionHandler(.allow)
            } else {
                notice = "已拦截不安全的跳转：仅校内域名允许使用 HTTP。"
                decisionHandler(.cancel)
            }
            return
        }
        notice = "已拦截不安全的页面跳转。"
        decisionHandler(.cancel)
    }

    func webView(
        _ webView: WKWebView,
        createWebViewWith configuration: WKWebViewConfiguration,
        for navigationAction: WKNavigationAction,
        windowFeatures: WKWindowFeatures,
    ) -> WKWebView? {
        if let requestURL = navigationAction.request.url {
            let scheme = requestURL.scheme?.lowercased() ?? ""
            if scheme == "https" || (scheme == "http" && adapter?.allowsHttp(host: requestURL.host) == true) {
                webView.load(URLRequest(url: requestURL))
            } else if scheme == "http" {
                notice = "已拦截不安全的跳转：仅校内域名允许使用 HTTP。"
            }
        }
        return nil
    }

    func webView(_ webView: WKWebView, runJavaScriptAlertPanelWithMessage message: String, initiatedByFrame frame: WKFrameInfo, completionHandler: @escaping () -> Void) {
        let alert = UIAlertController(title: nil, message: message, preferredStyle: .alert)
        alert.addAction(UIAlertAction(title: "确定", style: .default) { _ in completionHandler() })
        topViewController()?.present(alert, animated: true)
    }

    func webView(_ webView: WKWebView, runJavaScriptConfirmPanelWithMessage message: String, initiatedByFrame frame: WKFrameInfo, completionHandler: @escaping (Bool) -> Void) {
        let alert = UIAlertController(title: nil, message: message, preferredStyle: .alert)
        alert.addAction(UIAlertAction(title: "取消", style: .cancel) { _ in completionHandler(false) })
        alert.addAction(UIAlertAction(title: "确定", style: .default) { _ in completionHandler(true) })
        topViewController()?.present(alert, animated: true)
    }

    private func topViewController() -> UIViewController? {
        guard let scene = UIApplication.shared.connectedScenes.compactMap({ $0 as? UIWindowScene }).first(where: { $0.activationState == .foregroundActive }),
              let root = scene.windows.first(where: \.isKeyWindow)?.rootViewController else { return nil }
        var top = root
        while let presented = top.presentedViewController { top = presented }
        return top
    }

    func extractTables(completion: @escaping (String?) -> Void) {
        webView.evaluateJavaScript(Self.extractTablesJS) { result, _ in
            completion(result as? String)
        }
    }

    func extractVisibleText(completion: @escaping (String) -> Void) {
        webView.evaluateJavaScript("document.body ? document.body.innerText : ''") { result, _ in
            completion((result as? String) ?? "")
        }
    }

    private static let helperScript = "(function(){try{if(window.__courseFit){window.__courseFit();}}catch(e){}})()"

    private static func helpersScript(loginSelector: String?) -> String {
        let selector = loginSelector?.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty == false
            ? loginSelector!.trimmingCharacters(in: .whitespacesAndNewlines)
            : ""
        let quoted = selector.isEmpty ? "null" : "\"\(selector.replacingOccurrences(of: "\\", with: "\\\\").replacingOccurrences(of: "\"", with: "\\\""))\""
        return """
        (function(){
        var selector=\(quoted);
        function fit(){
          var h=window.innerHeight||document.documentElement.clientHeight||0;
          if(h<=0)return;
          var root=document.documentElement,body=document.body;
          if(window.__courseViewportFixed||Math.round(root.getBoundingClientRect().height)===0||!body||Math.round(body.getBoundingClientRect().height)===0){
            window.__courseViewportFixed=true;
            root.style.setProperty('height',h+'px','important');
            root.style.setProperty('min-height',h+'px','important');
            if(body){body.style.setProperty('height',h+'px','important');body.style.setProperty('min-height',h+'px','important');}
          }
          if(selector){
            var el=document.querySelector(selector);
            if(el){el.style.setProperty('height',h+'px','important');el.style.setProperty('min-height',h+'px','important');el.style.setProperty('overflow','auto','important');}
          }
        }
        window.__courseFit=fit;
        fit();setTimeout(fit,350);
        if(!window.__courseViewportFitBound){
          window.__courseViewportFitBound=true;
          window.addEventListener('resize',fit);
          window.addEventListener('orientationchange',fit);
          if(window.visualViewport){window.visualViewport.addEventListener('resize',fit);}
        }
        if(!window.__coursePopupFixed){
          window.__coursePopupFixed=true;
          document.addEventListener('click',function(e){
            var a=e.target&&e.target.closest?e.target.closest('a[href]'):null;
            if(!a||String(a.target||'').toLowerCase()!=='_blank')return;
            var h=a.href||'';
            if(/^https?:\\/\\//i.test(h)){e.preventDefault();window.location.href=h;}
          },true);
          window.open=function(url){
            if(!url)return null;
            try{var u=new URL(String(url),location.href).href;if(/^https?:/i.test(u))window.location.href=u;}catch(e){}
            return null;
          };
        }
        if(location.pathname.indexOf('/enclient/')===0&&location.pathname.indexOf('/enclient/start.html')!==0&&!window.__coursePortalKick){
          window.__coursePortalKick=true;
          var portalKicks=0;
          var portalKick=setInterval(function(){
            if(location.pathname.indexOf('/enclient/start.html')===0){clearInterval(portalKick);return;}
            if(typeof window.onload==='function'){try{window.onload();}catch(e){}}
            portalKicks++;
            if(portalKicks>=30)clearInterval(portalKick);
          },500);
        }
        })();
        """
    }

    private static let extractTablesJS = "(function(){try{var tables=document.querySelectorAll('table');if(!tables||tables.length===0){return '';}var out='<html><body>';for(var i=0;i<tables.length;i++){out+=tables[i].outerHTML;}return out+'</body></html>';}catch(e){return '';}})()"
}
