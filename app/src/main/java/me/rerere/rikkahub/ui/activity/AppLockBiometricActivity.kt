package me.rerere.rikkahub.ui.activity

import android.os.Bundle
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import me.rerere.rikkahub.data.applock.AppLockVerifyBus

/**
 * 生物识别宿主：悬浮层不能直接弹 BiometricPrompt，由无障碍服务拉起这个透明 Activity。
 * 拉之前服务会先撤掉悬浮层；取消/失败要通知服务把验证页盖回来，成功则直接放行。
 */
class AppLockBiometricActivity : FragmentActivity() {
    companion object {
        const val EXTRA_PACKAGE = "app_lock_package"
    }

    private var packageName: String = ""
    private var resolved = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        packageName = intent.getStringExtra(EXTRA_PACKAGE).orEmpty()
        if (packageName.isBlank()) {
            finish()
            return
        }
        val canAuthenticate = BiometricManager.from(this)
            .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK)
        if (canAuthenticate != BiometricManager.BIOMETRIC_SUCCESS) {
            notifyCancelledOnce()
            finish()
            return
        }
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    resolved = true
                    AppLockVerifyBus.notifyVerified(packageName)
                    finish()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    notifyCancelledOnce()
                    finish()
                }

                override fun onAuthenticationFailed() {
                    // 指纹不匹配时系统弹窗自己提示，保持打开让用户重试
                }
            },
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("验证身份")
                .setSubtitle("解锁受限应用")
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
                .setNegativeButtonText("取消")
                .build()
        )
    }

    override fun onDestroy() {
        // 按返回键/被系统回收时也要把验证页盖回来；旋转重建不算取消
        if (!isChangingConfigurations) {
            notifyCancelledOnce()
        }
        super.onDestroy()
    }

    private fun notifyCancelledOnce() {
        if (resolved) return
        resolved = true
        if (packageName.isNotBlank()) {
            AppLockVerifyBus.notifyCancelled(packageName)
        }
    }
}
