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

    val animatedFormat: StateFlow<AnimatedOutputFormat> = _animatedFormat.asStateFlow()

    fun setAnimatedFormat(format: AnimatedOutputFormat) {
        preferences.edit().putString(KEY_ANIMATED_FORMAT, format.name).apply()
        _animatedFormat.value = format
    }

    private fun readAnimatedFormat(): AnimatedOutputFormat {
        val stored = preferences.getString(KEY_ANIMATED_FORMAT, AnimatedOutputFormat.MP4.name)
        return runCatching { AnimatedOutputFormat.valueOf(stored ?: AnimatedOutputFormat.MP4.name) }
            .getOrDefault(AnimatedOutputFormat.MP4)
    }

    private companion object {
        const val PREFERENCES_NAME = "settings"
        const val KEY_ANIMATED_FORMAT = "animated_format"
    }
}
