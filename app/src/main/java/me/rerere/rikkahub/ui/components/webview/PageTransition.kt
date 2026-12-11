package me.rerere.rikkahub.ui.components.webview

import android.animation.ValueAnimator
import android.view.View
import android.view.animation.OvershootInterpolator
import android.webkit.WebView

/** 用户要「慢一点」：预览 380ms 上调到 500ms */
private const val PAGE_TRANSITION_DURATION_MS = 500L

/**
 * 世界页（我的世界 / 内心世界）的统一转场：纸色幕布 + 贺卡轻弹。
 *
 * 背景：两个世界都是整页 WebView，页面内跳转走 `loadUrl` 文档级切换，旧页会瞬间消失；
 * 池复用时还会先把上次停留的页面显示出来，再硬切成目标页（开屏跳屏）。
 *
 * 做法：
 *  - 加载/跳转前把 WebView 立即透明，露出父容器纸色（不闪白、不露旧页）；
 *  - `onPageCommitVisible`（或超时兜底）后，用原生 View 动画把整页从
 *    `alpha 0 / scale .96 / translateY 18dp / rotate -1.2°` 弹到正常态；
 *  - 只在原生 View 上做 alpha/scale/translation/rotation，不截图、不改页面结构。
 *
 * 时长按用户 2026-12-11 确认的「③ 贺卡轻弹，速度再慢一点」定为 500ms。
 */
class PageTransitionController(
    private val durationMs: Long = PAGE_TRANSITION_DURATION_MS,
) {
    private var webView: WebView? = null
    private var awaitingReveal = false
    private val fallback = Runnable { revealNow() }

    /** 池内 WebView 可能换实例：每次 factory/update 都重新绑定 */
    fun bind(view: WebView) {
        if (webView !== view) {
            webView?.removeCallbacks(fallback)
            webView = view
            awaitingReveal = false
            resetView(view)
        }
    }

    /**
     * 进页/池复用时调用：目标 URL 与池里停留的页面不一致就先隐藏，
     * 避免「上次的页面 → 硬切目标页」；一致则确保完全显示。
     */
    fun prepareForLoad(targetUrl: String?) {
        val view = webView ?: return
        val current = view.url
        if (targetUrl.isNullOrBlank() || current.isNullOrBlank() || current != targetUrl) {
            hideForTransition()
        } else {
            reset()
        }
    }

    /** 页面内跳转/返回前调用：先透明，等新文档 commit 后再弹入 */
    fun prepareForNav() {
        hideForTransition()
    }

    /** onPageCommitVisible：新文档已可见，开始弹入 */
    fun onCommitVisible() {
        if (awaitingReveal) revealNow()
    }

    /** 离开页面/入池/销毁前调用：取消动画与兜底，恢复完整显示 */
    fun release() {
        val view = webView ?: return
        view.removeCallbacks(fallback)
        awaitingReveal = false
        view.animate().cancel()
        resetView(view)
        webView = null
    }

    private fun hideForTransition() {
        val view = webView ?: return
        view.removeCallbacks(fallback)
        view.animate().cancel()
        awaitingReveal = true
        view.alpha = 0f
        view.scaleX = START_SCALE
        view.scaleY = START_SCALE
        view.translationY = dp(view, START_TRANSLATION_DP)
        view.rotation = START_ROTATION
        view.postDelayed(fallback, FALLBACK_MS)
    }

    private fun revealNow() {
        val view = webView ?: return
        if (!awaitingReveal) return
        // commit 可能早于 AndroidView 挂载：等挂载后再跑动画，避免停在 alpha 0
        if (!view.isAttachedToWindow) {
            view.post { revealNow() }
            return
        }
        awaitingReveal = false
        view.removeCallbacks(fallback)
        if (!ValueAnimator.areAnimatorsEnabled()) {
            resetView(view)
            return
        }
        view.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .translationY(0f)
            .rotation(0f)
            .setDuration(durationMs)
            .setInterpolator(OvershootInterpolator(OVERSHOOT_TENSION))
            .start()
    }

    private fun reset() {
        val view = webView ?: return
        view.removeCallbacks(fallback)
        awaitingReveal = false
        view.animate().cancel()
        resetView(view)
    }

    private fun resetView(view: View) {
        view.alpha = 1f
        view.scaleX = 1f
        view.scaleY = 1f
        view.translationY = 0f
        view.rotation = 0f
    }

    private fun dp(view: View, value: Float): Float =
        value * view.resources.displayMetrics.density

    companion object {
        private const val START_SCALE = 0.96f
        private const val START_TRANSLATION_DP = 18f
        private const val START_ROTATION = -1.2f
        /** 兜底：commit 回调偶发不触发时也要把页面显示出来 */
        private const val FALLBACK_MS = 1200L
        /** 花园贺卡那种“弹一下再落定”的回弹，别太夸张 */
        private const val OVERSHOOT_TENSION = 0.55f
    }
}
