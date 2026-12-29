package com.hydrafit.app

import java.io.File
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Guards the notification-language fix. A receiver-started process has no `MainActivity` to wrap its
 * context, so the application must apply the saved language to the process before notification text
 * is resolved, and the schedulers must resolve that text through Compose resources (which follow the
 * process locale) rather than Android context resources (which keep the device locale).
 */
class NotificationLanguageTest {

    private val root = generateSequence(File("").absoluteFile) { it.parentFile }
        .first { File(it, "settings.gradle.kts").exists() }

    private fun read(path: String): String = File(root, path).readText()

    @Test
    fun theApplicationAppliesTheSavedLanguageBeforeNotificationsCanReadText() {
        val source =
            read("androidApp/src/main/kotlin/com/hydrafit/app/HydraFitApplication.kt")
        val wrap = source.indexOf("AppLanguageSupport.wrap(this)")
        val init = source.indexOf("initKoin(this")

        assertTrue(wrap >= 0, "the application must apply the saved app language")
        assertTrue(init > wrap, "the saved language must be applied before Koin starts")
    }

    @Test
    fun receiverStartedNotificationSchedulersUseTheProcessLanguage() {
        val schedulers = listOf(
            "feature/logger/src/androidMain/kotlin/com/hydrafit/app/feature/logger/" +
                "AndroidRestAlertScheduler.kt",
            "feature/routines/src/androidMain/kotlin/com/hydrafit/app/feature/routines/" +
                "AndroidWorkoutReminderScheduler.kt"
        )

        schedulers.forEach { path ->
            val source = read(path)
            assertTrue(
                source.contains("import org.jetbrains.compose.resources.getString"),
                "$path must resolve notification text through Compose resources"
            )
            assertTrue(
                source.contains("getString(Res.string."),
                "$path must read its notification text through Compose resources"
            )
            assertFalse(
                source.contains("context.getString(Res.string."),
                "$path must not resolve notification text through Android context resources"
            )
        }
    }
}
