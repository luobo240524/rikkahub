package me.rerere.rikkahub.service

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.WorkManager
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit
import me.rerere.rikkahub.R
import me.rerere.rikkahub.WORLD_LETTER_NOTIFICATION_CHANNEL_ID
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.datastore.getAssistantById
import me.rerere.rikkahub.data.world.WorldRepository
import me.rerere.rikkahub.utils.NotificationUtil
import org.koin.core.context.GlobalContext
import kotlin.uuid.Uuid

class WorldLetterDeliveryWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getLong(KEY_LETTER_ID, 0L)
        if (id <= 0L) return Result.failure()
        val repository = GlobalContext.get().get<WorldRepository>()
        val letters = repository.getDueLetters()
        val letter = letters.firstOrNull { it.id == id } ?: return Result.success()

        // 收件人分流:用户写给 TA 的预约信到点 → 后台唤醒 TA 读信(不依赖系统通知权限);
        // TA 写给用户的信 → 系统通知用户去邮局拆。
        if (letter.author == "user") {
            val dispatched = runCatching {
                GlobalContext.get().get<SocialNotifyController>()
                    .notifyLetterDelivered(letter.assistantId, letter.id)
            }.getOrDefault(false)
            if (dispatched) repository.markLetterNotified(letter.id)
            return Result.success()
        }

        // 无通知权限:保持未通知状态,下次启动恢复排程时补发(不静默吞掉这封信)
        if (!NotificationUtil.hasNotificationPermission(applicationContext)) return Result.success()
        // 长文模式:世界/来信整组收纳,TA 写给用户的信也不发系统通知。
        // 不标记已处理,下次启动恢复排程时若已切回小手机模式再补发,避免信被静默吞掉。
        // 设置未就绪(冷启动 dummy)时不拦截,保持原有通知行为。
        val settings = runCatching {
            kotlinx.coroutines.withTimeoutOrNull(10_000L) {
                GlobalContext.get().get<SettingsStore>().settingsFlow.first { !it.init }
            }
        }.getOrNull()
        if (settings != null) {
            val assistant = runCatching { Uuid.parse(letter.assistantId) }.getOrNull()
                ?.let { settings.getAssistantById(it) }
            if (assistant?.isLongFormMode == true) {
                return Result.success()
            }
        }
        if (!repository.markLetterNotified(letter.id)) return Result.success()
        val intent = Intent(applicationContext, me.rerere.rikkahub.RouteActivity::class.java).apply {
            action = ACTION_WORLD_LETTER
            putExtra(EXTRA_ASSISTANT_ID, letter.assistantId)
            putExtra(EXTRA_LETTER_ID, letter.id)
        }
        val pending = PendingIntent.getActivity(
            applicationContext,
            letter.id.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        NotificationUtil.notify(applicationContext, WORLD_LETTER_NOTIFICATION_CHANNEL_ID, letter.id.toInt()) {
            title = "一封信送达了"
            content = "邮局里有一封信，等你拆开。"
            smallIcon = R.drawable.ic_stat_sonder
            autoCancel = true
            category = NotificationCompat.CATEGORY_MESSAGE
            contentIntent = pending
            useBigTextStyle = true
        }
        return Result.success()
    }

    companion object {
        const val ACTION_WORLD_LETTER = "me.rerere.rikkahub.action.WORLD_LETTER"
        const val EXTRA_ASSISTANT_ID = "assistantId"
        const val EXTRA_LETTER_ID = "letterId"
        private const val KEY_LETTER_ID = "letterId"

        fun workName(id: Long) = "world_letter_delivery_$id"

        fun schedule(context: Context, id: Long, scheduledAt: Long?) {
            if (scheduledAt == null) return
            val delay = (scheduledAt - System.currentTimeMillis()).coerceAtLeast(0L)
            val request = OneTimeWorkRequestBuilder<WorldLetterDeliveryWorker>()
                .setInputData(Data.Builder().putLong(KEY_LETTER_ID, id).build())
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                workName(id), ExistingWorkPolicy.REPLACE, request,
            )
        }
    }
}
