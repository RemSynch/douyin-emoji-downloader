package com.remsynch.douyinemoji.data.repository

import com.remsynch.douyinemoji.data.remote.DouyinStickerApi
import com.remsynch.douyinemoji.domain.repository.AuthRepository

class AuthRepositoryImpl(
    private val api: DouyinStickerApi,
) : AuthRepository {
    override suspend fun isLoggedIn(): Boolean = api.checkLogin()
}
