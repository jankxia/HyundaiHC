package com.jankxia.hyundaic.diagnostics

import android.content.Context
import android.os.Build
import com.jankxia.hyundaic.platform.log.Log
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 全局未捕获异常捕获：闪退的堆栈直接写进诊断日志，「导出诊断日志」时能一起带出来。
 *
 * 为什么需要它：车机上的普通应用读不到 logcat（安卓 4.1 起 `READ_LOGS` 是系统签名权限），
 * 能导出的只有应用自己写的诊断日志。原来只在启动时去 `logcat -b crash` 里捞上一次的崩溃记录，
 * 那条路在车机上经常读不到（缓冲被清、权限被限），最该看的崩溃现场反而拿不到。
 *
 * 三件事：
 * 1. 把完整堆栈（含 `Caused by`）**同步**写进诊断日志文件：不走 [LogRecorder] 的队列，写完 `fd.sync()`，
 *    进程马上被杀也留得下来。**不受「记录连接日志」开关影响**——开关是给逐帧日志省开销用的，崩溃一辈子只有一次。
 * 2. 同时带上版本号、机型、系统版本、当前线程——判断是不是旧包、是不是某个 ROM 特有行为全靠这些。
 * 3. 记完把异常交回给系统默认处理器：该弹的「应用已停止」照弹，进程该退照退，不改变系统行为。
 *
 * 只装一次（[install] 幂等）；装之前已经存在的处理器会串在最后调用，不吞掉别人的处理。
 */
internal object CrashHandler {

    private const val TAG = "HyundaiHC-Crash"

    /** 已经装过了，重复调用直接返回。 */
    @Volatile
    private var installed = false

    /** 上一个处理器：记完日志后交给它，保持系统原本的行为（弹框、写 logcat、结束进程）。 */
    private var previous: Thread.UncaughtExceptionHandler? = null

    /**
     * 装到当前线程的默认处理器上。应用启动时调一次；重复调用无副作用。
     *
     * [version] 是给日志用的版本描述，形如 `0.2.12(212)`，由调用方从 `BuildConfig` 拼好传进来，
     * 免得这一层依赖 `BuildConfig`（单测里跑不了）。
     */
    fun install(app: Context, version: String) {
        if (installed) return
        synchronized(this) {
            if (installed) return
            installed = true
            val context = app.applicationContext
            previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, error ->
                try {
                    record(context, thread, error, version)
                } catch (e: Throwable) {
                    // 记日志本身出错也绝不能盖掉原始崩溃：吞掉，继续交给系统。
                    Log.w(TAG, "记录崩溃日志失败：${e.javaClass.simpleName}")
                }
                previous?.uncaughtException(thread, error)
            }
        }
    }

    /** 记一条崩溃。抽出来是为了能直接测（[install] 会改全局状态，测试不好还原）。 */
    internal fun record(app: Context, thread: Thread, error: Throwable, version: String) {
        val text = describe(thread, error, version)
        // 不受开关影响：这是唯一一次拿到崩溃现场的机会。
        appendToLogFile(app, text)
        // logcat 也打一份，adb 连着时不用导出文件就能看到。
        Log.e(TAG, text)
    }

    /** 崩溃日志的正文：一段摘要 + 完整堆栈。 */
    internal fun describe(thread: Thread, error: Throwable, version: String): String {
        val head = buildString {
            append("闪退：").append(error.javaClass.name)
            error.message?.takeIf { it.isNotBlank() }?.let { append(": ").append(it) }
            append("\n  版本 ").append(version)
            append("\n  线程 ").append(thread.name)
            append("\n  机型 ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
            append("（安卓 ").append(Build.VERSION.RELEASE).append(" / API ").append(Build.VERSION.SDK_INT).append("）")
            append("\n  时间 ").append(SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()))
        }
        val stack = StringWriter()
        PrintWriter(stack).use { error.printStackTrace(it) }
        return head + "\n" + stack.toString().trimEnd()
    }

    /**
     * 直接追加到诊断日志文件并落盘。不走 [LogRecorder] 的队列：队列是异步写的，进程被杀时还没来得及写就丢了。
     * 写失败就算了——崩溃日志不该把崩溃处理本身搞挂。
     */
    private fun appendToLogFile(app: Context, text: String) {
        val dir = File(app.filesDir, LogRecorder.DIR).apply { mkdirs() }
        val file = File(dir, LogRecorder.CURRENT)
        try {
            FileOutputStream(file, true).use { out ->
                out.write(buildString {
                    append("\n===== ").append(stamp()).append(" HyundaiHC 崩溃 =====").append('\n')
                    append(text).append('\n')
                }.toByteArray(Charsets.UTF_8))
                out.flush()
                // 立刻落盘：崩溃后进程可能马上被系统杀掉，缓冲区里的内容会丢。
                out.fd.sync()
            }
        } catch (e: IOException) {
            Log.w(TAG, "崩溃日志写不进文件：${e.message}")
        }
    }

    private fun stamp(): String = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
}
