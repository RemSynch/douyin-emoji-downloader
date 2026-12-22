package com.remsynch.douyinemoji.domain.model

/** Normalized sticker returned by the Douyin favorites endpoint. */
data class RemoteSticker(
    val id: String,
    val url: String,
    val animated: Boolean,
    val contentHash: String? = null,
)

sealed interface SyncStage {
    data class Fetching(val page: Int = 1, val full: Boolean = false) : SyncStage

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
    val full: Boolean,
    val added: Int,
    val refreshed: Int,
    val pages: Int,
)

data class ExportFailure(
    val id: String,
    val reason: String,
)

data class ExportItemProgress(
    val index: Int,
    val id: String,
    val sourceBytes: Long,
    val stage: String,
    val startedAtMs: Long,
)

data class ExportProgress(
    val done: Int,
    val total: Int,
    val succeeded: Int,
    val failed: Int,
    val startedAtMs: Long,
    val active: List<ExportItemProgress>,
)

data class ExportOutcome(
    val succeeded: Int,
    val failures: List<ExportFailure>,
    val oversizedCount: Int = 0,
    val largestOversizedBytes: Long = 0,
    val logFailures: Int = 0,
)
