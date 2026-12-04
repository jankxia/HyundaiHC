package com.jankxia.hyundaic.diagnostics

import kotlin.test.Test
import kotlin.test.assertTrue

/** 崩溃日志正文：版本、线程、机型、时间和完整堆栈（含 `Caused by`）一个都不能少。 */
class CrashHandlerTest {

    @Test
    fun describeCarriesVersionThreadAndFullStack() {
        val error = IllegalStateException(
            "会话已经结束",
            java.io.IOException("USB 设备被拔掉"),
        )
        val text = CrashHandler.describe(Thread("HyundaiHC-Session-1"), error, "0.2.12(212)")

        assertTrue(text.startsWith("闪退：java.lang.IllegalStateException"), text)
        assertTrue(text.contains("会话已经结束"), "要带异常消息")
        assertTrue(text.contains("版本 0.2.12(212)"), "要带版本号，才分得清是不是旧包")
        assertTrue(text.contains("线程 HyundaiHC-Session-1"), "要带线程名，才看得出崩在哪条链路")
        assertTrue(text.contains("API "), "要带系统版本")
        assertTrue(text.contains("时间 "), "要带时间")
        assertTrue(text.contains("Caused by: java.io.IOException: USB 设备被拔掉"), "Caused by 不能被吞")
        assertTrue(text.contains("at com.jankxia.hyundaic"), "要带本应用的调用栈")
    }

    @Test
    fun describeSurvivesExceptionWithoutMessage() {
        val text = CrashHandler.describe(Thread("main"), RuntimeException(), "0.2.12(212)")
        assertTrue(text.contains("闪退：java.lang.RuntimeException"), text)
    }
}
