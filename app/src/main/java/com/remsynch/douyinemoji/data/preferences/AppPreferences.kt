package com.remsynch.douyinemoji.data.preferences

import android.content.Context
import com.remsynch.douyinemoji.domain.model.AnimatedOutputFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AppPreferences(
    context: Context,
) {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    private val _animatedFormat = MutableStateFlow(readAnimatedFormat())
    private val _gifCompression = MutableStateFlow(preferences.getBoolean("gif_compression", true))
    private val _gifTargetKb = MutableStateFlow(preferences.getInt("gif_target_kb", 900).coerceIn(50, 10000))

    val animatedFormat: StateFlow<AnimatedOutputFormat> = _animatedFormat.asStateFlow()
    val gifCompression = _gifCompression.asStateFlow()
    val gifTargetKb = _gifTargetKb.asStateFlow()

    fun setGifCompression(enabled: Boolean) {
        preferences.edit().putBoolean("gif_compression", enabled).apply()
        _gifCompression.value = enabled
    }

    fun setGifTargetKb(kb: Int) {
        require(kb in 50..10000)
        preferences.edit().putInt("gif_target_kb", kb).apply()
        _gifTargetKb.value = kb
    }

    fun setAnimatedFormat(format: AnimatedOutputFormat) {
        preferences.edit().putString(KEY_ANIMATED_FORMAT, format.name).apply()
        _animatedFormat.value = format
    }

    private fun readAnimatedFormat(): AnimatedOutputFormat {
        val stored = preferences.getString(KEY_ANIMATED_FORMAT, AnimatedOutputFormat.GIF.name)
        return runCatching { AnimatedOutputFormat.valueOf(stored ?: AnimatedOutputFormat.GIF.name) }
            .getOrDefault(AnimatedOutputFormat.GIF)
    }

    private companion object {
        const val PREFERENCES_NAME = "settings"
        const val KEY_ANIMATED_FORMAT = "animated_format"
    }
}
