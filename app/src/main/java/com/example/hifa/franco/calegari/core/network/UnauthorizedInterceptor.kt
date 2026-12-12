package com.example.hifa.franco.calegari.core.network

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import okhttp3.Interceptor
import okhttp3.Response

class UnauthorizedInterceptor : Interceptor {
    private val _unauthorizedEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val unauthorizedEvents: SharedFlow<Unit> = _unauthorizedEvents.asSharedFlow()

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val response = chain.proceed(request)
        val path = request.url.encodedPath
        // Ignore 401 on login/register endpoints (invalid credentials), trigger session expiry on others
        val isAuthEndpoint = path.endsWith("/auth/login") || path.endsWith("/auth/register")
        if (response.code == 401 && !isAuthEndpoint) {
            _unauthorizedEvents.tryEmit(Unit)
        }
        return response
    }
}
