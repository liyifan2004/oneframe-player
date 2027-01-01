import org.gradle.api.tasks.testing.Test
import java.io.FileInputStream
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.detekt)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.kover)
    alias(libs.plugins.roborazzi)
}

// golden 截图基线保存在源码树内，可在 record/verify 之间复用且随仓库提交。
roborazzi {
    outputDir.set(layout.projectDirectory.dir("src/test/screenshots"))
}

// Roborazzi record/verify/compare 任务只执行截图测试；普通单测任务排除截图测试类，
// 避免 Robolectric 沙箱在常规单测 JVM 中初始化并把后台线程异常带到后续测试。
gradle.taskGraph.whenReady {
    val roborazziTaskPrefixes = listOf(
        "recordRoborazzi",
        "verifyRoborazzi",
        "compareRoborazzi",
        "verifyAndRecordRoborazzi",
    )
    val runsRoborazzi = allTasks.any { task ->
        roborazziTaskPrefixes.any { prefix -> task.name.startsWith(prefix) }
    }
    val screenshotTests = listOf(
        "com.liyifan.oneframe.ui.screenshots.GoldenScreenshotTest",
        "com.liyifan.oneframe.ui.screenshots.PlayerChromeEvidenceScreenshotTest",
        "com.liyifan.oneframe.ui.screenshots.PlayerChromeFixScreenshotTest",
        "com.liyifan.oneframe.ui.screenshots.QueueSheetScreenshotTest",
        "com.liyifan.oneframe.ui.screenshots.PlayerSettingsScreenshotTest",
        "com.liyifan.oneframe.ui.screenshots.UpdateW20ScreenshotTest",
        "com.liyifan.oneframe.ui.screenshots.UndoFeedbackScreenshotTest",
        "com.liyifan.oneframe.ui.screenshots.SettingsOverviewScreenshotTest",
        "com.liyifan.oneframe.ui.screenshots.PageBaselineScreenshotTest",
        "com.liyifan.oneframe.ui.screenshots.NaturalSortScreenshotTest",
        "com.liyifan.oneframe.ui.screenshots.PlaybackHistoryScreenshotTest",
        "com.liyifan.oneframe.ui.screenshots.Q1PressFeedbackScreenshotTest",
        "com.liyifan.oneframe.ui.screenshots.Q2QueueScreenshotTest",
        "com.liyifan.oneframe.ui.screenshots.Q3PlayerCompactScreenshotTest",
        "com.liyifan.oneframe.ui.screenshots.Q4GestureHudScreenshotTest",
        "com.liyifan.oneframe.ui.screenshots.Q5HomeScreenshotTest",
        "com.liyifan.oneframe.ui.screenshots.Q8RedesignScreenshotTest",
        "com.liyifan.oneframe.ui.screenshots.Q9RedesignScreenshotTest",
        "com.liyifan.oneframe.ui.screenshots.Q10RedesignScreenshotTest",
        "com.liyifan.oneframe.ui.screenshots.Q11RedesignScreenshotTest",
        "com.liyifan.oneframe.ui.screenshots.Q12RedesignScreenshotTest",
        "com.liyifan.oneframe.ui.screenshots.Q14RedesignScreenshotTest",
        "com.liyifan.oneframe.ui.screenshots.Q15RedesignScreenshotTest",
        "com.liyifan.oneframe.ui.screenshots.Q17RedesignScreenshotTest",
        "com.liyifan.oneframe.ui.screenshots.Q18RedesignScreenshotTest",
        "com.liyifan.oneframe.ui.screenshots.Q20RedesignScreenshotTest",
    )
    tasks.withType<Test>().configureEach {
        filter {
            if (runsRoborazzi) {
                screenshotTests.forEach { includeTestsMatching(it) }
            } else {
                screenshotTests.forEach { excludeTestsMatching(it) }
            }
        }
    }
}

kover {
    reports {
        filters {
            excludes {
                androidGeneratedClasses()
                classes(
                    "*.*_Impl",
                    "*.*_Impl$*",
                    "*.*_Factory",
                    "*.*_Factory$*",
                    "*.*ComposableSingletons$*",
                    "*.*${'$'}WhenMappings",
                    "*.*_MembersInjector",
                )
            }
        }
    }
}

detekt {
    buildUponDefaultConfig = true
    config.setFrom(files("$rootDir/config/detekt/detekt.yml"))
    baseline = file("$rootDir/config/detekt/baseline.xml")
}

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties()
val hasReleaseKeystore = keystorePropertiesFile.exists()
if (hasReleaseKeystore) {
    FileInputStream(keystorePropertiesFile).use { keystoreProperties.load(it) }
}

android {
    namespace = "com.liyifan.oneframe"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.liyifan.oneframe"
        minSdk = 26
        targetSdk = 36
        versionCode = 306
        versionName = libs.versions.appVersionName.get()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        testInstrumentationRunnerArguments["clearPackageData"] = "true"
    }

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = if (hasReleaseKeystore) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
        // 仅供 :macrobenchmark 依赖的性能测试变体：沿用 release 的 R8 与资源精简，
        // 以 debug 签名保证本机与 CI 可安装，profileable 允许 Macrobenchmark 采集 trace。
        create("benchmark") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            isDebuggable = false
            isProfileable = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    testOptions {
        // 每个仪器测试用例使用独立进程，避免全局状态（单例、SharedPreferences、数据库）串扰。
        execution = "ANDROIDX_TEST_ORCHESTRATOR"
        unitTests {
            // Roborazzi + Robolectric 截图回归需要读取合并后的 Android 资源与清单。
            isIncludeAndroidResources = true
            all {
                it.systemProperties["robolectric.graphicsMode"] = "NATIVE"
                it.systemProperties["robolectric.pixelCopyRenderMode"] = "hardware"
                it.maxHeapSize = "2048m"
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

// Compose 编译器指标与稳定性报告输出到 app/build/reports/compose（被 .gitignore 的 build 目录忽略）。
composeCompiler {
    metricsDestination.set(layout.buildDirectory.dir("reports/compose"))
    reportsDestination.set(layout.buildDirectory.dir("reports/compose"))
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.documentfile)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigationevent.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.tv.material)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.window)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.exoplayer.hls)
    implementation(libs.androidx.media3.exoplayer.dash)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.profileinstaller)

    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.androidx.arch.core.testing)
    testImplementation(libs.androidx.test.core.ktx)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.uiautomator)
    androidTestUtil(libs.androidx.test.orchestrator)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
