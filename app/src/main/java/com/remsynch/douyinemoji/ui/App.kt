package com.remsynch.douyinemoji.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.remsynch.douyinemoji.R
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.ImageLoader
import coil.decode.GifDecoder
import coil.request.ImageRequest
import com.remsynch.douyinemoji.data.web.DouyinWebSession
import com.remsynch.douyinemoji.ui.home.HomeScreen
import com.remsynch.douyinemoji.ui.home.SyncLogScreen
import com.remsynch.douyinemoji.ui.login.LoginOverlay

@Composable
fun DouyinEmojiApp(
    viewModel: AppViewModel,
    webSession: DouyinWebSession,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showLog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val imageLoader = remember(context) {
        ImageLoader.Builder(context)
            .components { add(GifDecoder.Factory()) }
            .crossfade(true)
            .build()
    }

    LaunchedEffect(Unit) {
        viewModel.start()
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val webVisible = state.showWeb
    BackHandler(enabled = webVisible) {
        if (webSession.webCanGoBack()) {
            webSession.webGoBack()
        } else {
            activity?.finish()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Kept attached for the whole Activity lifetime so hidden signed API
        // calls keep working; only its size/visibility changes.
        AndroidView(
            factory = { webSession.webView },
            modifier = if (webVisible) Modifier.fillMaxSize() else Modifier.size(1.dp),
            update = { webView ->
                webView.visibility = if (webVisible) View.VISIBLE else View.INVISIBLE
            },
        )

        when {
            state.showWeb -> LoginOverlay(
                loginBusy = state.loginBusy,
                onCheck = viewModel::checkLoginNow,
                onReload = viewModel::reloadWeb,
                onBack = {
                    if (webSession.webCanGoBack()) webSession.webGoBack() else activity?.finish()
                },
            )

            state.session == SessionState.Preparing -> PreparingScreen()

            showLog -> SyncLogScreen(state.stickers, viewModel.exportLog, imageLoader) { showLog = false }

            else -> HomeScreen(
                state = state,
                onSync = { viewModel.sync() },
                onFullSync = { viewModel.closeSettings(); viewModel.sync(forceFull = true) },
                onOpenSettings = viewModel::openSettings,
                onOpenLog = { showLog = true },
                onCloseSettings = viewModel::closeSettings,
                onFilterChange = viewModel::setFilter,
                onToggleSelection = viewModel::toggleSelection,
                onSetSelection = viewModel::setSelection,
                onToggleSelectAll = viewModel::toggleSelectAllVisible,
                onExport = viewModel::exportSelected,
                onClearLocal = viewModel::clearLocalData,
                onSwitchAccount = viewModel::switchAccount,
                onAnimatedFormatChange = viewModel::setAnimatedFormat,
                onGifCompressionChange = viewModel::setGifCompression,
                onGifTargetChange = viewModel::setGifTargetKb,
                imageModel = { sticker ->
                    ImageRequest.Builder(context)
                        .data(java.io.File(sticker.localPath))
                        .crossfade(true)
                        .build()
                },
                imageLoader = imageLoader,
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    bottom = if (state.showWeb) 132.dp else 96.dp,
                ),
        )
    }
}

@Composable
private fun PreparingScreen() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Image(
                painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                modifier = Modifier.size(88.dp).background(
                    androidx.compose.ui.res.colorResource(R.color.ic_launcher_background), RoundedCornerShape(26.dp)),
            )
            Spacer(Modifier.height(22.dp))
            Text(
                stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(28.dp))
            LinearProgressIndicator(modifier = Modifier.width(144.dp).height(4.dp))
            Spacer(Modifier.height(14.dp))
            Text(
                "正在连接抖音，检查登录状态",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
