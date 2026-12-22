package com.github.libretube.ui.dialogs

import android.app.Dialog
import android.content.DialogInterface
import android.os.Bundle
import androidx.core.os.bundleOf
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.setFragmentResult
import androidx.lifecycle.lifecycleScope
import androidx.room.withTransaction
import com.github.libretube.R
import com.github.libretube.constants.IntentData
import com.github.libretube.db.DatabaseHolder.Database
import com.github.libretube.helpers.DownloadHelper
import com.github.libretube.helpers.DownloadProgressTracker
import com.github.libretube.helpers.DownloadQueuePolicy
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A single saved representation. Replacement explicitly removes it before quality selection. */
class ManageDownloadDialog : DialogFragment() {
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val videoId = requireArguments().getString(IntentData.videoId)!!
        val title = requireArguments().getString(IntentData.videoTitle)
        val result = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.manage_download)
            .setMessage(title)
            .setPositiveButton(R.string.replace_download, null)
            .setNeutralButton(R.string.delete, null)
            .setNegativeButton(R.string.cancel, null)
            .create()
        result.setOnShowListener {
            val replace = result.getButton(DialogInterface.BUTTON_POSITIVE)
            val delete = result.getButton(DialogInterface.BUTTON_NEUTRAL)
            replace.isEnabled = false
            delete.isEnabled = false
            lifecycleScope.launch {
                val saved = withContext(Dispatchers.IO) { Database.downloadDao().findById(videoId) }
                val details = saved?.let { DownloadHelper.extractDownloadInfoText(requireContext(), it) }.orEmpty()
                result.setMessage((listOfNotNull(title) + details).joinToString("\n"))
                replace.isEnabled = true
                delete.isEnabled = saved != null
            }
            fun confirm(replaceDownload: Boolean) {
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle(if (replaceDownload) R.string.replace_download else R.string.delete)
                    .setMessage(if (replaceDownload) R.string.replace_download_message else R.string.delete_download_confirm)
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.okay) { _, _ ->
                        replace.isEnabled = false
                        delete.isEnabled = false
                        setFragmentResult(PAUSE_FOR_DELETE, bundleOf(IntentData.videoId to videoId))
                        lifecycleScope.launch {
                            try {
                                withContext(Dispatchers.IO) {
                                    Database.withTransaction {
                                        check(DownloadProgressTracker.downloads.value[videoId] == null)
                                        check(Database.downloadQueueDao().get(videoId)?.let {
                                            DownloadQueuePolicy.active(it.state)
                                        } != true)
                                        Database.downloadDao().findById(videoId)?.let {
                                            DownloadHelper.deleteDownloadIncludingFiles(it)
                                        }
                                        Database.downloadQueueDao().forgetTerminal(videoId)
                                    }
                                }
                                val manager = parentFragmentManager
                                dismiss()
                                if (replaceDownload) DownloadHelper.showInternalDownloadDialog(manager, videoId, title)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                result.setMessage(getString(R.string.download_manage_failed))
                                replace.isEnabled = true
                                delete.isEnabled = true
                            }
                        }
                    }.show()
            }
            replace.setOnClickListener { confirm(true) }
            delete.setOnClickListener { confirm(false) }
        }
        return result
    }

    companion object {
        const val PAUSE_FOR_DELETE = "pause_download_for_delete"
    }
}
