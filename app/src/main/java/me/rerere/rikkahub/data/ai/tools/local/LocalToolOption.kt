package me.rerere.rikkahub.data.ai.tools.local

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
sealed class LocalToolOption {
    @Serializable
    @SerialName("javascript_engine")
    data object JavascriptEngine : LocalToolOption()

    @Serializable
    @SerialName("time_info")
    data object TimeInfo : LocalToolOption()

    @Serializable
    @SerialName("clipboard")
    data object Clipboard : LocalToolOption()

    @Serializable
    @SerialName("tts")
    data object Tts : LocalToolOption()

    @Serializable
    @SerialName("ask_user")
    data object AskUser : LocalToolOption()

    @Serializable
    @SerialName("screen_time")
    data object ScreenTime : LocalToolOption()

    @Serializable
    @SerialName("calendar")
    data object Calendar : LocalToolOption()

    @Serializable
    @SerialName("chart_display")
    data object ChartDisplay : LocalToolOption()

    @Serializable
    @SerialName("send_sticker")
    data object SendSticker : LocalToolOption()

    @Serializable
    @SerialName("send_voice")
    data object SendVoice : LocalToolOption()

    @Serializable
    @SerialName("music_control")
    data object MusicControl : LocalToolOption()

    @Serializable
    @SerialName("read_together")
    data object ReadTogether : LocalToolOption()

    @Serializable
    @SerialName("hang_up_call")
    data object HangUpCall : LocalToolOption()

    @Serializable
    @SerialName("search_messages")
    data object SearchMessages : LocalToolOption()

    @Serializable
    @SerialName("mood_checkin")
    data object MoodCheckin : LocalToolOption()

    @Serializable
    @SerialName("moments")
    data object Moments : LocalToolOption()

    @Serializable
    @SerialName("secrets")
    data object Secrets : LocalToolOption()

    @Serializable
    @SerialName("anniversary")
    data object Anniversary : LocalToolOption()

    @Serializable
    @SerialName("app_lock")
    data object AppLock : LocalToolOption()

    @Serializable
    @SerialName("alarm")
    data object Alarm : LocalToolOption()

    @Serializable
    @SerialName("phone_use")
    data object PhoneUse : LocalToolOption()
}
