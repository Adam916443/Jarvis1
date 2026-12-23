package app.shilex.android.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.shilex.android.data.Settings as AppSettings

/** Screen mode (landscape TV / monitor layout) on or off. Compose state, saved in Settings. */
object ScreenMode {
    var on by mutableStateOf(false)
        private set
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        on = AppSettings(context.applicationContext).screenMode
    }

    fun set(context: Context, value: Boolean) {
        loaded = true
        AppSettings(context.applicationContext).screenMode = value
        on = value
    }
}
