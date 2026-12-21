package com.remsynch.douyinemoji.data.preferences

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.remsynch.douyinemoji.domain.model.AnimatedOutputFormat
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppPreferencesTest {
    @Test
    fun defaultsAndUserChoicesPersist() {
        val base = InstrumentationRegistry.getInstrumentation().targetContext
        val prefs = base.getSharedPreferences("preferences-test", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val context = object : ContextWrapper(base) {
            override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences = prefs
        }
        try {
            val settings = AppPreferences(context)
            assertEquals(AnimatedOutputFormat.GIF, settings.animatedFormat.value)
            assertTrue(settings.gifCompression.value)
            assertEquals(900, settings.gifTargetKb.value)
            settings.setAnimatedFormat(AnimatedOutputFormat.MP4)
            settings.setGifCompression(false)
            settings.setGifTargetKb(500)
            val restored = AppPreferences(context)
            assertEquals(AnimatedOutputFormat.MP4, restored.animatedFormat.value)
            assertFalse(restored.gifCompression.value)
            assertEquals(500, restored.gifTargetKb.value)
        } finally { prefs.edit().clear().commit() }
    }
}
