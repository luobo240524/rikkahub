package me.rerere.rikkahub.ui.components.webview

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * WebView 整页切页的交叉淡入:
 *
 * 世界页每次切页都是 loadUrl 整页重载,旧做法是页面 JS 先淡出等 170~300ms 再重载,
 * 中间只有 WebView 底色 —— 体感就是「点一下,停一下,再硬切」。
 * 这里在触发重载前把旧页画面抓成一张快照盖在上层,新页在底下加载/淡入,
 * 等 onPageFinished 再把快照淡出(约 200ms),整段过渡连续无空窗。
 *
 * 只能在主线程调用 [capture];快照失败时静默跳过(退化为原来的新页淡入,不会更差)。
 */
@Stable
class WebViewCrossfade internal constructor(
    private val state: WebViewState,
    private val scope: CoroutineScope,
) {
    var bitmap: ImageBitmap? by mutableStateOf<ImageBitmap?>(null)
        private set
    var overlayAlpha: Float by mutableFloatStateOf(0f)
        private set

    private var fadeJob: Job? = null
    private var active = false

    /** 在 loadUrl/goBack 之前调用:抓当前画面作为过渡遮罩 */
    fun capture() {
        val webView = state.webView ?: return
        if (webView.width <= 0 || webView.height <= 0) return
        val shot = runCatching {
            Bitmap.createBitmap(webView.width, webView.height, Bitmap.Config.ARGB_8888).also {
                webView.draw(Canvas(it))
            }
        }.getOrNull() ?: return
        fadeJob?.cancel()
        bitmap = shot.asImageBitmap()
        overlayAlpha = 1f
        active = true
        // 兜底:onPageFinished 偶发不回调(或页面被中断)时也要把遮罩收掉
        fadeJob = scope.launch {
            delay(1500)
            fadeOut()
        }
    }

    /** 页面加载结束(WebViewState.isLoading 翻 false)时淡出遮罩 */
    fun onLoadingFinished() {
        if (active) fadeOut()
    }

    private fun fadeOut() {
        if (!active) return
        active = false
        fadeJob?.cancel()
        fadeJob = scope.launch {
            val anim = Animatable(overlayAlpha)
            anim.animateTo(0f, tween(200))
            overlayAlpha = 0f
            bitmap = null
        }
    }
}

@Composable
fun rememberWebViewCrossfade(state: WebViewState): WebViewCrossfade {
    val scope = rememberCoroutineScope()
    val crossfade = remember(state) { WebViewCrossfade(state, scope) }
    LaunchedEffect(state) {
        snapshotFlow { state.isLoading }.collect { loading ->
            if (!loading) crossfade.onLoadingFinished()
        }
    }
    return crossfade
}

@Composable
fun WebViewCrossfadeOverlay(
    crossfade: WebViewCrossfade,
    modifier: Modifier = Modifier,
) {
    val bitmap = crossfade.bitmap ?: return
    Image(
        bitmap = bitmap,
        contentDescription = null,
        modifier = modifier.alpha(crossfade.overlayAlpha),
        contentScale = ContentScale.Crop,
    )
}
