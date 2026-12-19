/*
[INPUT]: 依赖 JUnit 4、Robolectric（AndroidJUnit4、@Config）、androidx.test.core.app.ApplicationProvider、android.content（Context、SharedPreferences）、kotlinx.coroutines（runBlocking、withTimeout、first）、java.io.File 与主源码 update（UpdateReadyPackageVerifier、UpdateDownloadSessionStore、UpdateDownloadSession、UpdateDownloadSessionState、UpdateManager、UpdateDownloadException、UpdateErrorKind）
[OUTPUT]: 导出 UpdateReadyPackageMigrationTest（旧版无标记就绪包经包校验后补写 VERIFIED 标记、已有有效标记仍重跑包校验、标记不一致拒绝且不迁移、包校验失败不写标记、非新版本/越界路径拒绝、UpdateManager 冷启动迁移保留就绪态与校验失败清理删除）
[POS]: test/update 的旧版就绪包标记迁移测试。锁定无「已校验」标记的合法旧就绪包现场校验通过后补标记而不是重下，信任边界仍为签名证书与包名/版本校验。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.update

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class UpdateReadyPackageMigrationTest {
    private lateinit var context: Context
    private lateinit var preferences: SharedPreferences
    private lateinit var updatesDirectory: File
    private val readyVersion = "99.0.0"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        preferences = context.getSharedPreferences(
            UpdateDownloadSessionKeys.PREFERENCES_NAME,
            Context.MODE_PRIVATE,
        )
        preferences.edit().clear().commit()
        updatesDirectory = File(context.filesDir, UpdateDownloader.UPDATES_DIRECTORY)
        updatesDirectory.deleteRecursively()
        updatesDirectory.mkdirs()
    }

    @After
    fun tearDown() {
        UpdateManager.releaseInstance()
        preferences.edit().clear().commit()
        updatesDirectory.deleteRecursively()
    }

    private fun readyApk(name: String = "update-$readyVersion.apk"): File = File(updatesDirectory, name).apply { writeBytes(ByteArray(12) { 3 }) }

    private fun verifiedMarker(file: File, versionName: String = readyVersion) = UpdateDownloadSession(
        versionName = versionName,
        apkUrl = "https://github.com/liyifan2004/oneframe-player/releases/download/v99.0.0/app-release.apk",
        expectedTotalBytes = file.length(),
        resumeValidator = "",
        requireUnmetered = true,
        state = UpdateDownloadSessionState.VERIFIED,
        verifiedLength = file.length(),
        verifiedLastModifiedMs = file.lastModified(),
    )

    @Test
    fun legacy_ready_without_marker_validates_package_then_writes_verified_marker() {
        val apkFile = readyApk()
        val store = UpdateDownloadSessionStore(preferences)
        var validationCalls = 0
        var savedCallbackSession: UpdateDownloadSession? = null
        val verifier = UpdateReadyPackageVerifier(
            context = context,
            sessionStore = store,
            apkValidator = { _, version ->
                validationCalls++
                assertEquals(readyVersion, version)
            },
            onSessionSaved = { session -> savedCallbackSession = session },
        )
        assertNull(verifier.verifyOrMigrate(updatesDirectory, apkFile, readyVersion))
        assertEquals(1, validationCalls)
        assertEquals(UpdateDownloadSessionState.VERIFIED, savedCallbackSession?.state)
        val marker = store.load() ?: throw AssertionError("迁移后必须写入 VERIFIED 标记")
        assertEquals(UpdateDownloadSessionState.VERIFIED, marker.state)
        assertEquals(readyVersion, marker.versionName)
        assertEquals(apkFile.length(), marker.verifiedLength)
        assertEquals(apkFile.lastModified(), marker.verifiedLastModifiedMs)
        assertTrue(apkFile.exists())
    }

    @Test
    fun valid_marker_is_not_rewritten_but_package_is_still_revalidated() {
        val apkFile = readyApk()
        val store = UpdateDownloadSessionStore(preferences)
        val original = verifiedMarker(apkFile)
        assertTrue(store.save(original))
        var validationCalls = 0
        val verifier = UpdateReadyPackageVerifier(
            context = context,
            sessionStore = store,
            apkValidator = { _, _ -> validationCalls++ },
        )
        assertNull(verifier.verifyOrMigrate(updatesDirectory, apkFile, readyVersion))
        assertEquals(1, validationCalls)
        assertEquals(original, store.load())
    }

    @Test
    fun tampered_verified_marker_is_rejected_without_migration_or_package_validation() {
        val apkFile = readyApk()
        val store = UpdateDownloadSessionStore(preferences)
        assertTrue(store.save(verifiedMarker(apkFile).copy(verifiedLength = apkFile.length() + 1)))
        var validationCalls = 0
        val verifier = UpdateReadyPackageVerifier(
            context = context,
            sessionStore = store,
            apkValidator = { _, _ -> validationCalls++ },
        )
        val error = verifier.verifyOrMigrate(updatesDirectory, apkFile, readyVersion)
        assertEquals(UpdateErrorKind.DOWNLOAD_APK_EMPTY, error?.kind)
        assertEquals(0, validationCalls)
    }

    @Test
    fun legacy_package_validation_failure_reports_error_and_writes_no_marker() {
        val apkFile = readyApk()
        val store = UpdateDownloadSessionStore(preferences)
        val verifier = UpdateReadyPackageVerifier(
            context = context,
            sessionStore = store,
            apkValidator = { _, _ ->
                throw UpdateDownloadException(UpdateErrorKind.SIGNATURE_MISMATCH, "签名不一致")
            },
        )
        val error = verifier.verifyOrMigrate(updatesDirectory, apkFile, readyVersion)
        assertEquals(UpdateErrorKind.SIGNATURE_MISMATCH, error?.kind)
        assertNull(store.load())
    }

    @Test
    fun not_newer_version_or_outside_path_is_rejected_without_validation() {
        val apkFile = readyApk()
        val outside = File(context.filesDir, "outside.apk").apply { writeBytes(ByteArray(12)) }
        val store = UpdateDownloadSessionStore(preferences)
        var validationCalls = 0
        val verifier = UpdateReadyPackageVerifier(
            context = context,
            sessionStore = store,
            apkValidator = { _, _ -> validationCalls++ },
        )
        val oldVersionError = verifier.verifyOrMigrate(updatesDirectory, apkFile, "0.0.1")
        assertEquals(UpdateErrorKind.DOWNLOAD_APK_EMPTY, oldVersionError?.kind)
        val outsideError = verifier.verifyOrMigrate(updatesDirectory, outside, readyVersion)
        assertEquals(UpdateErrorKind.DOWNLOAD_APK_EMPTY, outsideError?.kind)
        assertEquals(0, validationCalls)
        assertNull(store.load())
        outside.delete()
    }

    @Test
    fun manager_load_initial_state_migrates_legacy_ready_package_without_redownload() = runBlocking {
        val apkFile = readyApk()
        preferences.edit()
            .putString("ready_version", readyVersion)
            .putString("ready_apk_path", apkFile.absolutePath)
            .commit()
        val store = UpdateDownloadSessionStore(preferences)
        val verifier = UpdateReadyPackageVerifier(
            context = context,
            sessionStore = store,
            apkValidator = { _, _ -> },
        )
        val source = CountingReleaseSource()
        val manager = UpdateManager(
            context,
            releaseSource = source,
            readyPackageVerifierOverride = verifier,
        )
        try {
            val state = withTimeout(5_000L) {
                manager.state.first { it.readyVersionName == readyVersion }
            }
            assertEquals(apkFile.absolutePath, state.readyApkPath)
            assertTrue(apkFile.exists())
            assertEquals(UpdateDownloadSessionState.VERIFIED, store.load()?.state)
            assertEquals(0, source.calls)
        } finally {
            manager.release()
        }
    }

    @Test
    fun manager_load_initial_state_deletes_legacy_ready_package_when_validation_fails() = runBlocking {
        val apkFile = readyApk()
        preferences.edit()
            .putString("ready_version", readyVersion)
            .putString("ready_apk_path", apkFile.absolutePath)
            .commit()
        val store = UpdateDownloadSessionStore(preferences)
        val verifier = UpdateReadyPackageVerifier(
            context = context,
            sessionStore = store,
            apkValidator = { _, _ ->
                throw UpdateDownloadException(UpdateErrorKind.SIGNATURE_MISMATCH, "签名不一致")
            },
        )
        val manager = UpdateManager(
            context,
            releaseSource = CountingReleaseSource(),
            readyPackageVerifierOverride = verifier,
        )
        try {
            manager.downloadForegroundSpec()
            assertNull(manager.state.value.readyVersionName)
            assertFalse("校验失败的旧就绪包必须删除", apkFile.exists())
            assertNull(store.load())
            assertNull(preferences.getString("ready_version", null))
            assertFalse(preferences.getBoolean("pending_install", false))
        } finally {
            manager.release()
        }
    }
}
