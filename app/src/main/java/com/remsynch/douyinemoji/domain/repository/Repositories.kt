package com.remsynch.douyinemoji.domain.repository

import com.remsynch.douyinemoji.domain.model.ExportOutcome
import com.remsynch.douyinemoji.domain.model.ExportProgress
import com.remsynch.douyinemoji.domain.model.Sticker
import com.remsynch.douyinemoji.domain.model.SyncOutcome
import com.remsynch.douyinemoji.domain.model.SyncStage

interface AuthRepository {
    suspend fun isLoggedIn(): Boolean
}

interface StickerRepository {
    suspend fun loadLocal(): List<Sticker>

    suspend fun sync(forceFull: Boolean = false, onStage: (SyncStage) -> Unit, onPage: (List<Sticker>) -> Unit): SyncOutcome

    suspend fun clearLocal()
}

interface StickerExporter {
    suspend fun export(
        stickers: List<Sticker>,
        onProgress: (ExportProgress) -> Unit,
    ): ExportOutcome
}
