package com.example.hifa.franco.calegari.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.example.hifa.franco.calegari.core.network.ApiResult
import com.example.hifa.franco.calegari.core.network.HifaApiService
import com.example.hifa.franco.calegari.core.network.MediaResolver
import com.example.hifa.franco.calegari.core.network.safeApiCall
import com.example.hifa.franco.calegari.core.storage.TokenStorage
import com.example.hifa.franco.calegari.data.model.*
import com.example.hifa.franco.calegari.widget.WidgetSnapshotStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class HifaRepository(
    private val api: HifaApiService,
    private val tokenStorage: TokenStorage,
    private val appContext: Context? = null
) {
    val tokenFlow = tokenStorage.tokenFlow
    val themeFlow = tokenStorage.themeFlow
    val currencyFlow = tokenStorage.currencyFlow
    val debugModeFlow = tokenStorage.debugModeFlow

    fun hasToken(): Boolean = !tokenStorage.getTokenSync().isNullOrBlank()

    suspend fun setDebugMode(enabled: Boolean) {
        tokenStorage.setDebugMode(enabled)
    }

    suspend fun clearSession() {
        tokenStorage.clearToken()
        appContext?.let { ctx -> runCatching { WidgetSnapshotStore.clearOnLogout(ctx) } }
    }

    suspend fun login(email: String, password: String): ApiResult<AuthResponse> {
        val result = safeApiCall { api.login(LoginRequest(email.trim(), password)) }
        if (result is ApiResult.Success && result.data.token.isNotBlank()) {
            tokenStorage.saveToken(result.data.token)
            result.data.user?.let {
                tokenStorage.saveUserPreferences(it.theme, it.currency, it.notifications_enabled == 1)
            }
        }
        return result
    }

    suspend fun register(
        firstName: String,
        lastName: String,
        age: Int,
        email: String,
        password: String,
        avatarUrl: String?
    ): ApiResult<AuthResponse> {
        val result = safeApiCall {
            api.register(
                RegisterRequest(
                    first_name = firstName.trim(),
                    last_name = lastName.trim(),
                    age = age,
                    email = email.trim(),
                    password = password,
                    avatar_url = avatarUrl
                )
            )
        }
        if (result is ApiResult.Success && result.data.token.isNotBlank()) {
            tokenStorage.saveToken(result.data.token)
            result.data.user?.let {
                tokenStorage.saveUserPreferences(it.theme, it.currency, it.notifications_enabled == 1)
            }
        }
        return result
    }

    suspend fun logout() {
        safeApiCall { api.logout() }
        tokenStorage.clearToken()
        appContext?.let { ctx -> runCatching { WidgetSnapshotStore.clearOnLogout(ctx) } }
    }

    suspend fun uploadImageUri(
        context: Context,
        uri: Uri,
        maxDimension: Int = MediaResolver.DEFAULT_IMAGE_MAX_DIMENSION,
        targetMaxBytes: Int = MediaResolver.DEFAULT_TARGET_IMAGE_BYTES
    ): ApiResult<String> {
        return when (val res = uploadMediaUri(context, uri, maxDimension, targetMaxBytes)) {
            is ApiResult.Success -> ApiResult.Success(res.data.url)
            is ApiResult.Error -> res
        }
    }

    suspend fun uploadAvatarUri(context: Context, uri: Uri): ApiResult<String> {
        return uploadImageUri(
            context = context,
            uri = uri,
            maxDimension = MediaResolver.AVATAR_MAX_DIMENSION,
            targetMaxBytes = MediaResolver.AVATAR_TARGET_IMAGE_BYTES
        )
    }

    suspend fun uploadMediaUri(
        context: Context,
        uri: Uri,
        maxDimension: Int = MediaResolver.DEFAULT_IMAGE_MAX_DIMENSION,
        targetMaxBytes: Int = MediaResolver.DEFAULT_TARGET_IMAGE_BYTES
    ): ApiResult<PlanMediaDto> {
        val prepared = when (
            val p = MediaResolver.uriToPreparedUpload(
                context = context,
                uri = uri,
                maxDimension = maxDimension,
                targetMaxBytes = targetMaxBytes
            )
        ) {
            is MediaResolver.PreparedUploadResult.Success -> p.data
            is MediaResolver.PreparedUploadResult.Error -> return ApiResult.Error(p.message)
        }
        return when (val res = safeApiCall { api.uploadMedia(MediaResolver.buildUploadRequest(prepared.filename, prepared.dataUrl)) }) {
            is ApiResult.Success -> ApiResult.Success(
                PlanMediaDto(
                    url = res.data.url,
                    type = if (prepared.isVideo) "video" else "image",
                    name = prepared.filename
                )
            )
            is ApiResult.Error -> res
        }
    }

    suspend fun uploadBitmap(bitmap: Bitmap, filename: String = "producto.webp"): ApiResult<String> {
        val dataUrl = MediaResolver.bitmapToWebpDataUrl(
            bitmap = bitmap,
            maxDimension = MediaResolver.DEFAULT_IMAGE_MAX_DIMENSION,
            quality = MediaResolver.DEFAULT_WEBP_QUALITY,
            targetMaxBytes = MediaResolver.DEFAULT_TARGET_IMAGE_BYTES
        )
        val webpName = MediaResolver.replaceExtension(filename, "webp")
        return when (val res = safeApiCall { api.uploadMedia(MediaResolver.buildUploadRequest(webpName, dataUrl)) }) {
            is ApiResult.Success -> ApiResult.Success(res.data.url)
            is ApiResult.Error -> res
        }
    }

    suspend fun getMe(): ApiResult<MeResponse> {
        val res = safeApiCall { api.getMe() }
        if (res is ApiResult.Success) {
            tokenStorage.saveUserPreferences(
                res.data.user.theme,
                res.data.user.currency,
                res.data.user.notifications_enabled == 1
            )
            appContext?.let { ctx ->
                runCatching { WidgetSnapshotStore.applyMe(ctx, res.data) }
            }
        }
        return res
    }

    suspend fun regeneratePairCode() = safeApiCall { api.regeneratePairCode() }
    suspend fun linkCouple(code: String) = safeApiCall { api.linkCouple(CoupleLinkRequest(code.trim().uppercase())) }
    suspend fun updateCoupleProfile(req: CoupleProfileRequest) = safeApiCall { api.updateCoupleProfile(req) }

    suspend fun updateUserSettings(req: UserSettingsRequest): ApiResult<UserSettingsResponse> {
        val res = safeApiCall { api.updateUserSettings(req) }
        if (res is ApiResult.Success) {
            if (!res.data.token.isNullOrBlank()) {
                tokenStorage.saveToken(res.data.token)
            }
            tokenStorage.saveUserPreferences(
                res.data.user.theme,
                res.data.user.currency,
                res.data.user.notifications_enabled == 1
            )
        }
        return res
    }

    suspend fun markNotificationsRead() = safeApiCall { api.markNotificationsRead() }
    suspend fun getMobileManifest() = safeApiCall { api.getMobileManifest() }

    // Dashboard
    suspend fun getDashboard(): ApiResult<DashboardResponse> {
        val res = safeApiCall { api.getDashboard() }
        if (res is ApiResult.Success) {
            appContext?.let { ctx ->
                runCatching { WidgetSnapshotStore.applyDashboard(ctx, res.data) }
            }
        }
        return res
    }

    // Economy
    suspend fun getEconomy() = safeApiCall { api.getEconomy() }
    suspend fun createWallet(req: WalletRequest) = safeApiCall { api.createWallet(req) }
    suspend fun updateWallet(id: Int, req: WalletRequest) = safeApiCall { api.updateWallet(id, req) }
    suspend fun deleteWallet(id: Int) = safeApiCall { api.deleteWallet(id) }
    suspend fun createTransaction(req: TransactionRequest) = safeApiCall { api.createTransaction(req) }
    suspend fun deleteTransaction(id: Int) = safeApiCall { api.deleteTransaction(id) }
    suspend fun createRecurringService(req: RecurringServiceRequest) = safeApiCall { api.createRecurringService(req) }
    suspend fun updateRecurringService(id: Int, req: RecurringServiceRequest) = safeApiCall { api.updateRecurringService(id, req) }
    suspend fun toggleRecurringService(id: Int, active: Boolean) = safeApiCall { api.toggleRecurringService(id, ToggleServiceRequest(active)) }
    suspend fun deleteRecurringService(id: Int) = safeApiCall { api.deleteRecurringService(id) }
    suspend fun processRecurringServices() = safeApiCall { api.processRecurringServices() }

    // Tasks
    suspend fun getTasks() = safeApiCall { api.getTasks() }
    suspend fun createTask(req: TaskRequest) = safeApiCall { api.createTask(req) }
    suspend fun toggleTask(id: Int, completed: Boolean) = safeApiCall { api.patchTask(id, TaskPatchRequest(completed)) }
    suspend fun deleteTask(id: Int) = safeApiCall { api.deleteTask(id) }

    // Lists
    suspend fun getLists() = safeApiCall { api.getLists() }
    suspend fun createList(name: String) = safeApiCall { api.createList(CreateListRequest(name)) }
    suspend fun deleteList(id: Int) = safeApiCall { api.deleteList(id) }
    suspend fun addListItem(listId: Int, req: CreateListItemRequest) = safeApiCall { api.addListItem(listId, req) }
    suspend fun updateListItem(id: Int, req: EditListItemRequest) = safeApiCall { api.updateListItem(id, req) }
    suspend fun toggleListItem(id: Int, checked: Boolean) = safeApiCall { api.patchListItem(id, ToggleListItemRequest(checked)) }
    suspend fun deleteListItem(id: Int) = safeApiCall { api.deleteListItem(id) }
    suspend fun convertListItemToProduct(id: Int, req: ProductUpsertRequest) =
        safeApiCall { api.convertListItemToProduct(id, req) }
    suspend fun exportListToProducts(listId: Int, req: ExportListToProductsRequest) =
        safeApiCall { api.exportListToProducts(listId, req) }

    // Products Catalog
    suspend fun getProducts(
        query: String? = null,
        visibility: String? = null,
        category: String? = null
    ) = safeApiCall { api.getProducts(query, visibility, category) }
    suspend fun lookupProductByBarcode(barcode: String) = safeApiCall { api.lookupProductByBarcode(barcode.trim()) }
    suspend fun getProductsGlobalEconomy(
        query: String? = null,
        category: String? = null,
        store: String? = null,
        sort: String = "recent",
        limit: Int = 50,
        offset: Int = 0
    ) = safeApiCall {
        api.getProductsGlobalEconomy(
            query = query?.trim()?.takeIf { it.isNotBlank() },
            category = category?.trim()?.takeIf { it.isNotBlank() },
            store = store?.trim()?.takeIf { it.isNotBlank() },
            sort = sort,
            limit = limit,
            offset = offset
        )
    }
    suspend fun createProduct(req: ProductUpsertRequest) = safeApiCall { api.createProduct(req) }
    suspend fun updateProduct(id: Int, req: ProductUpsertRequest) = safeApiCall { api.updateProduct(id, req) }
    suspend fun deleteProduct(id: Int) = safeApiCall { api.deleteProduct(id) }
    suspend fun aiScanProduct(req: ProductAiScanRequest) = safeApiCall { api.aiScanProduct(req) }
    suspend fun scanReceipt(req: ScanReceiptRequest) = safeApiCall { api.scanReceipt(req) }
    suspend fun commitReceiptScan(req: CommitReceiptRequest) = safeApiCall { api.commitReceiptScan(req) }

    // Calendar
    suspend fun getCalendar() = safeApiCall { api.getCalendar() }
    suspend fun createCalendarEvent(req: CreateCalendarEventRequest) = safeApiCall { api.createCalendarEvent(req) }
    suspend fun deleteCalendarEvent(id: Int) = safeApiCall { api.deleteCalendarEvent(id) }

    // Daily Question
    private fun localTodayIso(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    suspend fun getDailyQuestion(date: String? = localTodayIso()) = safeApiCall { api.getDailyQuestion(date) }
    suspend fun answerDailyQuestion(text: String, date: String = localTodayIso()) =
        safeApiCall { api.answerDailyQuestion(DailyAnswerRequest(text, date)) }
    suspend fun recoverStreak(date: String = localTodayIso()) =
        safeApiCall { api.recoverStreak(mapOf("date" to date)) }

    // Notitas & Notes
    suspend fun getNotitas(): ApiResult<NotitasResponse> {
        val res = safeApiCall { api.getNotitas() }
        if (res is ApiResult.Success) {
            appContext?.let { ctx ->
                runCatching {
                    val currentUserId = WidgetSnapshotStore.readSnapshot(ctx).userId
                    WidgetSnapshotStore.applyNotitas(
                        context = ctx,
                        notitas = res.data.notitas,
                        currentUserId = currentUserId,
                        authToken = tokenStorage.getTokenSync()
                    )
                }
            }
        }
        return res
    }
    suspend fun saveNotita(text: String, drawingDataUrl: String) = safeApiCall { api.saveNotita(SaveNotitaRequest(text, drawingDataUrl)) }
    suspend fun getNotes() = safeApiCall { api.getNotes() }
    suspend fun createNote(req: CreateSharedNoteRequest) = safeApiCall { api.createNote(req) }
    suspend fun deleteNote(id: Int) = safeApiCall { api.deleteNote(id) }

    // Cravings
    suspend fun getCravings() = safeApiCall { api.getCravings() }
    suspend fun createCraving(req: CreateCravingRequest) = safeApiCall { api.createCraving(req) }
    suspend fun respondCraving(id: Int, accept: Boolean) = safeApiCall { api.respondCraving(id, RespondCravingRequest(accept)) }
    suspend fun deleteCraving(id: Int) = safeApiCall { api.deleteCraving(id) }

    // Goals
    suspend fun getGoals() = safeApiCall { api.getGoals() }
    suspend fun createGoal(req: CreateGoalRequest) = safeApiCall { api.createGoal(req) }
    suspend fun addGoalProgress(id: Int, delta: Double) = safeApiCall { api.addGoalProgress(id, GoalProgressRequest(delta)) }
    suspend fun finishGoal(id: Int) = safeApiCall { api.finishGoal(id) }
    suspend fun deleteGoal(id: Int) = safeApiCall { api.deleteGoal(id) }

    // Capsules
    suspend fun getCapsules() = safeApiCall { api.getCapsules() }
    suspend fun createCapsule(req: CreateCapsuleRequest) = safeApiCall { api.createCapsule(req) }
    suspend fun deleteCapsule(id: Int) = safeApiCall { api.deleteCapsule(id) }

    // Notebooks
    suspend fun getNotebooks() = safeApiCall { api.getNotebooks() }
    suspend fun createNotebook(title: String, icon: String) = safeApiCall { api.createNotebook(CreateNotebookRequest(title, icon)) }
    suspend fun deleteNotebook(id: Int) = safeApiCall { api.deleteNotebook(id) }
    suspend fun createNotebookPage(notebookId: Int, title: String) = safeApiCall { api.createNotebookPage(notebookId, CreatePageRequest(title)) }
    suspend fun updateNotebookPage(pageId: Int, title: String?, markdown: String?) = safeApiCall { api.updateNotebookPage(pageId, UpdatePageRequest(title, markdown)) }
    suspend fun deleteNotebookPage(pageId: Int) = safeApiCall { api.deleteNotebookPage(pageId) }

    // Roulettes
    suspend fun getRoulettes() = safeApiCall { api.getRoulettes() }
    suspend fun createRoulette(name: String, options: List<String>) = safeApiCall { api.createRoulette(RouletteRequest(name, options)) }
    suspend fun updateRoulette(id: Int, name: String, options: List<String>) = safeApiCall { api.updateRoulette(id, RouletteRequest(name, options)) }
    suspend fun deleteRoulette(id: Int) = safeApiCall { api.deleteRoulette(id) }

    // Plans
    suspend fun getPlans() = safeApiCall { api.getPlans() }
    suspend fun createPlan(req: PlanUpsertRequest) = safeApiCall { api.createPlan(req) }
    suspend fun updatePlan(id: Int, req: PlanUpsertRequest) = safeApiCall { api.updatePlan(id, req) }
    suspend fun pickRandomPlan() = safeApiCall { api.pickRandomPlan() }
    suspend fun generateAiPlans() = safeApiCall { api.generateAiPlans() }
    suspend fun selectWeekPlan(id: Int) = safeApiCall { api.selectWeekPlan(id) }
    suspend fun deletePlan(id: Int) = safeApiCall { api.deletePlan(id) }

    // Cycle
    suspend fun getCycle(month: String): ApiResult<CycleResponse> {
        val res = safeApiCall { api.getCycle(month) }
        if (res is ApiResult.Success) {
            appContext?.let { ctx ->
                runCatching { WidgetSnapshotStore.applyCycle(ctx, res.data) }
            }
        }
        return res
    }
    suspend fun saveCycleLog(req: CycleLogRequest) = safeApiCall { api.saveCycleLog(req) }
    suspend fun deleteCycleLog(date: String) = safeApiCall { api.deleteCycleLog(date) }
    suspend fun updateCycleSettings(req: CycleSettingsRequest) = safeApiCall { api.updateCycleSettings(req) }
    suspend fun setCycleCalibrationBannerVisible(visible: Boolean) =
        safeApiCall { api.updateCycleCalibrationBanner(CycleCalibrationBannerRequest(visible)) }
}
