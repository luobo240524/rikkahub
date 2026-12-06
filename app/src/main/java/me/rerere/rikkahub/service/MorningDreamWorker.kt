package me.rerere.rikkahub.service

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import me.rerere.rikkahub.data.datastore.SettingsStore
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit
import org.koin.core.context.GlobalContext

/**
 * 早间梦生成(心潮机制本地化,用户拍板一期做):每天 07:30 跑一次,
 * 对每个开内心世界的助手,昨夜真睡过(23:00-07:00 之间没有发过消息)才用快速模型
 * 从近期念头/聊天原料织一条梦(带意象与醒来心情)落库;没睡则不出,当天已生成则跳过。
 * 成本 = 每助手每天一次快速模型调用;OneTime + 自续期(跑完排下一个 07:30)。
 *
 * 真正兜底的是 [DreamGenerator] 的懒生成:梦境页打开/当天首次聊天时,如果今天还没有梦,
 * 不看夜聊硬门也会补一条。这里保留早间自动路径,让用户不打开页面也有梦。
 */
class MorningDreamWorker(
    private val appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        runCatching { generateMorningDreams() }
            .onFailure { android.util.Log.w(TAG, "generate dreams failed", it) }
        // 自续期:不管成败,排到下一个 07:30(进程被杀后 RikkaHubApp 启动也会补排)
        runCatching { scheduleNext(appContext) }
        return Result.success()
    }

    private suspend fun generateMorningDreams() {
        val koin = GlobalContext.get()
        val settingsStore = koin.get<SettingsStore>()
        val generator = koin.get<DreamGenerator>()
        // 冷启动时 settingsFlow 的初始值是 Settings.dummy()(init=true),直接 first() 会拿到空模型后
        // 静默 return——这就是「从来没有梦」的头号原因。等真实设置落盘后再跑。
        val settings = withTimeoutOrNull(15_000L) {
            settingsStore.settingsFlow.first { !it.init }
        } ?: run {
            android.util.Log.w(TAG, "settings not ready within 15s, skip morning dream")
            return
        }

        for (assistant in settings.assistants) {
            if (!assistant.innerWorldEnabled || assistant.isLongFormMode) {
                android.util.Log.d(TAG, "skip ${assistant.id}: innerWorldEnabled=false or long-form mode")
                continue
            }
            val result = runCatching {
                generator.generate(assistant, settings, respectNightChat = true)
            }.getOrElse { t ->
                DreamGenerator.DreamResult.Failed("做梦失败了:" + (t.message ?: "未知错误").take(40))
            }
            // 只回写「已梦」;早间跳过/失败不挡住梦境页的懒生成(用户几乎每晚都在聊,
            // 23-7 的睡眠硬门会让早间路径长期 skip,状态若记成 failed 就再也不会自动补梦)
            when (result) {
                is DreamGenerator.DreamResult.Saved,
                DreamGenerator.DreamResult.AlreadyDreamed ->
                    generator.noteResult(assistant.id.toString(), result)
                else -> Unit
            }
            android.util.Log.i(TAG, "dream for ${assistant.id} -> $result")
        }
    }

    companion object {
        private const val TAG = "MorningDreamWorker"
        private const val WORK_NAME = "morning_dream"
        private const val WORK_NAME_CATCH_UP = "morning_dream_catchup"
        private const val DREAM_HOUR = 7
        private const val DREAM_MINUTE = 30
        private const val CATCH_UP_UNTIL_HOUR = 12

        /**
         * App 启动调用:先保证下一个 07:30 有任务(KEEP,不取消已排任务);
         * 07:30–12:00 之间启动时另排一个立即执行的补跑任务(独立唯一名,不会顶掉正常任务),
         * Worker 内部用「今天已梦过」去重。
         */
        fun schedule(context: Context) {
            val now = LocalDateTime.now()
            val today730 = now.toLocalDate().atTime(DREAM_HOUR, DREAM_MINUTE)
            if (now.isAfter(today730) && now.hour < CATCH_UP_UNTIL_HOUR) {
                enqueue(context, now, catchUpName(now.toLocalDate()))
            }
            val next = nextMorning(now)
            enqueue(context, next, morningName(next.toLocalDate()))
        }

        /** Worker 自续期:只排下一个 07:30 */
        fun scheduleNext(context: Context) {
            val next = nextMorning(LocalDateTime.now())
            enqueue(context, next, morningName(next.toLocalDate()))
        }

        private fun nextMorning(now: LocalDateTime): LocalDateTime {
            var next = now.toLocalDate().atTime(DREAM_HOUR, DREAM_MINUTE)
            if (!next.isAfter(now)) next = next.plusDays(1)
            return next
        }

        // 唯一任务名带日期:worker 运行中自续期时,KEEP 不会再因为「同名任务正在跑」把明天的任务丢掉
        // (WorkManager 的 KEEP 对未完成的同名任务直接丢弃,r401 之前的自续期因此只生效一次)。
        private fun morningName(date: LocalDate): String = "${WORK_NAME}_$date"
        private fun catchUpName(date: LocalDate): String = "${WORK_NAME_CATCH_UP}_$date"

        private fun enqueue(context: Context, target: LocalDateTime, workName: String) {
            val delay = Duration.between(LocalDateTime.now(), target).toMillis().coerceAtLeast(0L)
            val request = OneTimeWorkRequestBuilder<MorningDreamWorker>()
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(workName, ExistingWorkPolicy.KEEP, request)
        }
    }
}
