package com.kotlinjsonui.core

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/**
 * Android's reduce motion: Settings › Accessibility › Remove animations, which sets the animator duration scale to
 * 0 (Settings.Global.ANIMATOR_DURATION_SCALE == 0). Read once and then kept by a ContentObserver; the image
 * loading renderers (KjuiLoadingClock) and the press animation (JsonUIPress) share it.
 */
internal object KjuiReduceMotion {
    private val handler = Handler(Looper.getMainLooper())
    @Volatile private var value: Boolean? = null
    private val listeners = mutableSetOf<() -> Unit>()

    fun get(context: Context): Boolean {
        value?.let { return it }
        val app = context.applicationContext
        val read = { Settings.Global.getFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
        app.contentResolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false,
            object : ContentObserver(handler) {
                override fun onChange(selfChange: Boolean) {
                    value = read()
                    listeners.toList().forEach { it() }
                }
            }
        )
        return read().also { value = it }
    }

    fun onChange(listener: () -> Unit): () -> Unit {
        listeners.add(listener)
        return { listeners.remove(listener) }
    }
}

/**
 * Overrides reduce motion below it: true or false in place of the device setting, null (the default) for the
 * device setting. For previews and tests.
 */
val LocalKjuiReduceMotion = compositionLocalOf<Boolean?> { null }

/** Whether reduce motion is on, following the setting while composed. */
@Composable
fun rememberKjuiReduceMotion(): Boolean {
    LocalKjuiReduceMotion.current?.let { return it }
    val context = LocalContext.current
    var on by remember { mutableStateOf(KjuiReduceMotion.get(context)) }
    DisposableEffect(context) {
        val stop = KjuiReduceMotion.onChange { on = KjuiReduceMotion.get(context) }
        onDispose { stop() }
    }
    return on
}
