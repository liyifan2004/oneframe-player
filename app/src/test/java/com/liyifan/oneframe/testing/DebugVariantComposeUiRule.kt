/*
[INPUT]: 依赖 JUnit 4（TestRule、Description、Statement、Assume.assumeTrue）与 BuildConfig.DEBUG
[OUTPUT]: 导出 DebugVariantComposeUiRule（在 release 变体下以 JUnit 假设跳过 Robolectric + Compose UI 测试，并写明跳过原因）
[POS]: test/testing 的共享测试规则。经 RuleChain 包在 createComposeRule 外层，在任何 Activity 启动前判定变体，避免 release 合并清单缺少测试用 ComponentActivity 时启动失败。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.testing

import com.liyifan.oneframe.BuildConfig
import org.junit.Assume.assumeTrue
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement

/** release 变体的合并清单不含测试用 ComponentActivity，Robolectric + Compose UI 测试只在 debug 变体执行。 */
object DebugVariantComposeUiRule : TestRule {
    override fun apply(base: Statement, description: Description): Statement = object : Statement() {
        override fun evaluate() {
            assumeTrue(
                "release 变体的合并清单不含测试用 ComponentActivity，Robolectric + Compose UI 测试只在 debug 变体执行",
                BuildConfig.DEBUG,
            )
            base.evaluate()
        }
    }
}
