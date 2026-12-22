package com.github.libretube.repo

import com.github.libretube.enums.SyncServerType

object UserDataRepositoryHelper {
    val syncServerType: SyncServerType
        get() = SyncServerType.PIPED

    @Deprecated("DO NOT use this directly, use the wrappers from PlaylistHelper and SubscriptionHelper instead!")
    val userDataRepository: UserDataRepository
        get() = PipedUserDataRepository()

    @Deprecated("DO NOT use this directly, use the wrappers from SubscriptionHelper instead!")
    val feedRepository: FeedRepository
        get() = PipedAccountFeedRepository()
}
