package me.rerere.rikkahub.data.model

import me.rerere.rikkahub.utils.JsonInstant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantModeTest {

    @Test
    fun `default mode is small phone`() {
        val assistant = Assistant()
        assertEquals(AssistantMode.SMALL_PHONE, assistant.assistantMode)
        assertFalse(assistant.isLongFormMode)
    }

    @Test
    fun `long form mode flips computed flag`() {
        assertTrue(Assistant(assistantMode = AssistantMode.LONG_FORM).isLongFormMode)
    }

    @Test
    fun `mode serializes with stable name and old json falls back to default`() {
        val encoded = JsonInstant.encodeToString(
            Assistant.serializer(),
            Assistant(assistantMode = AssistantMode.LONG_FORM),
        )
        assertTrue(encoded.contains("\"assistantMode\":\"long_form\""))
        assertTrue(
            JsonInstant.decodeFromString(Assistant.serializer(), encoded).isLongFormMode
        )
        assertEquals(
            AssistantMode.SMALL_PHONE,
            JsonInstant.decodeFromString(Assistant.serializer(), "{}").assistantMode,
        )
    }
}
