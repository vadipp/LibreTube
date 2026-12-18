package com.github.libretube.helpers

import com.github.libretube.db.DatabaseHolder
import com.github.libretube.enums.FileType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Shared local status for every visible badge; no per-row queries or network calls. */
object DownloadedVideos {
    enum class State { COMPLETE, PENDING }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val states by lazy {
        val mediaStates = DatabaseHolder.Database.downloadDao().observeDownloadItems()
            .map { items ->
                items.filter { it.type != FileType.SUBTITLE }.groupBy { it.videoId }
                    .mapValues { (_, media) ->
                        if (media.all { it.isFinished }) State.COMPLETE else State.PENDING
                    }
            }
        val queuedIds = DatabaseHolder.Database.downloadQueueDao().observe()
            .map { entries -> entries.filter { it.state !in setOf("COMPLETE", "CANCELLED") }
                .map { it.videoId }.toSet() }
            .distinctUntilChanged()
        // Only membership changes matter, not each chunk's byte counter.
        val activeIds = DownloadProgressTracker.downloads.map { it.keys }.distinctUntilChanged()
        combine(mediaStates, queuedIds, activeIds) { media, queued, active ->
            media + (queued + active).associateWith { State.PENDING }
        }
            .flowOn(Dispatchers.IO)
            .stateIn(scope, SharingStarted.WhileSubscribed(0, 0), emptyMap())
    }
}
