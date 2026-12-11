package me.rerere.rikkahub.ui.pages.innerworld

import android.annotation.SuppressLint
import android.net.Uri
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
import androidx.compose.ui.graphics.toArgb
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
import me.rerere.rikkahub.ui.components.webview.PageTransitionController
import me.rerere.rikkahub.ui.components.webview.WEB_VIEW_ASSET_URL
import me.rerere.rikkahub.ui.components.webview.WebContent
import me.rerere.rikkahub.ui.components.webview.WebViewState
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.pages.discover.rememberDiscoverTheme
import org.koin.compose.koinInject

/**
 * 内心世界 WebView 池(每助手一个槽):离开页面只 detach 不 destroy,再进来直接复用
 * 上次的渲染画面,消除冷启动黑屏。桥一并池化;主题/安全区通过 updateChrome 同步。
 */
private object InnerWorldWebViewPool {
    var assistantId: String? = null
    var sig: String? = null // 助手名+头像+昵称签名:变更后池整体作废
    var webView: WebView? = null
    var bridge: InnerWorldJsBridge? = null

    fun drop() {
        webView?.stopLoading()
        webView?.destroy()
        webView = null
        bridge = null
        assistantId = null
        sig = null
    }
}

private const val FADE_IN_JS =
    "(function(){try{var d=document.documentElement;d.classList.remove('iw3-leaving','iw3-entering');d.classList.add('iw3-ready');" +
        "var b=document.body;if(b){b.style.transition='opacity .3s ease';b.style.opacity='1';}}catch(e){}})()"

private const val SHOW_BODY_JS =
    "(function(){try{var d=document.documentElement;d.classList.remove('iw3-leaving','iw3-entering');d.classList.add('iw3-ready');" +
        "var b=document.body;if(b){b.style.transition='none';b.style.opacity='1';}}catch(e){}})()"

/** 回退恢复的是冻结在淡出态的旧 DOM:延迟注入淡入(与 WorldPage 同招,幂等) */
private fun scheduleFadeRestore(mainHandler: Handler, state: WebViewState) {
    listOf(220L, 600L).forEach { delayMs ->
        mainHandler.postDelayed({
            state.webView?.evaluateJavascript(FADE_IN_JS, null)
        }, delayMs)
    }
}

/** 入口 URL 携带主题与状态栏高度:iw.js 在 <head> 阶段同步上色,首帧不闪主题、不跳顶栏 */
private fun innerWorldUrl(page: String, themeLabel: String, safeTopCss: Float): String =
    "$WEB_VIEW_ASSET_URL/inner-world/$page.html?theme=${Uri.encode(themeLabel)}&safeTop=$safeTopCss"

/**
 * 「内心世界」页:全屏 WebView 载 assets/inner-world/ 六页(home/radio/thoughts/
 * drives/dreams/stars),结构照抄 WorldPage(无原生顶栏;页内 .back 与系统返回键优先退
 * WebView 历史);数据经 AndroidInner.getState(page) 拉真实引擎快照(驱力/邮戳/念头/梦/
 * 星云词/轨迹全部真实派生)。封面已按需求移除,入口直接落在四功能聚合页 home。
 */
@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
fun InnerWorldPage(
    initialPage: String = "home",
    assistantIdOverride: String? = null,
) {
    val navController = LocalNavController.current
    val settingsStore = koinInject<SettingsStore>()
    val recorder = koinInject<InnerWorldRecorder>()
    val vitalsRecorder = koinInject<VitalsRecorder>()
    val vitalsDAO = koinInject<VitalsDAO>()
    val conversationRepo = koinInject<ConversationRepository>()
    val readTogether = koinInject<ReadTogetherRepository>()
    val dreamGenerator = koinInject<me.rerere.rikkahub.service.DreamGenerator>()
    val affectLedger = koinInject<me.rerere.rikkahub.service.AffectLedger>() // r435:数值变动档案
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
    // 经 URL/桥下发 --safe-top,顶栏自己让位,纸色铺满状态栏底,深色主题不出异色横带。
    // statusBars 是 @Composable 属性,必须在组合期直读(不能裹进 remember)
    val density = LocalDensity.current
    val safeTopCss = WindowInsets.statusBars.getTop(density) / density.density

    // 纸色跟随 discoverTheme:WebView 首帧前的任何间隙都露目标主题底色,深色主题不再闪浅蓝
    val discoverTheme = rememberDiscoverTheme()

    // 桥按助手池化;助手名/头像/昵称变更时池作废重建
    val poolSig = "$assistantId|${assistant.name}|${assistant.avatar}|$userAlias"
    val bridge = remember(assistantId, poolSig) {
        val pooled = InnerWorldWebViewPool.bridge
        if (InnerWorldWebViewPool.assistantId == assistantId &&
            InnerWorldWebViewPool.sig == poolSig && pooled != null
        ) {
            pooled.updateChrome(themeLabel, safeTopCss)
            pooled
        } else {
            InnerWorldWebViewPool.drop()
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
                dreamGenerator = dreamGenerator,
                affectLedger = affectLedger,
            ).also {
                InnerWorldWebViewPool.bridge = it
                InnerWorldWebViewPool.assistantId = assistantId
                InnerWorldWebViewPool.sig = poolSig
            }
        }
    }
    // 池化后主题/安全区可能变化:桥实例常驻,字段同步更新,getState 与 URL 重建都取最新值
    LaunchedEffect(bridge, themeLabel, safeTopCss) {
        bridge.updateChrome(themeLabel, safeTopCss)
    }

    val webViewState = remember(assistantId, initialPage) {
        WebViewState(
            initialContent = WebContent.Url(innerWorldUrl(initialPage, themeLabel, safeTopCss)),
            interfaces = mapOf("AndroidInner" to bridge),
        )
    }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    // 页面级转场：池复用先隐藏旧页，新文档 commit 后贺卡轻弹
    val transition = remember { PageTransitionController() }

    LaunchedEffect(webViewState, themeLabel, safeTopCss) {
        bridge.onNav = { page ->
            mainHandler.post {
                transition.prepareForNav()
                webViewState.loadUrl(innerWorldUrl(page, themeLabel, safeTopCss))
            }
        }
        bridge.onBack = {
            mainHandler.post {
                if (webViewState.canGoBack) {
                    transition.prepareForNav()
                    webViewState.goBack()
                    scheduleFadeRestore(mainHandler, webViewState)
                    mainHandler.postDelayed({ transition.onCommitVisible() }, 260L)
                } else navController.popBackStack()
            }
        }
    }

    // WebView 历史能退时系统返回先退 WebView
    BackHandler(enabled = webViewState.canGoBack) {
        transition.prepareForNav()
        webViewState.goBack()
        scheduleFadeRestore(mainHandler, webViewState)
        mainHandler.postDelayed({ transition.onCommitVisible() }, 260L)
    }

    // 纸色底:WebView 首帧前的任何间隙都露纸色,不露黑;颜色跟随当前 discoverTheme
    Box(modifier = Modifier.fillMaxSize().background(discoverTheme.scaffoldBg)) {
        AndroidView(
            factory = { ctx ->
                val cached = InnerWorldWebViewPool.webView
                val wv = if (cached != null && InnerWorldWebViewPool.assistantId == assistantId) {
                    // 复用池内实例:重新绑 clients 到本次组合的 state,接管出池
                    (cached.parent as? ViewGroup)?.removeView(cached)
                    cached.layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    cached.webChromeClient = MyWebChromeClient(webViewState)
                    cached.webViewClient = MyWebViewClient(webViewState) { transition.onCommitVisible() }
                    webViewState.webView = cached
                    InnerWorldWebViewPool.webView = null // 已出池,onRelease 时再回池
                    cached.evaluateJavascript(SHOW_BODY_JS, null)
                    cached
                } else {
                    if (InnerWorldWebViewPool.assistantId != assistantId) InnerWorldWebViewPool.drop()
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        webViewState.webView = this
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowContentAccess = true
                        setBackgroundColor(discoverTheme.scaffoldBg.toArgb())
                        if (BuildConfig.DEBUG) {
                            WebView.setWebContentsDebuggingEnabled(true)
                        }
                        webChromeClient = MyWebChromeClient(webViewState)
                        webViewClient = MyWebViewClient(webViewState) { transition.onCommitVisible() }
                        addJavascriptInterface(bridge, "AndroidInner")
                    }
                }
                transition.bind(wv)
                transition.prepareForLoad((webViewState.content as? WebContent.Url)?.url)
                wv
            },
            onRelease = { wv ->
                transition.release()
                if (InnerWorldWebViewPool.assistantId == assistantId && InnerWorldWebViewPool.webView == null) {
                    // 出路由不销毁,detach 后回池(下次进页直接复用渲染画面)
                    (wv.parent as? ViewGroup)?.removeView(wv)
                    InnerWorldWebViewPool.webView = wv
                } else {
                    wv.stopLoading()
                    wv.destroy()
                }
            },
            update = { wv ->
                transition.bind(wv)
                webViewState.webView = wv
                wv.addJavascriptInterface(bridge, "AndroidInner")
                wv.setBackgroundColor(discoverTheme.scaffoldBg.toArgb())
                val content = webViewState.content
                if (content is WebContent.Url) {
                    val url = content.url
                    // 读 forceReload 才会被 AndroidView.update 的快照观察跟踪:回退后再点同一入口时
                    // content 与旧值结构相等不触发重组,只能靠 forceReload 翻转触发重载(与 WorldPage 同)
                    val forceReload = webViewState.forceReload
                    // 池化复用时 wv.url 可能停在上次离开时的页面:与期望页不符才重载
                    val needLoad = url.isNotEmpty() && (wv.url.isNullOrBlank() || url != wv.url)
                    if (needLoad || forceReload) {
                        if (needLoad) wv.evaluateJavascript(SHOW_BODY_JS, null)
                        transition.prepareForNav()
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
