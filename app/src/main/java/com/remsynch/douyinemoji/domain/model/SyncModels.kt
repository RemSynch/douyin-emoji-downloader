package com.remsynch.douyinemoji.domain.model

/** Normalized sticker returned by the Douyin favorites endpoint. */
data class RemoteSticker(
    val id: String,
    val url: String,
    val animated: Boolean,
)

sealed interface SyncStage {
    data object Fetching : SyncStage

    data class Downloading(
        val done: Int,
        val total: Int,
    ) : SyncStage
}

data class DownloadFailure(
    val id: String,
    val url: String,
    val reason: String,
)

data class SyncOutcome(
    val stickers: List<Sticker>,
    val failures: List<DownloadFailure>,
    val remoteCount: Int,
)

data class ExportFailure(
    val id: String,
    val reason: String,
)

data class ExportOutcome(
    val succeeded: Int,
    val failures: List<ExportFailure>,
)
