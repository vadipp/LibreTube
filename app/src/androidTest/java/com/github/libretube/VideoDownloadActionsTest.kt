package com.github.libretube

import android.content.Intent
import androidx.appcompat.app.AlertDialog
import com.github.libretube.ui.dialogs.ManageDownloadDialog
import android.view.View
import android.widget.FrameLayout
import androidx.core.os.bundleOf
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.github.libretube.api.obj.StreamItem
import com.github.libretube.constants.IntentData
import com.github.libretube.constants.PreferenceKeys
import com.github.libretube.db.DatabaseHolder.Database
import com.github.libretube.db.obj.Download
import com.github.libretube.db.obj.DownloadItem
import com.github.libretube.db.obj.QueuedDownload
import com.github.libretube.enums.FileType
import com.github.libretube.helpers.DownloadQueue
import com.github.libretube.helpers.DownloadProgressTracker
import com.github.libretube.helpers.DownloadedVideos
import com.github.libretube.helpers.PreferenceHelper
import com.github.libretube.ui.activities.SettingsActivity
import com.github.libretube.ui.adapters.BottomSheetAdapter
import com.github.libretube.ui.dialogs.DownloadDialog
import com.github.libretube.ui.sheets.VideoOptionsBottomSheet
import com.github.libretube.ui.views.DownloadBadgeView
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.nio.file.Files

@RunWith(AndroidJUnit4::class)
class VideoDownloadActionsTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val videoId = "action-test"

    private fun launch() = ActivityScenario.launch<SettingsActivity>(Intent(context, SettingsActivity::class.java))

    private fun clickOption(scenario: ActivityScenario<SettingsActivity>, label: Int) {
        var index = -1
        scenario.onActivity { activity ->
            val sheet = activity.supportFragmentManager.fragments.filterIsInstance<VideoOptionsBottomSheet>().single()
            val recycler = sheet.requireView().findViewById<RecyclerView>(R.id.options_recycler)
            index = (recycler.adapter as BottomSheetAdapter).currentList.indexOfFirst {
                it.title.getText(activity) == activity.getString(label)
            }
            assertTrue(index >= 0)
            recycler.scrollToPosition(index)
        }
        instrumentation.waitForIdleSync()
        scenario.onActivity { activity ->
            val sheet = activity.supportFragmentManager.fragments.filterIsInstance<VideoOptionsBottomSheet>().single()
            sheet.requireView().findViewById<RecyclerView>(R.id.options_recycler)
                .findViewHolderForAdapterPosition(index)!!.itemView.performClick()
        }
        instrumentation.waitForIdleSync()
    }

    private fun showOptions(scenario: ActivityScenario<SettingsActivity>) {
        scenario.onActivity { activity ->
            VideoOptionsBottomSheet().apply {
                arguments = bundleOf(IntentData.streamItem to StreamItem(url = videoId, title = "Download fixture", duration = 60))
            }.showNow(activity.supportFragmentManager, "video-options-test")
        }
        instrumentation.waitForIdleSync()
    }

    @Test fun downloadOpensInternalDialogEvenWithExternalProviderSelected(): Unit = runBlocking {
        DownloadQueue.executionMutex.lock()
        val old = PreferenceHelper.getString(PreferenceKeys.EXTERNAL_DOWNLOAD_PROVIDER, "")
        // An existing queue prevents automatic extraction while we inspect the dialog.
        Database.downloadQueueDao().put(QueuedDownload(videoId, "Fixture", "test", 1280, 720, 1))
        try {
            PreferenceHelper.putString(PreferenceKeys.EXTERNAL_DOWNLOAD_PROVIDER, "invalid.external.downloader")
            launch().use { scenario ->
                showOptions(scenario)
                clickOption(scenario, R.string.download)
                scenario.onActivity { activity ->
                    activity.supportFragmentManager.executePendingTransactions()
                    val dialog = activity.supportFragmentManager.fragments.filterIsInstance<DownloadDialog>().single()
                    assertTrue(dialog.requireDialog().isShowing)
                    assertEquals(videoId, dialog.requireArguments().getString(IntentData.videoId))
                    assertEquals("Download fixture", dialog.requireArguments().getString(IntentData.videoTitle))
                }
            }
        } finally {
            PreferenceHelper.putString(PreferenceKeys.EXTERNAL_DOWNLOAD_PROVIDER, old)
            Database.downloadQueueDao().requestCancel(videoId)
            Database.downloadQueueDao().cancelled(videoId)
            Database.downloadQueueDao().forgetTerminal(videoId)
            DownloadQueue.executionMutex.unlock()
        }
    }

    @Test fun queueShortcutPersistsDefaultsWithoutOpeningDialog(): Unit = runBlocking {
        // Hold the worker so the test inspects the actual queued row without any extraction.
        DownloadQueue.executionMutex.lock()
        try {
            launch().use { scenario ->
                showOptions(scenario)
                clickOption(scenario, R.string.queue_download)
                val entry = withTimeout(5000) {
                    while (Database.downloadQueueDao().get(videoId) == null) delay(20)
                    Database.downloadQueueDao().get(videoId)!!
                }
                assertEquals("QUEUED", entry.state)
                assertEquals("Download fixture", entry.title)
                assertEquals(DownloadQueue.source(), entry.source)
                assertTrue(entry.screenWidth > 0 && entry.screenHeight > 0)
                assertNull(entry.selection)
                instrumentation.waitForIdleSync()
                scenario.onActivity { activity ->
                    activity.supportFragmentManager.executePendingTransactions()
                    assertTrue(activity.supportFragmentManager.fragments.none { it is DownloadDialog })
                }
            }
        } finally {
            Database.downloadQueueDao().requestCancel(videoId)
            Database.downloadQueueDao().cancelled(videoId)
            Database.downloadQueueDao().forgetTerminal(videoId)
            DownloadQueue.executionMutex.unlock()
        }
    }

    @Test fun replacementConfirmsDeletionAndOpensQualityChooser(): Unit = exerciseSavedDownload(true)

    @Test fun deleteRemovesSavedCopyWithoutOpeningQualityChooser(): Unit = exerciseSavedDownload(false)

    private fun exerciseSavedDownload(replace: Boolean): Unit = runBlocking {
        DownloadQueue.executionMutex.lock()
        val id = "replace-test"
        val file = Files.createTempFile(context.cacheDir.toPath(), "replace", ".bin")
        Files.write(file, byteArrayOf(1, 2, 3))
        val saved = Download(id, title = "Replacement fixture")
        Database.downloadDao().insertDownload(saved)
        Database.downloadDao().insertDownloadItem(DownloadItem(type = FileType.VIDEO, videoId = id,
            fileName = file.fileName.toString(), path = file, quality = "360p", downloadSize = 3))
        Database.downloadQueueDao().put(QueuedDownload(id, "Fixture", "test", 1280, 720, 1, state = "COMPLETE"))
        // Keep the chooser local: this unresolved row makes format extraction opt-in.
        Database.downloadQueueDao().put(QueuedDownload("options-gate", "Fixture", "test", 1280, 720, 1))
        try {
            launch().use { scenario ->
                scenario.onActivity { activity ->
                    ManageDownloadDialog().apply {
                        arguments = bundleOf(IntentData.videoId to id, IntentData.videoTitle to saved.title)
                    }.showNow(activity.supportFragmentManager, "manage-test")
                }
                withTimeout(5000) {
                    var enabled = false
                    while (!enabled) {
                        scenario.onActivity { activity ->
                            val manage = activity.supportFragmentManager.fragments.filterIsInstance<ManageDownloadDialog>().single()
                            enabled = (manage.requireDialog() as AlertDialog).getButton(AlertDialog.BUTTON_POSITIVE).isEnabled
                        }
                        if (!enabled) delay(20)
                    }
                }
                if (replace) {
                    instrumentation.waitForIdleSync()
                    instrumentation.uiAutomation.takeScreenshot()?.let { screenshot ->
                        java.io.File(context.filesDir, "manage-download.png").outputStream().use {
                            screenshot.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                        }
                        screenshot.recycle()
                    }
                }
                scenario.onActivity { activity ->
                    val manage = activity.supportFragmentManager.fragments.filterIsInstance<ManageDownloadDialog>().single()
                    (manage.requireDialog() as AlertDialog).getButton(if (replace) AlertDialog.BUTTON_POSITIVE else AlertDialog.BUTTON_NEUTRAL).performClick()
                }
                instrumentation.waitForIdleSync()
                assertTrue(Files.exists(file))
                androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText(R.string.okay))
                    .inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog())
                    .perform(androidx.test.espresso.action.ViewActions.click())
                withTimeout(5000) {
                    while (Database.downloadDao().findById(id) != null) delay(20)
                    while (Database.downloadQueueDao().get(id) != null) delay(20)
                }
                assertFalse(Files.exists(file))
                instrumentation.waitForIdleSync()
                scenario.onActivity { activity ->
                    activity.supportFragmentManager.executePendingTransactions()
                    val choosers = activity.supportFragmentManager.fragments.filterIsInstance<DownloadDialog>()
                    if (replace) {
                        val chooser = choosers.single()
                        assertEquals(id, chooser.requireArguments().getString(IntentData.videoId))
                        assertTrue(chooser.requireDialog().isShowing)
                    } else assertTrue(choosers.isEmpty())
                }
            }
        } finally {
            Database.downloadDao().deleteDownload(saved)
            Database.downloadQueueDao().forgetTerminal(id)
            Database.downloadQueueDao().requestCancel("options-gate")
            Database.downloadQueueDao().cancelled("options-gate")
            Database.downloadQueueDao().forgetTerminal("options-gate")
            Files.deleteIfExists(file)
            DownloadQueue.executionMutex.unlock()
        }
    }

    @Test fun badgeTracksCompletionDeletionAndRecycledRows(): Unit = runBlocking {
        val file = Files.createTempFile(context.cacheDir.toPath(), "badge", ".bin")
        val saved = Download("badge-test", title = "Saved fixture")
        try {
            Database.downloadDao().insertDownload(saved)
            val item = DownloadItem(type = FileType.VIDEO, videoId = saved.videoId,
                fileName = file.fileName.toString(), path = file, downloadSize = 3)
            item.id = Database.downloadDao().insertDownloadItem(item).toInt()
            launch().use { scenario ->
                lateinit var badge: DownloadBadgeView
                scenario.onActivity { activity ->
                    badge = DownloadBadgeView(activity).apply { videoId = saved.videoId }
                    activity.addContentView(badge, FrameLayout.LayoutParams(32, 32))
                }
                withTimeout(5000) { DownloadedVideos.states.first { it[saved.videoId] == DownloadedVideos.State.PENDING } }
                instrumentation.waitForIdleSync()
                scenario.onActivity {
                    assertEquals(View.VISIBLE, badge.visibility)
                    assertEquals(context.getString(R.string.download_pending_status), badge.contentDescription)
                }
                Files.write(file, byteArrayOf(1, 2, 3))
                Database.downloadDao().updateDownloadItem(item)
                withTimeout(5000) { DownloadedVideos.states.first { it[saved.videoId] == DownloadedVideos.State.COMPLETE } }
                instrumentation.waitForIdleSync()
                scenario.onActivity {
                    assertEquals(View.VISIBLE, badge.visibility)
                    assertEquals(context.getString(R.string.downloaded_status), badge.contentDescription)
                    badge.videoId = "not-saved"
                    assertEquals(View.GONE, badge.visibility)
                    badge.videoId = saved.videoId
                    assertEquals(View.VISIBLE, badge.visibility)
                }
                Database.downloadDao().deleteDownload(saved)
                withTimeout(5000) { DownloadedVideos.states.first { saved.videoId !in it } }
                instrumentation.waitForIdleSync()
                scenario.onActivity { assertEquals(View.GONE, badge.visibility) }

                // An unresolved queue entry has no download/media row yet.
                Database.downloadQueueDao().put(QueuedDownload(saved.videoId, "Queued fixture", "test", 1280, 720, 1))
                withTimeout(5000) { DownloadedVideos.states.first { it[saved.videoId] == DownloadedVideos.State.PENDING } }
                instrumentation.waitForIdleSync()
                scenario.onActivity {
                    assertEquals(View.VISIBLE, badge.visibility)
                    assertEquals(context.getString(R.string.download_pending_status), badge.contentDescription)
                }
                Database.downloadQueueDao().requestCancel(saved.videoId)
                Database.downloadQueueDao().cancelled(saved.videoId)
                Database.downloadQueueDao().forgetTerminal(saved.videoId)
                withTimeout(5000) { DownloadedVideos.states.first { saved.videoId !in it } }

                // Manual downloads also show pending before their first database insert.
                DownloadProgressTracker.preparing(saved.videoId)
                withTimeout(5000) { DownloadedVideos.states.first { it[saved.videoId] == DownloadedVideos.State.PENDING } }
                instrumentation.waitForIdleSync()
                scenario.onActivity {
                    assertEquals(context.getString(R.string.download_pending_status), badge.contentDescription)
                }
                DownloadProgressTracker.remove(saved.videoId)
                withTimeout(5000) { DownloadedVideos.states.first { saved.videoId !in it } }
                instrumentation.waitForIdleSync()
                scenario.onActivity { assertEquals(View.GONE, badge.visibility) }
            }
        } finally {
            DownloadProgressTracker.remove(saved.videoId)
            Database.downloadQueueDao().requestCancel(saved.videoId)
            Database.downloadQueueDao().cancelled(saved.videoId)
            Database.downloadQueueDao().forgetTerminal(saved.videoId)
            Database.downloadDao().deleteDownload(saved)
            Files.deleteIfExists(file)
        }
    }
}
