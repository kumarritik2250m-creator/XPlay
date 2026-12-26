package com.xplay.media

import android.app.Application
import com.xplay.media.data.db.XPlayDatabase
import com.xplay.media.data.mediastore.MediaStoreScanner
import com.xplay.media.data.repository.MediaRepository

class XPlayApp : Application() {

    val database: XPlayDatabase by lazy { XPlayDatabase.getInstance(this) }
    val mediaStoreScanner: MediaStoreScanner by lazy { MediaStoreScanner(this) }
    val mediaRepository: MediaRepository by lazy {
        MediaRepository(
            appContext = this,
            database = database,
            scanner = mediaStoreScanner,
        )
    }
}
