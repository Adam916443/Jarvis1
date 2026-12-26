package app.shilex.android.local

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import app.shilex.android.notify.NotificationWatch

/** What is playing on the phone right now. Needs notification access (Android's rule for reading media sessions). */
object NowPlaying {
    data class Track(val title: String, val artist: String, val playing: Boolean, val art: android.graphics.Bitmap? = null)

    fun read(context: Context): Track? = runCatching {
        val manager = context.getSystemService(MediaSessionManager::class.java)
        val controller = manager.getActiveSessions(ComponentName(context, NotificationWatch::class.java)).firstOrNull() ?: return null
        val meta = controller.metadata
        val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        if (title.isBlank()) return null
        Track(
            title,
            meta?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty(),
            controller.playbackState?.state == PlaybackState.STATE_PLAYING,
            meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART),
        )
    }.getOrNull()
}
