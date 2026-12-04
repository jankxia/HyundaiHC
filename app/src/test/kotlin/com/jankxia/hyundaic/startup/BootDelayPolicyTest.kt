package com.jankxia.hyundaic.startup

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 开机自启的延迟档位：只认给出来的那几档，别的值回到默认；闹钟按开机以来的时长算。 */
class BootDelayPolicyTest {

    @Test
    fun onlyTheOfferedDelaysAreValid() {
        assertEquals(listOf(5, 10, 15), BootDelayPolicy.CHOICES_SECONDS)
        assertEquals(10, BootDelayPolicy.DEFAULT_SECONDS)
        assertTrue(BootDelayPolicy.DEFAULT_SECONDS in BootDelayPolicy.CHOICES_SECONDS)
    }

    @Test
    fun everyOfferedChoiceSurvivesNormalization() {
        for (seconds in BootDelayPolicy.CHOICES_SECONDS) {
            assertEquals(seconds, BootDelayPolicy.normalize(seconds))
        }
    }

    @Test
    fun unknownValuesFallBackToTheDefault() {
        // 30 / 40 / 50 / 60 已经不在档位里了：旧版本存下的值要落回默认，不能继续按 30 秒排闹钟。
        for (bad in listOf(0, -10, 3, 20, 30, 40, 50, 60, 120, Int.MAX_VALUE, Int.MIN_VALUE)) {
            assertEquals(BootDelayPolicy.DEFAULT_SECONDS, BootDelayPolicy.normalize(bad), "$bad")
        }
    }

    @Test
    fun delaysAreCountedInMilliseconds() {
        assertEquals(5_000L, BootDelayPolicy.delayMillis(5))
        assertEquals(10_000L, BootDelayPolicy.delayMillis(10))
        assertEquals(15_000L, BootDelayPolicy.delayMillis(15))
        // 存进来的怪值先落到默认档，再换算
        assertEquals(10_000L, BootDelayPolicy.delayMillis(0))
    }

    @Test
    fun theHintShowsTheEffectiveDelay() {
        assertEquals("开机后延迟 10 秒打开", BootDelayPolicy.describe(10))
        assertEquals("开机后延迟 15 秒打开", BootDelayPolicy.describe(15))
        assertEquals("开机后延迟 10 秒打开", BootDelayPolicy.describe(7), "非法值按默认显示")
    }

    @Test
    fun theDelayedActionIsItsOwn() {
        assertEquals("com.jankxia.hyundaic.action.DELAYED_BOOT_LAUNCH", BootDelayPolicy.ACTION_DELAYED_LAUNCH)
        assertEquals(false, BootStartPolicy.isBootBroadcast(BootDelayPolicy.ACTION_DELAYED_LAUNCH))
    }
}
