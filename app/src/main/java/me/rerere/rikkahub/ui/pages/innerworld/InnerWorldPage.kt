package me.rerere.rikkahub.ui.pages.innerworld

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import me.rerere.rikkahub.BuildConfig
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.datastore.getCurrentAssistant
import me.rerere.rikkahub.data.db.dao.VitalsDAO
import me.rerere.rikkahub.data.readtogether.ReadTogetherRepository
import me.rerere.rikkahub.data.repository.ConversationRepository
import me.rerere.rikkahub.service.InnerWorldRecorder
import me.rerere.rikkahub.service.VitalsRecorder
import me.rerere.rikkahub.ui.components.webview.MyWebChromeClient
import me.rerere.rikkahub.ui.components.webview.MyWebViewClient
import me.rerere.rikkahub.ui.components.webview.WEB_VIEW_ASSET_URL
import me.rerere.rikkahub.ui.components.webview.WebContent
import me.rerere.rikkahub.ui.components.webview.WebViewState
import me.rerere.rikkahub.ui.context.LocalNavController
import org.koin.compose.koinInject

private const val PAPER_COLOR = "#EDF2FA"

private const val FADE_IN_JS =
    "(function(){try{var b=document.body;if(b){b.style.transition='opacity .36s ease';b.style.opacity='1';}}catch(e){}})()"

/**
 * 「内心世界」页:全屏 WebView 载 assets/inner-world/ 七页(cover/home/radio/thoughts/
 * drives/dreams/stars),结构照抄 WorldPage(无原生顶栏;页内 .back 与系统返回键优先退
 * WebView 历史);数据经 AndroidInner.getState(page) 拉真实引擎快照(驱力/邮戳/念头/梦/
 * 星云词/轨迹全部真实派生)。简化点:不做 WebView 池化(页面轻,冷启动可接受)。
 */
@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
fun InnerWorldPage(
    initialPage: String = "cover",
    assistantIdOverride: String? = null,
) {
    val navController = LocalNavController.current
    val settingsStore = koinInject<SettingsStore>()
    val recorder = koinInject<InnerWorldRecorder>()
    val vitalsRecorder = koinInject<VitalsRecorder>()
    val vitalsDAO = koinInject<VitalsDAO>()
    val conversationRepo = koinInject<ConversationRepository>()
    val readTogether = koinInject<ReadTogetherRepository>()
    val appContext = LocalContext.current.applicationContext
    val assistant = remember(assistantIdOverride) {
        val settings = settingsStore.settingsFlow.value
        assistantIdOverride
            ?.let { wanted -> settings.assistants.firstOrNull { it.id.toString() == wanted } }
            ?: settings.getCurrentAssistant()
    }
    val assistantId = assistant.id.toString()

    val userAlias = assistant.userNickname?.takeIf { it.isNotBlank() }
        ?: settingsStore.settingsFlow.value.displaySetting.userNickname.takeIf { it.isNotBlank() }
        ?: ""

    // discoverTheme id → 页面八套色键的中文 label(与 DiscoverTheme.label 一致)
    val themeLabel = remember(assistantId) {
        findThemeLabel(settingsStore.settingsFlow.value.displaySetting.discoverTheme)
    }

    // 状态栏高度换算成 WebView CSS px(与设备像素比同刻度,除一次密度即 dp 口径):
    // 经桥下发 --safe-top,顶栏自己让位,纸色铺满状态栏底,深色主题不出异色横带。
    // statusBars 是 @Composable 属性,必须在组合期直读(不能裹进 remember)
    val density = LocalDensity.current
    val safeTopCss = WindowInsets.statusBars.getTop(density) / density.density

    val bridge = remember(assistantId) {
        InnerWorldJsBridge(
            assistantId = assistantId,
            assistantUuid = assistant.id,
            assistantName = assistant.name.ifEmpty { "TA" },
            userAlias = userAlias,
            themeLabel = themeLabel,
            safeTopCss = safeTopCss,
            recorder = recorder,
            vitalsRecorder = vitalsRecorder,
            vitalsDAO = vitalsDAO,
            conversationRepo = conversationRepo,
            readTogether = readTogether,
        )
    }

    val webViewState = remember(assistantId, initialPage) {
        WebViewState(
            initialContent = WebContent.Url("$WEB_VIEW_ASSET_URL/inner-world/$initialPage.html"),
            interfaces = mapOf("AndroidInner" to bridge),
        )
    }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    LaunchedEffect(webViewState) {
        bridge.onNav = { page ->
            mainHandler.post { webViewState.loadUrl("$WEB_VIEW_ASSET_URL/inner-world/$page.html") }
        }
        bridge.onBack = {
            mainHandler.post {
                if (webViewState.canGoBack) {
                    webViewState.goBack()
                    // 回退恢复的是淡出态旧 DOM,延迟注入淡入(与 WorldPage 同招,幂等)
                    listOf(220L, 600L).forEach { delayMs ->
                        mainHandler.postDelayed({
                            webViewState.webView?.evaluateJavascript(FADE_IN_JS, null)
                        }, delayMs)
                    }
                } else navController.popBackStack()
            }
        }
    }

    // WebView 历史能退时系统返回先退 WebView
    BackHandler(enabled = webViewState.canGoBack) {
        webViewState.goBack()
    }

    // 纸色底:WebView 首帧前的任何间隙都露纸色,不露黑
    Box(modifier = Modifier.fillMaxSize().background(Color(0xFFEDF2FA))) {
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    webViewState.webView = this
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowContentAccess = true
                    setBackgroundColor(android.graphics.Color.parseColor(PAPER_COLOR))
                    if (BuildConfig.DEBUG) {
                        WebView.setWebContentsDebuggingEnabled(true)
                    }
                    webChromeClient = MyWebChromeClient(webViewState)
                    webViewClient = MyWebViewClient(webViewState)
                    addJavascriptInterface(bridge, "AndroidInner")
                }
            },
            onRelease = { wv ->
                wv.stopLoading()
            },
            update = { wv ->
                webViewState.webView = wv
                wv.addJavascriptInterface(bridge, "AndroidInner")
                val content = webViewState.content
                if (content is WebContent.Url) {
                    val url = content.url
                    // 读 forceReload 才会被 AndroidView.update 的快照观察跟踪:回退后再点同一入口时
                    // content 与旧值结构相等不触发重组,只能靠 forceReload 翻转触发重载(与 WorldPage 同)
                    val forceReload = webViewState.forceReload
                    if (url.isNotEmpty() && (wv.url.isNullOrBlank() || url != wv.url || forceReload)) {
                        wv.loadUrl(url)
                        webViewState.forceReload = false
                    }
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/** discoverTheme id → 页面主题 label(未匹配回退粉嫩少女) */
private fun findThemeLabel(id: String): String = when (id) {
    "BASELINE_LIGHT" -> "基线 · 亮"
    "BASELINE_DARK" -> "基线 · 暗"
    "JOURNAL" -> "手账贴纸"
    "GREEN" -> "绿色小清新"
    "BLUE" -> "蓝色磨砂"
    "EDITORIAL" -> "杂志编辑"
    "STARRY" -> "星空梦夜"
    "PINK" -> "粉嫩少女"
    else -> "粉嫩少女"
}
