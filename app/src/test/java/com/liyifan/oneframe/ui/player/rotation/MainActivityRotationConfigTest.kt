/*
[INPUT]: 依赖 JUnit 4、Robolectric（Robolectric、@Config、Shadows）、androidx.test（AndroidJUnit4、ApplicationProvider）、android.content（ComponentName、Context、pm.ActivityInfo、pm.PackageManager、res.Configuration）、MainActivity、OneFrameApplication 与 test.testing.DebugVariantComposeUiRule
[OUTPUT]: 导出 MainActivityRotationConfigTest（PackageManager 读取清单断言 MainActivity 声明 orientation/screenSize/screenLayout/keyboardHidden 四项 configChanges；Robolectric ActivityController.configurationChange 竖横翻转后 Activity 实例不变且未销毁，2 个用例）
[POS]: ui/player/rotation 的旋转不重建门禁。锁定 MainActivity 在清单声明四项 configChanges 且真实配置变化走 onConfigurationChanged 而非重建实例。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.ui.player.rotation

import android.content.ComponentName
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.oneframe.MainActivity
import com.liyifan.oneframe.OneFrameApplication
import com.liyifan.oneframe.testing.DebugVariantComposeUiRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = OneFrameApplication::class)
class MainActivityRotationConfigTest {
    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(DebugVariantComposeUiRule)

    private val requiredRotationConfigChanges: Int =
        ActivityInfo.CONFIG_ORIENTATION or
            ActivityInfo.CONFIG_SCREEN_SIZE or
            ActivityInfo.CONFIG_SCREEN_LAYOUT or
            ActivityInfo.CONFIG_KEYBOARD_HIDDEN

    @Test
    fun manifest_declaresRotationConfigChanges() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val activityInfo = context.packageManager.getActivityInfo(
            ComponentName(context, MainActivity::class.java),
            PackageManager.GET_META_DATA,
        )
        assertEquals(
            "MainActivity 必须声明四项旋转 configChanges",
            requiredRotationConfigChanges,
            activityInfo.configChanges and requiredRotationConfigChanges,
        )
    }

    @Test
    fun orientationConfigurationChange_doesNotRecreateMainActivity() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        try {
            val activity = controller.get()
            val current = activity.resources.configuration
            val landscape = Configuration(current).apply {
                orientation = Configuration.ORIENTATION_LANDSCAPE
                screenWidthDp = current.screenHeightDp.coerceAtLeast(1)
                screenHeightDp = current.screenWidthDp.coerceAtLeast(1)
            }

            controller.configurationChange(landscape)

            assertSame("旋转配置变化不得重建 MainActivity", activity, controller.get())
            assertFalse("旋转配置变化不得销毁 MainActivity", activity.isDestroyed)
            assertEquals(
                Configuration.ORIENTATION_LANDSCAPE,
                activity.resources.configuration.orientation,
            )
        } finally {
            controller.pause().stop().destroy()
        }
    }
}
