package com.remsynch.douyinemoji

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import com.remsynch.douyinemoji.di.AppContainer
import com.remsynch.douyinemoji.ui.AppViewModel
import com.remsynch.douyinemoji.ui.DouyinEmojiApp
import com.remsynch.douyinemoji.ui.theme.DouyinEmojiTheme

class MainActivity : ComponentActivity() {
    private lateinit var container: AppContainer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        container = AppContainer(this)
        val viewModel = ViewModelProvider(
            this,
            AppViewModel.factory(container),
        )[AppViewModel::class.java]
        setContent {
            DouyinEmojiTheme {
                DouyinEmojiApp(
                    viewModel = viewModel,
                    webSession = container.webSession,
                )
            }
        }
    }

    override fun onDestroy() {
        if (isFinishing) container.destroy()
        super.onDestroy()
    }
}
