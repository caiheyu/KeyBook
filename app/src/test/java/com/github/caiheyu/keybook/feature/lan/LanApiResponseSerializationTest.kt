package com.github.caiheyu.keybook.feature.lan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression test: plain mutation responses ({"ok":true,...}) must serialize.
 * They used to be built with mapOf(...), which made kotlinx.serialization
 * fail with "Serializer for class 'Any' is not found" and every mutation
 * API (including workspace switching from the desktop browser) return 500.
 */
class LanApiResponseSerializationTest {
    private val json = kotlinx.serialization.json.Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    @Test
    fun okResponseSerializesToJson() {
        val encoded = json.encodeToString(OkResponseDto(ok = true))
        assertEquals("""{"ok":true}""", encoded)
    }

    @Test
    fun okWithWorkspaceResponseSerializesToJson() {
        val encoded = json.encodeToString(
            OkWithWorkspaceResponseDto(ok = true, currentWorkspaceId = "ws-1"),
        )
        assertTrue(encoded.contains(""""currentWorkspaceId":"ws-1""""))
        assertTrue(encoded.contains(""""ok":true"""))
    }
}
