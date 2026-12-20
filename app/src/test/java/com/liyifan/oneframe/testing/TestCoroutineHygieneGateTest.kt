/*
[INPUT]: 依赖 JUnit 4、java.io.File 与同包 KotlinSourceScanner；读取 app/src/test/java 下全部单元测试源码
[OUTPUT]: 导出 TestCoroutineHygieneGateTest（单元测试协程卫生门禁：禁止直接 viewModelScope.cancel()；含 viewModelStore.clear() 或构造视图模型的测试必须调用 cancelViewModelScopeAndJoin() 等待取消完成；禁止用 Unconfined 调度器作 Main，4 个用例）
[POS]: test/testing 的测试卫生门禁。跨测试残留协程在主调度器重置后回到主调度器会抛致命异常并污染后续测试（表现为随机 UncaughtExceptionsBeforeTest）；本门禁锁定「先取消再等待」的收尾方式与 StandardTestDispatcher + runTest 的主调度器约定。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.testing

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TestCoroutineHygieneGateTest {
    private val sources: List<Pair<String, String>> by lazy {
        val workingDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile
        val testJavaDir = listOf(
            File(workingDir, "app/src/test/java"),
            File(workingDir, "src/test/java"),
        ).first { it.isDirectory }.canonicalFile
        assertTrue("找不到单元测试源码目录：$testJavaDir", testJavaDir.isDirectory)
        KotlinSourceScanner.kotlinSources(testJavaDir).map { file ->
            file.name to KotlinSourceScanner.maskNonCode(file.readText(Charsets.UTF_8))
        }
    }

    private fun offenders(predicate: (String) -> Boolean): List<String> =
        sources.filter { (_, code) -> predicate(code) }.map { (name, _) -> name }.sorted()

    @Test
    fun tests_never_cancel_view_model_scope_without_waiting() {
        val offenders = offenders { code -> code.contains("viewModelScope.cancel(") }
        assertTrue(
            "以下测试直接调用 viewModelScope.cancel() 且无法等待取消完成，请改用 cancelViewModelScopeAndJoin()：$offenders",
            offenders.isEmpty(),
        )
    }

    @Test
    fun tests_clearing_view_model_store_wait_for_cancellation() {
        val offenders = offenders { code ->
            code.contains("viewModelStore.clear()") && !code.contains("cancelViewModelScopeAndJoin(")
        }
        assertTrue(
            "以下测试清空 ViewModelStore 前未等待取消完成，请在清空前调用 cancelViewModelScopeAndJoin()：$offenders",
            offenders.isEmpty(),
        )
    }

    @Test
    fun tests_constructing_view_models_release_them_with_join() {
        val viewModelCall = Regex("""\b[A-Z]\w*ViewModel\(""")
        val offenders = offenders { code ->
            viewModelCall.containsMatchIn(code) && !code.contains("cancelViewModelScopeAndJoin(")
        }
        assertTrue(
            "以下测试构造了视图模型却未调用 cancelViewModelScopeAndJoin() 等待取消完成：$offenders",
            offenders.isEmpty(),
        )
    }

    @Test
    fun tests_never_use_unconfined_dispatcher_as_main() {
        val offenders = offenders { code ->
            code.contains("MainDispatcherRule(UnconfinedTestDispatcher(") ||
                code.contains("Dispatchers.setMain(Dispatchers.Unconfined)")
        }
        assertTrue(
            "以下测试用 Unconfined 调度器作 Main，请改用 MainDispatcherRule() 默认的 StandardTestDispatcher + runTest：$offenders",
            offenders.isEmpty(),
        )
    }
}
