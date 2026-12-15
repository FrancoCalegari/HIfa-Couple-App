package com.example.hifa.franco.calegari.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.hifa.franco.calegari.core.network.ApiResult
import com.example.hifa.franco.calegari.core.network.UnauthorizedInterceptor
import com.example.hifa.franco.calegari.core.sync.ChunkedSyncManager
import com.example.hifa.franco.calegari.data.model.*
import com.example.hifa.franco.calegari.data.repository.HifaRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppGate {
    LOADING,
    AUTH,
    COUPLE_LINK,
    COUPLE_PROFILE,
    MAIN
}

data class SessionUiState(
    val gate: AppGate = AppGate.LOADING,
    val isBusy: Boolean = false,
    val error: String? = null,
    val statusMessage: String? = null,
    val user: UserDto? = null,
    val partner: UserDto? = null,
    val couple: CoupleDto? = null,
    val notifications: List<NotificationDto> = emptyList(),
    val theme: String = "system",
    val currency: String = "ARS",
    val debugMode: Boolean = false,
    val pendingInviteCode: String? = null
) {
    val unreadNotificationsCount: Int
        get() = notifications.count { it.read == 0 }
}

class SessionViewModel(
    private val repo: HifaRepository,
    private val unauthorizedInterceptor: UnauthorizedInterceptor,
    private val chunkedSyncManager: ChunkedSyncManager? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(SessionUiState())
    val uiState: StateFlow<SessionUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repo.themeFlow.collect { t ->
                _uiState.update { it.copy(theme = t) }
            }
        }
        viewModelScope.launch {
            repo.currencyFlow.collect { c ->
                _uiState.update { it.copy(currency = c) }
            }
        }
        viewModelScope.launch {
            repo.debugModeFlow.collect { enabled ->
                _uiState.update { it.copy(debugMode = enabled) }
            }
        }
        viewModelScope.launch {
            unauthorizedInterceptor.unauthorizedEvents.collect {
                repo.clearSession()
                _uiState.update {
                    SessionUiState(
                        gate = AppGate.AUTH,
                        error = "Tu sesión expiró. Inicia sesión nuevamente.",
                        theme = it.theme,
                        currency = it.currency,
                        debugMode = it.debugMode
                    )
                }
            }
        }
        // Al completarse un chunk de sincronización, refrescar sesión en memoria desde caché si cambió
        chunkedSyncManager?.let { syncManager ->
            viewModelScope.launch {
                var lastSeenRevision = 0L
                syncManager.state.collect { syncState ->
                    if (syncState.syncRevision > lastSeenRevision && repo.hasToken()) {
                        lastSeenRevision = syncState.syncRevision
                        repo.getCachedMe()?.data?.let { cachedMe ->
                            applyMe(cachedMe, triggerBackgroundSync = false)
                        }
                    }
                }
            }
        }
        bootstrap()
    }

    fun clearMessages() {
        _uiState.update { it.copy(error = null, statusMessage = null) }
    }

    fun setDebugMode(enabled: Boolean) {
        viewModelScope.launch {
            repo.setDebugMode(enabled)
        }
    }

    fun setPendingInviteCode(code: String?) {
        val clean = code?.trim()?.uppercase()?.takeIf { it.isNotBlank() } ?: return
        _uiState.update { it.copy(pendingInviteCode = clean) }
    }

    fun bootstrap() {
        viewModelScope.launch {
            if (!repo.hasToken()) {
                _uiState.update { it.copy(gate = AppGate.AUTH, isBusy = false) }
                return@launch
            }
            // Pintado instantáneo desde caché local si existe (permite abrir la app rápido y sin internet)
            val cachedMe = repo.getCachedMe()?.data
            if (cachedMe != null && _uiState.value.user == null) {
                applyMe(cachedMe, triggerBackgroundSync = false)
            }

            _uiState.update { it.copy(isBusy = cachedMe == null, error = null) }
            when (val res = repo.getMe()) {
                is ApiResult.Success -> applyMe(res.data, triggerBackgroundSync = !res.fromCache)
                is ApiResult.Error -> {
                    if (res.code == 401) {
                        repo.clearSession()
                        _uiState.update { it.copy(gate = AppGate.AUTH, isBusy = false, error = null) }
                    } else if (cachedMe != null) {
                        _uiState.update { it.copy(isBusy = false) }
                    } else {
                        _uiState.update {
                            it.copy(
                                gate = if (it.user == null) AppGate.AUTH else it.gate,
                                isBusy = false,
                                error = res.message
                            )
                        }
                    }
                }
            }
        }
    }

    private fun applyMe(me: MeResponse, triggerBackgroundSync: Boolean = true) {
        val user = me.user
        val partner = me.partner
        val couple = me.couple
        val gate = when {
            user.couple_id == null -> AppGate.COUPLE_LINK
            user.profile_completed == 0 ||
                (partner?.profile_completed ?: 0) == 0 ||
                couple?.relationship_start.isNullOrBlank() -> AppGate.COUPLE_PROFILE
            else -> AppGate.MAIN
        }
        _uiState.update {
            it.copy(
                gate = gate,
                isBusy = false,
                user = user,
                partner = partner,
                couple = couple,
                notifications = me.notifications,
                theme = user.theme,
                currency = user.currency
            )
        }
        if (gate == AppGate.MAIN && triggerBackgroundSync) {
            chunkedSyncManager?.triggerPrioritySync("Carga prioritaria al iniciar")
        }
    }

    fun login(email: String, password: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, error = null) }
            when (val res = repo.login(email, password)) {
                is ApiResult.Success -> bootstrap()
                is ApiResult.Error -> _uiState.update { it.copy(isBusy = false, error = res.message) }
            }
        }
    }

    fun register(
        context: Context,
        firstName: String,
        lastName: String,
        age: Int,
        email: String,
        password: String,
        avatarUri: Uri?
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, error = null) }
            var avatarUrl: String? = null
            if (avatarUri != null) {
                when (val uploadRes = repo.uploadAvatarUri(context, avatarUri)) {
                    is ApiResult.Success -> avatarUrl = uploadRes.data
                    is ApiResult.Error -> {
                        _uiState.update { it.copy(isBusy = false, error = uploadRes.message) }
                        return@launch
                    }
                }
            }
            when (val res = repo.register(firstName, lastName, age, email, password, avatarUrl)) {
                is ApiResult.Success -> bootstrap()
                is ApiResult.Error -> _uiState.update { it.copy(isBusy = false, error = res.message) }
            }
        }
    }

    fun regeneratePairCode() {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, error = null) }
            when (val res = repo.regeneratePairCode()) {
                is ApiResult.Success -> {
                    _uiState.update { state ->
                        state.copy(
                            isBusy = false,
                            user = state.user?.copy(pair_code = res.data.pair_code),
                            statusMessage = "Nuevo código generado"
                        )
                    }
                }
                is ApiResult.Error -> _uiState.update { it.copy(isBusy = false, error = res.message) }
            }
        }
    }

    fun linkCouple(code: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, error = null) }
            when (val res = repo.linkCouple(code)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            statusMessage = "¡Vinculación exitosa!",
                            pendingInviteCode = null
                        )
                    }
                    bootstrap()
                }
                is ApiResult.Error -> _uiState.update { it.copy(isBusy = false, error = res.message) }
            }
        }
    }

    fun saveCoupleProfile(
        relationshipStart: String,
        motto: String,
        tastes: TastesDto,
        onComplete: (() -> Unit)? = null
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, error = null) }
            val req = CoupleProfileRequest(
                relationship_start = relationshipStart,
                shared_info = SharedInfoDto(motto = motto),
                my_tastes = tastes
            )
            when (val res = repo.updateCoupleProfile(req)) {
                is ApiResult.Success -> {
                    val msg = if (res.data.profiles_ready) {
                        "¡Ambos completaron su perfil! Bienvenidos al Dashboard."
                    } else {
                        "Perfil guardado. Falta que tu pareja guarde el suyo."
                    }
                    _uiState.update { it.copy(statusMessage = msg) }
                    bootstrap()
                    onComplete?.invoke()
                }
                is ApiResult.Error -> _uiState.update { it.copy(isBusy = false, error = res.message) }
            }
        }
    }

    fun updateUserSettings(
        context: Context,
        firstName: String,
        lastName: String,
        age: Int,
        email: String,
        theme: String,
        language: String,
        currency: String,
        notificationsEnabled: Boolean,
        newPassword: String,
        avatarUri: Uri?
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, error = null) }
            var uploadedAvatar: String? = null
            if (avatarUri != null) {
                when (val up = repo.uploadAvatarUri(context, avatarUri)) {
                    is ApiResult.Success -> uploadedAvatar = up.data
                    is ApiResult.Error -> {
                        _uiState.update { it.copy(isBusy = false, error = up.message) }
                        return@launch
                    }
                }
            }
            val req = UserSettingsRequest(
                first_name = firstName,
                last_name = lastName,
                age = age,
                email = email,
                theme = theme,
                language = language,
                currency = currency,
                notifications_enabled = notificationsEnabled,
                avatar_url = uploadedAvatar ?: _uiState.value.user?.avatar_url,
                new_password = newPassword.takeIf { it.length >= 4 }
            )
            when (val res = repo.updateUserSettings(req)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            user = res.data.user,
                            theme = res.data.user.theme,
                            currency = res.data.user.currency,
                            statusMessage = "Preferencias actualizadas."
                        )
                    }
                }
                is ApiResult.Error -> _uiState.update { it.copy(isBusy = false, error = res.message) }
            }
        }
    }

    fun markNotificationsRead() {
        viewModelScope.launch {
            if (repo.markNotificationsRead() is ApiResult.Success) {
                _uiState.update { state ->
                    state.copy(notifications = state.notifications.map { it.copy(read = 1) })
                }
            }
        }
    }

    fun logout() {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            repo.logout()
            _uiState.update {
                SessionUiState(
                    gate = AppGate.AUTH,
                    theme = it.theme,
                    currency = it.currency,
                    debugMode = it.debugMode,
                    pendingInviteCode = null
                )
            }
        }
    }

    class Factory(
        private val repo: HifaRepository,
        private val unauthorizedInterceptor: UnauthorizedInterceptor,
        private val chunkedSyncManager: ChunkedSyncManager? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SessionViewModel(repo, unauthorizedInterceptor, chunkedSyncManager) as T
        }
    }
}
