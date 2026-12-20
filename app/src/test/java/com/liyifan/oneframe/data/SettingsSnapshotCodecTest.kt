/*
[INPUT]: 依赖 JUnit 4 与主源码 data（RawSettingsSnapshot、SettingsSnapshotCodec）
[OUTPUT]: 导出 SettingsSnapshotCodecTest（全部偏好类型 String/Boolean/Int/Long/Float/Set<String> 与特殊浮点往返、非法 JSON 与类型拒绝、不支持值类型拒绝，3 个用例）
[POS]: test/data 的设置原始快照编解码纯 JVM 单测。锁定 app_settings 与 app_language 全部键按类型无损往返，以及畸形载荷统一拒绝。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SettingsSnapshotCodecTest {
    @Test
    fun roundtrip_preserves_all_preference_types_and_unknown_keys() {
        val snapshot = RawSettingsSnapshot(
            settings = linkedMapOf(
                "theme_id" to "night_berry",
                "quoted" to "值含 \"引号\" \\ 换行\n",
                "flag" to true,
                "count" to 7,
                "timestamp" to Long.MAX_VALUE,
                "ratio" to 1.25f,
                "labels" to linkedSetOf("a", "b", "c"),
                "empty" to "",
            ),
            language = linkedMapOf("app_language" to "zh"),
        )

        val decoded = SettingsSnapshotCodec.decode(SettingsSnapshotCodec.encode(snapshot))

        assertEquals(snapshot, decoded)
    }

    @Test
    fun roundtrip_preserves_special_float_values() {
        val specials = linkedMapOf(
            "nan" to Float.NaN,
            "positiveInfinity" to Float.POSITIVE_INFINITY,
            "negativeInfinity" to Float.NEGATIVE_INFINITY,
            "negativeZero" to -0.0f,
            "maxValue" to Float.MAX_VALUE,
        )
        val snapshot = RawSettingsSnapshot(settings = specials, language = emptyMap())

        val decoded = SettingsSnapshotCodec.decode(SettingsSnapshotCodec.encode(snapshot))
        specials.forEach { (key, expected) ->
            val actual = decoded.settings.getValue(key) as Float
            assertEquals("$key 的原始位应无损", expected.toRawBits(), actual.toRawBits())
        }
    }

    @Test
    fun rejects_malformed_payloads_and_unsupported_values() {
        val malformed = listOf(
            "not json",
            "[]",
            """{"settings":{},"language":[]}""",
            """{"language":{}}""",
            """{"settings":{},"language":{"k":"raw"}}""",
            """{"settings":{"k":{}},"language":{}}""",
            """{"settings":{"k":{"type":"string"}},"language":{}}""",
            """{"settings":{"k":{"type":"unknown","value":"1"}},"language":{}}""",
            """{"settings":{"k":{"type":"string","value":1}},"language":{}}""",
            """{"settings":{"k":{"type":"boolean","value":"yes"}},"language":{}}""",
            """{"settings":{"k":{"type":"int","value":"abc"}},"language":{}}""",
            """{"settings":{"k":{"type":"long","value":"abc"}},"language":{}}""",
            """{"settings":{"k":{"type":"float","value":"abc"}},"language":{}}""",
            """{"settings":{"k":{"type":"stringSet","value":"a"}},"language":{}}""",
            """{"settings":{"k":{"type":"stringSet","value":["a",1]}},"language":{}}""",
        )
        malformed.forEach { raw ->
            assertThrows(IllegalArgumentException::class.java) {
                SettingsSnapshotCodec.decode(raw)
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            SettingsSnapshotCodec.encode(RawSettingsSnapshot(settings = mapOf("bad" to Any()), language = emptyMap()))
        }
        assertThrows(IllegalArgumentException::class.java) {
            SettingsSnapshotCodec.encode(RawSettingsSnapshot(settings = mapOf("bad" to setOf(1)), language = emptyMap()))
        }
    }
}
