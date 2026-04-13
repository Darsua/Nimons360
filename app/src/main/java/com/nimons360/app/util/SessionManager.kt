package com.nimons360.app.util

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

sealed class SessionEvent {
    data object TokenExpired : SessionEvent()
}

@Singleton
class SessionManager @Inject constructor() {

    private val _events = MutableSharedFlow<SessionEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<SessionEvent> = _events.asSharedFlow()

    fun onTokenExpired() {
        _events.tryEmit(SessionEvent.TokenExpired)
    }
}
