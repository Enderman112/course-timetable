package com.enderman112.course.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.enderman112.course.AppViewModel
import com.enderman112.course.core.zf.ZfAdapterConfig
import org.json.JSONObject
import org.json.JSONTokener

/**
 * 教务直连：网页在系统 WebView 内由用户自行登录和导航。
 * App 不读取、不保存账号密码，也不记录或展示完整的页面 URL；解析只针对当前课表表格。
 * 会话 Cookie 仅存在于 WebView 内存/临时存储中，用户离开本页时清理。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ZhengWebScreen(
    viewModel: AppViewModel,
    adapter: ZfAdapterConfig?,
    onBack: () -> Unit,
    onReview: () -> Unit,
    onByoFallback: () -> Unit,
) {
    if (adapter == null) {
        Scaffold(
            topBar = { PageTopBar(title = "教务直连", onBack = onBack) },
            containerColor = MaterialTheme.colorScheme.background,
        ) { inner ->
            Column(
                modifier = Modifier
                    .padding(inner)
                    .padding(24.dp),
            ) {
                InfoBanner(
                    text = "教务适配配置加载失败，请改用粘贴文本、文件导入、API 识别或手动添加。",
                    container = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
        return
    }

    val byoBusy by viewModel.byoBusy.collectAsStateWithLifecycle()
    var webView by remember { mutableStateOf<WebView?>(null) }
    var pageTitle by remember { mutableStateOf("") }
    var pageProgress by remember { mutableIntStateOf(0) }
    var detected by remember { mutableStateOf(false) }
    var canGoBack by remember { mutableStateOf(false) }
    var parsing by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var autoRedirected by remember(adapter.id) { mutableStateOf(false) }
    val pageHelpersScript = remember(adapter.loginPageSelector) {
        buildPageHelpersScript(adapter.loginPageSelector)
    }

    val closeAndClear: () -> Unit = {
        clearWebViewCookies()
        webView?.stopLoading()
        onBack()
    }

    BackHandler {
        val view = webView
        if (view?.canGoBack() == true) view.goBack() else closeAndClear()
    }

    val extractTables: ((String?) -> Unit) -> Unit = { onResult ->
        val view = webView
        if (view == null) {
            notice = "页面尚未加载，请稍候再试。"
            onResult(null)
        } else {
            try {
                view.evaluateJavascript(EXTRACT_TABLES_JS) { raw ->
                    val decoded = runCatching { JSONTokener(raw).nextValue() as? String }.getOrNull()
                    if (decoded.isNullOrBlank()) {
                        notice = "当前页面没有可读取的表格。请先登录，并在教务系统内打开“个人课表查询”页面。"
                        onResult(null)
                    } else {
                        onResult(decoded)
                    }
                }
            } catch (_: Throwable) {
                notice = "读取当前页面失败，请重试，或改用其他导入方式。"
                onResult(null)
            }
        }
    }

    Scaffold(
        topBar = {
            PageTopBar(
                title = "教务直连",
                onBack = closeAndClear,
                actions = {
                    TextButton(
                        onClick = { webView?.goBack() },
                        enabled = canGoBack && !parsing && !byoBusy,
                    ) { Text("网页后退") }
                },
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { inner ->
        Column(
            modifier = Modifier
                .padding(inner)
                .fillMaxSize(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StatusPill(
                    text = if (detected) "已检测到课表页" else "请登录并打开个人课表查询",
                    container = if (detected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    },
                    contentColor = if (detected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    },
                )
                Text(
                    text = pageTitle.ifBlank { adapter.schoolName },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f),
                )
            }
            if (pageProgress in 1..99) {
                LinearProgressIndicator(
                    progress = { pageProgress / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp),
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface),
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            settings.javaScriptCanOpenWindowsAutomatically = false
                            // School systems are often desktop pages; overview mode keeps wide tables visible.
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.setSupportZoom(true)
                            settings.builtInZoomControls = true
                            settings.displayZoomControls = false
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                ): Boolean {
                                    val uri = request?.url
                                    return when (uri?.scheme?.lowercase()) {
                                        "https" -> false
                                        "http" -> {
                                            if (adapter.allowsHttpHost(uri.host)) {
                                                false
                                            } else {
                                                notice = "已拦截不安全的跳转：仅校内域名允许使用 HTTP。"
                                                true
                                            }
                                        }
                                        else -> {
                                            notice = "已拦截不安全的页面跳转。"
                                            true
                                        }
                                    }
                                }

                                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                    canGoBack = view?.canGoBack() == true
                                    detected = hasTimetableUrl(url, adapter)
                                    notice = null
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    canGoBack = view?.canGoBack() == true
                                    detected = hasTimetableUrl(url, adapter)
                                    // Work around collapsed viewport units on login and WebVPN SPA pages.
                                    view?.evaluateJavascript(pageHelpersScript, null)
                                    if (!autoRedirected &&
                                        adapter.academicEntryUrl != null &&
                                        url?.contains("/enclient/start.html") == true
                                    ) {
                                        // one native navigation per WebView instance is more reliable
                                        // than redirecting from injected JS while the EnUES SPA boots,
                                        // and cannot loop through sessionStorage or its router.
                                        // Read location.hash in-page: WebViewClient may drop the fragment
                                        // from the `url` argument, so it cannot be matched natively.
                                        view?.evaluateJavascript(
                                            "(location.pathname+location.hash)",
                                        ) { raw ->
                                            val pathHash = runCatching {
                                                JSONTokener(raw).nextValue() as? String
                                            }.getOrNull()
                                            val academicTarget = adapter.academicEntryUrl
                                            if (!autoRedirected &&
                                                academicTarget != null &&
                                                pathHash?.contains("/enclient/start.html#/home/") == true
                                            ) {
                                                autoRedirected = true
                                                notice = "统一门户已登录，正在进入教务系统选择页…"
                                                webView?.loadUrl(academicTarget)
                                            }
                                        }
                                    }
                                }
                            }
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    pageProgress = newProgress
                                }

                                override fun onReceivedTitle(view: WebView?, title: String?) {
                                    if (!title.isNullOrBlank()) pageTitle = title
                                }
                            }
                            loadUrl(adapter.entryUrl)
                        }.also { created ->
                            webView = created
                        }
                    },
                    onRelease = { released ->
                        released.stopLoading()
                        released.destroy()
                        clearWebViewCookies()
                        if (webView === released) webView = null
                    },
                )

                if (parsing || byoBusy) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.86f)),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = if (byoBusy) "正在调用识别服务…" else "正在解析当前课表…",
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                }
            }
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                shadowElevation = 10.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    notice?.let { message ->
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = {
                                notice = null
                                parsing = true
                                extractTables { html ->
                                    if (html == null) {
                                        parsing = false
                                    } else {
                                        viewModel.importZhengHtml(html) {
                                            parsing = false
                                            onReview()
                                        }
                                    }
                                }
                            },
                            enabled = webView != null && !parsing && !byoBusy,
                            modifier = Modifier.weight(1f),
                        ) { Text("解析当前课表") }
                        OutlinedButton(
                            onClick = {
                                notice = null
                                extractTables { html ->
                                    if (html != null) {
                                        viewModel.recognizeByoFromHtml(
                                            html = html,
                                            onReady = { onReview() },
                                            onNeedsFallback = { onByoFallback() },
                                        )
                                    }
                                }
                            },
                            enabled = webView != null && !parsing && !byoBusy,
                            modifier = Modifier.weight(1f),
                        ) { Text("API 识别") }
                    }
                    Spacer(Modifier.height(7.dp))
                    Text(
                        text = "网页由学校教务系统提供，登录与查询都在网页内进行。App 不读取或保存账号密码、Cookie，只读取当前课表表格；退出本页时清理本次网页会话。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 16.sp,
                    )
                }
            }
        }
    }
}

private fun clearWebViewCookies() {
    try {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
    } catch (_: Exception) {
        // Cookie cleanup is best-effort; leaving the import page must still work.
    }
}

private fun hasTimetableUrl(url: String?, adapter: ZfAdapterConfig): Boolean {
    if (url.isNullOrBlank()) return false
    // The marker comes from adapter configuration, not a school-specific hardcode.
    val fileName = adapter.timetablePath
        .substringBefore('?')
        .trim()
        .substringAfterLast('/')
    val marker = fileName.substringBefore('_')
    return marker.isNotBlank() && url.contains(marker, ignoreCase = true)
}

/**
 * Page helpers injected after load:
 * - Android WebView resolves `100vh` / percentage root heights to 0 on some school CAS and WebVPN
 *   pages. Compute pixel heights from `window.innerHeight`, overriding only collapsed roots.
 * - The WebVPN portal and the Zhengfang login page use `target="_blank"` / `window.open` for SSO.
 *   Route those https popups through the same WebView so they are not silently blocked.
 *
 * Login selector comes from the adapter asset; none of this is in the parser.
 */
private fun buildPageHelpersScript(loginPageSelector: String?): String {
    val quotedSelector = loginPageSelector
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?.let { JSONObject.quote(it) }
        ?: "null"
    return """(function(){
var selector=$quotedSelector;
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
    if(/^https?:\/\//i.test(h)){e.preventDefault();window.location.href=h;}
  },true);
  window.open=function(url){
    if(!url)return null;
    try{
      var u=new URL(String(url),location.href).href;
      if(/^https?:/i.test(u))window.location.href=u;
    }catch(e){}
    return null;
  };
}
if(location.pathname.indexOf('/enclient/')===0&&location.pathname.indexOf('/enclient/start.html')!==0){
  // The EnUES loading page normally leaves via its own window.onload, which depends on a
  // bridge that only exists in their native app. The loading markup may mount after
  // onPageFinished, so retry briefly instead of checking .lading_img_page once.
  var portalKicks=0;
  var portalKick=setInterval(function(){
    if(location.pathname.indexOf('/enclient/start.html')===0){clearInterval(portalKick);return;}
    if(typeof window.onload==='function'){try{window.onload();}catch(e){}}
    portalKicks++;
    if(portalKicks>=12)clearInterval(portalKick);
  },500);
}
})()"""
}

/** 只提取当前页面已渲染的 <table>，不提交任何表单，也不读取 Cookie。 */
private const val EXTRACT_TABLES_JS = """(function(){try{var tables=document.querySelectorAll('table');if(!tables||tables.length===0){return '';}var out='<html><body>';for(var i=0;i<tables.length;i++){out+=tables[i].outerHTML;}return out+'</body></html>';}catch(e){return '';}})()"""
