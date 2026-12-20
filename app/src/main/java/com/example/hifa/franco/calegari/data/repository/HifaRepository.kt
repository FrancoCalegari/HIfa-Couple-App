package com.example.hifa.franco.calegari.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.example.hifa.franco.calegari.core.cache.CachedEntry
import com.example.hifa.franco.calegari.core.cache.HifaCacheKeys
import com.example.hifa.franco.calegari.core.cache.OfflineCacheStore
import com.example.hifa.franco.calegari.core.cache.OfflineCacheSummary
import com.example.hifa.franco.calegari.core.network.ApiResult
import com.example.hifa.franco.calegari.core.network.ConnectivityObserver
import com.example.hifa.franco.calegari.core.network.HifaApiService
import com.example.hifa.franco.calegari.core.network.MediaResolver
import com.example.hifa.franco.calegari.core.network.safeApiCall
import com.example.hifa.franco.calegari.core.storage.TokenStorage
import com.example.hifa.franco.calegari.data.model.*
import com.example.hifa.franco.calegari.widget.WidgetSnapshotStore
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.KSerializer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class HifaRepository(
    private val api: HifaApiService,
    private val tokenStorage: TokenStorage,
    private val appContext: Context? = null,
    private val cacheStore: OfflineCacheStore? = null,
    private val connectivityObserver: ConnectivityObserver? = null
) {
    val tokenFlow = tokenStorage.tokenFlow
    val themeFlow = tokenStorage.themeFlow
    val currencyFlow = tokenStorage.currencyFlow
    val debugModeFlow = tokenStorage.debugModeFlow
    val cacheSummaryFlow: StateFlow<OfflineCacheSummary>?
        get() = cacheStore?.summaryFlow

    fun hasToken(): Boolean = !tokenStorage.getTokenSync().isNullOrBlank()

    fun isOnlineNow(): Boolean = connectivityObserver?.isCurrentlyOnline() ?: true

    fun getCacheSummary(): OfflineCacheSummary = cacheStore?.getSummary() ?: OfflineCacheSummary()

    fun clearOfflineCache() {
        cacheStore?.clearAll()
    }

    // Lectura rápida síncrona desde caché para pintado inmediato (Economía y Productos primero)
    fun getCachedMe(): CachedEntry<MeResponse>? = cacheStore?.get(HifaCacheKeys.ME, MeResponse.serializer())
    fun getCachedDashboard(): CachedEntry<DashboardResponse>? = cacheStore?.get(HifaCacheKeys.DASHBOARD, DashboardResponse.serializer())
    fun getCachedEconomy(): CachedEntry<EconomyResponse>? = cacheStore?.get(HifaCacheKeys.ECONOMY, EconomyResponse.serializer())
    fun getCachedProducts(
        query: String? = null,
        visibility: String? = null,
        category: String? = null
    ): CachedEntry<ProductsResponse>? = cacheStore?.get(
        HifaCacheKeys.products(query, visibility, category),
        ProductsResponse.serializer()
    )
    fun getCachedLists(): CachedEntry<ListsResponse>? = cacheStore?.get(HifaCacheKeys.LISTS, ListsResponse.serializer())
    fun getCachedTasks(): CachedEntry<TasksResponse>? = cacheStore?.get(HifaCacheKeys.TASKS, TasksResponse.serializer())
    fun getCachedCalendar(): CachedEntry<CalendarResponse>? = cacheStore?.get(HifaCacheKeys.CALENDAR, CalendarResponse.serializer())
    fun getCachedGlobalEconomy(
        query: String? = null,
        category: String? = null,
        store: String? = null,
        sort: String = "recent",
        limit: Int = 50,
        offset: Int = 0
    ): CachedEntry<GlobalEconomyResponse>? = cacheStore?.get(
        HifaCacheKeys.globalEconomy(query, category, store, sort, limit, offset),
        GlobalEconomyResponse.serializer()
    )

    private suspend fun <T> safeApiCallCached(
        cacheKey: String,
        serializer: KSerializer<T>,
        forceNetwork: Boolean = false,
        onFreshSuccess: (suspend (T) -> Unit)? = null,
        block: suspend () -> T
    ): ApiResult<T> {
        if (!forceNetwork && connectivityObserver?.isCurrentlyOnline() == false) {
            cacheStore?.get(cacheKey, serializer)?.let { cached ->
                return ApiResult.Success(
                    data = cached.data,
                    fromCache = true,
                    cachedAtEpochMs = cached.savedAtEpochMs
                )
            }
        }

        val res = safeApiCall(tag = cacheKey, block = block)
        return when (res) {
            is ApiResult.Success -> {
                cacheStore?.put(cacheKey, serializer, res.data)
                onFreshSuccess?.invoke(res.data)
                res
            }
            is ApiResult.Error -> {
                if (res.code == 401) {
                    res
                } else if (res.isNetworkError || res.code == null || res.code >= 500) {
                    val cached = cacheStore?.get(cacheKey, serializer)
                    if (cached != null) {
                        ApiResult.Success(
                            data = cached.data,
                            fromCache = true,
                            cachedAtEpochMs = cached.savedAtEpochMs
                        )
                    } else {
                        res
                    }
                } else {
                    res
                }
            }
        }
    }

    suspend fun setDebugMode(enabled: Boolean) {
        tokenStorage.setDebugMode(enabled)
    }

    suspend fun clearSession() {
        tokenStorage.clearToken()
        cacheStore?.clearAll()
        appContext?.let { ctx -> runCatching { WidgetSnapshotStore.clearOnLogout(ctx) } }
    }

    suspend fun login(email: String, password: String): ApiResult<AuthResponse> {
        val result = safeApiCall(tag = "auth/login") { api.login(LoginRequest(email.trim(), password)) }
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
        val result = safeApiCall(tag = "auth/register") {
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
        safeApiCall(tag = "auth/logout") { api.logout() }
        tokenStorage.clearToken()
        cacheStore?.clearAll()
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
        return when (val res = safeApiCall(tag = "upload") { api.uploadMedia(MediaResolver.buildUploadRequest(prepared.filename, prepared.dataUrl)) }) {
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
        return when (val res = safeApiCall(tag = "upload") { api.uploadMedia(MediaResolver.buildUploadRequest(webpName, dataUrl)) }) {
            is ApiResult.Success -> ApiResult.Success(res.data.url)
            is ApiResult.Error -> res
        }
    }

    suspend fun getMe(forceNetwork: Boolean = false): ApiResult<MeResponse> = safeApiCallCached(
        cacheKey = HifaCacheKeys.ME,
        serializer = MeResponse.serializer(),
        forceNetwork = forceNetwork,
        onFreshSuccess = { data ->
            tokenStorage.saveUserPreferences(
                data.user.theme,
                data.user.currency,
                data.user.notifications_enabled == 1
            )
            appContext?.let { ctx ->
                runCatching { WidgetSnapshotStore.applyMe(ctx, data) }
            }
        }
    ) { api.getMe() }

    suspend fun regeneratePairCode() = safeApiCall(tag = "couple/code") { api.regeneratePairCode() }
    suspend fun linkCouple(code: String) = safeApiCall(tag = "couple/link") { api.linkCouple(CoupleLinkRequest(code.trim().uppercase())) }
    suspend fun updateCoupleProfile(req: CoupleProfileRequest) = safeApiCall(tag = "couple/profile") { api.updateCoupleProfile(req) }

    suspend fun updateUserSettings(req: UserSettingsRequest): ApiResult<UserSettingsResponse> {
        val res = safeApiCall(tag = "settings/user") { api.updateUserSettings(req) }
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

    suspend fun markNotificationsRead() = safeApiCall(tag = "notifications/read") { api.markNotificationsRead() }
    suspend fun getMobileManifest() = safeApiCall(tag = "mobile/manifest") { api.getMobileManifest() }

    // Dashboard
    suspend fun getDashboard(forceNetwork: Boolean = false): ApiResult<DashboardResponse> = safeApiCallCached(
        cacheKey = HifaCacheKeys.DASHBOARD,
        serializer = DashboardResponse.serializer(),
        forceNetwork = forceNetwork,
        onFreshSuccess = { data ->
            appContext?.let { ctx ->
                runCatching { WidgetSnapshotStore.applyDashboard(ctx, data) }
            }
        }
    ) { api.getDashboard() }

    // Economy (Chunk 1 - Máxima prioridad)
    suspend fun getEconomy(forceNetwork: Boolean = false): ApiResult<EconomyResponse> = safeApiCallCached(
        cacheKey = HifaCacheKeys.ECONOMY,
        serializer = EconomyResponse.serializer(),
        forceNetwork = forceNetwork
    ) { api.getEconomy() }

    suspend fun createWallet(req: WalletRequest) = safeApiCall(tag = "wallets/create") { api.createWallet(req) }
    suspend fun updateWallet(id: Int, req: WalletRequest) = safeApiCall(tag = "wallets/update") { api.updateWallet(id, req) }
    suspend fun deleteWallet(id: Int) = safeApiCall(tag = "wallets/delete") { api.deleteWallet(id) }
    suspend fun createTransaction(req: TransactionRequest) = safeApiCall(tag = "transactions/create") { api.createTransaction(req) }
    suspend fun deleteTransaction(id: Int) = safeApiCall(tag = "transactions/delete") { api.deleteTransaction(id) }
    suspend fun createRecurringService(req: RecurringServiceRequest) = safeApiCall(tag = "recurring/create") { api.createRecurringService(req) }
    suspend fun updateRecurringService(id: Int, req: RecurringServiceRequest) = safeApiCall(tag = "recurring/update") { api.updateRecurringService(id, req) }
    suspend fun toggleRecurringService(id: Int, active: Boolean) = safeApiCall(tag = "recurring/toggle") { api.toggleRecurringService(id, ToggleServiceRequest(active)) }
    suspend fun deleteRecurringService(id: Int) = safeApiCall(tag = "recurring/delete") { api.deleteRecurringService(id) }
    suspend fun processRecurringServices() = safeApiCall(tag = "recurring/process") { api.processRecurringServices() }

    // Tasks
    suspend fun getTasks(forceNetwork: Boolean = false): ApiResult<TasksResponse> = safeApiCallCached(
        cacheKey = HifaCacheKeys.TASKS,
        serializer = TasksResponse.serializer(),
        forceNetwork = forceNetwork
    ) { api.getTasks() }

    suspend fun createTask(req: TaskRequest) = safeApiCall(tag = "tasks/create") { api.createTask(req) }
    suspend fun toggleTask(id: Int, completed: Boolean) = safeApiCall(tag = "tasks/toggle") { api.patchTask(id, TaskPatchRequest(completed)) }
    suspend fun deleteTask(id: Int) = safeApiCall(tag = "tasks/delete") { api.deleteTask(id) }

    // Lists (Chunk 1 - Vinculado a compras y productos)
    suspend fun getLists(forceNetwork: Boolean = false): ApiResult<ListsResponse> = safeApiCallCached(
        cacheKey = HifaCacheKeys.LISTS,
        serializer = ListsResponse.serializer(),
        forceNetwork = forceNetwork
    ) { api.getLists() }

    suspend fun createList(name: String) = safeApiCall(tag = "lists/create") { api.createList(CreateListRequest(name)) }
    suspend fun deleteList(id: Int) = safeApiCall(tag = "lists/delete") { api.deleteList(id) }
    suspend fun addListItem(listId: Int, req: CreateListItemRequest) = safeApiCall(tag = "lists/add-item") { api.addListItem(listId, req) }
    suspend fun updateListItem(id: Int, req: EditListItemRequest) = safeApiCall(tag = "lists/update-item") { api.updateListItem(id, req) }
    suspend fun toggleListItem(id: Int, checked: Boolean) = safeApiCall(tag = "lists/toggle-item") { api.patchListItem(id, ToggleListItemRequest(checked)) }
    suspend fun deleteListItem(id: Int) = safeApiCall(tag = "lists/delete-item") { api.deleteListItem(id) }
    suspend fun convertListItemToProduct(id: Int, req: ProductUpsertRequest) =
        safeApiCall(tag = "lists/convert-product") { api.convertListItemToProduct(id, req) }
    suspend fun exportListToProducts(listId: Int, req: ExportListToProductsRequest) =
        safeApiCall(tag = "lists/export-products") { api.exportListToProducts(listId, req) }

    // Products Catalog (Chunk 1 - Máxima prioridad)
    suspend fun getProducts(
        query: String? = null,
        visibility: String? = null,
        category: String? = null,
        forceNetwork: Boolean = false
    ): ApiResult<ProductsResponse> = safeApiCallCached(
        cacheKey = HifaCacheKeys.products(query, visibility, category),
        serializer = ProductsResponse.serializer(),
        forceNetwork = forceNetwork
    ) { api.getProducts(query, visibility, category) }

    suspend fun lookupProductByBarcode(barcode: String) =
        safeApiCall(tag = "products/lookup") { api.lookupProductByBarcode(barcode.trim()) }

    suspend fun getProductsGlobalEconomy(
        query: String? = null,
        category: String? = null,
        store: String? = null,
        sort: String = "recent",
        limit: Int = 50,
        offset: Int = 0,
        forceNetwork: Boolean = false
    ): ApiResult<GlobalEconomyResponse> = safeApiCallCached(
        cacheKey = HifaCacheKeys.globalEconomy(query, category, store, sort, limit, offset),
        serializer = GlobalEconomyResponse.serializer(),
        forceNetwork = forceNetwork
    ) {
        api.getProductsGlobalEconomy(
            query = query?.trim()?.takeIf { it.isNotBlank() },
            category = category?.trim()?.takeIf { it.isNotBlank() },
            store = store?.trim()?.takeIf { it.isNotBlank() },
            sort = sort,
            limit = limit,
            offset = offset
        )
    }

    suspend fun createProduct(req: ProductUpsertRequest) = safeApiCall(tag = "products/create") { api.createProduct(req) }
    suspend fun updateProduct(id: Int, req: ProductUpsertRequest) = safeApiCall(tag = "products/update") { api.updateProduct(id, req) }
    suspend fun deleteProduct(id: Int) = safeApiCall(tag = "products/delete") { api.deleteProduct(id) }
    suspend fun aiScanProduct(req: ProductAiScanRequest) = safeApiCall(tag = "products/ai-scan") { api.aiScanProduct(req) }
    suspend fun scanReceipt(req: ScanReceiptRequest) = safeApiCall(tag = "products/scan-receipt") { api.scanReceipt(req) }
    suspend fun commitReceiptScan(req: CommitReceiptRequest) = safeApiCall(tag = "products/commit-receipt") { api.commitReceiptScan(req) }

    // Calendar
    suspend fun getCalendar(forceNetwork: Boolean = false): ApiResult<CalendarResponse> = safeApiCallCached(
        cacheKey = HifaCacheKeys.CALENDAR,
        serializer = CalendarResponse.serializer(),
        forceNetwork = forceNetwork
    ) { api.getCalendar() }

    suspend fun createCalendarEvent(req: CreateCalendarEventRequest) = safeApiCall(tag = "calendar/create") { api.createCalendarEvent(req) }
    suspend fun deleteCalendarEvent(id: Int) = safeApiCall(tag = "calendar/delete") { api.deleteCalendarEvent(id) }

    // Daily Question
    private fun localTodayIso(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    suspend fun getDailyQuestion(
        date: String? = localTodayIso(),
        forceNetwork: Boolean = false
    ): ApiResult<DailyQuestionResponse> = safeApiCallCached(
        cacheKey = HifaCacheKeys.dailyQuestion(date),
        serializer = DailyQuestionResponse.serializer(),
        forceNetwork = forceNetwork
    ) { api.getDailyQuestion(date) }

    suspend fun answerDailyQuestion(text: String, date: String = localTodayIso()) =
        safeApiCall(tag = "daily-question/answer") { api.answerDailyQuestion(DailyAnswerRequest(text, date)) }
    suspend fun recoverStreak(date: String = localTodayIso()) =
        safeApiCall(tag = "daily-question/recover") { api.recoverStreak(mapOf("date" to date)) }

    // Notitas & Notes
    suspend fun getNotitas(forceNetwork: Boolean = false): ApiResult<NotitasResponse> = safeApiCallCached(
        cacheKey = HifaCacheKeys.NOTITAS,
        serializer = NotitasResponse.serializer(),
        forceNetwork = forceNetwork,
        onFreshSuccess = { data ->
            appContext?.let { ctx ->
                runCatching {
                    val currentUserId = WidgetSnapshotStore.readSnapshot(ctx).userId
                    WidgetSnapshotStore.applyNotitas(
                        context = ctx,
                        notitas = data.notitas,
                        currentUserId = currentUserId,
                        authToken = tokenStorage.getTokenSync()
                    )
                }
            }
        }
    ) { api.getNotitas() }

    suspend fun saveNotita(text: String, drawingDataUrl: String) = safeApiCall(tag = "notitas/save") { api.saveNotita(SaveNotitaRequest(text, drawingDataUrl)) }

    suspend fun getNotes(forceNetwork: Boolean = false): ApiResult<SharedNotesResponse> = safeApiCallCached(
        cacheKey = HifaCacheKeys.NOTES,
        serializer = SharedNotesResponse.serializer(),
        forceNetwork = forceNetwork
    ) { api.getNotes() }

    suspend fun createNote(req: CreateSharedNoteRequest) = safeApiCall(tag = "notes/create") { api.createNote(req) }
    suspend fun deleteNote(id: Int) = safeApiCall(tag = "notes/delete") { api.deleteNote(id) }

    // Cravings
    suspend fun getCravings(forceNetwork: Boolean = false): ApiResult<CravingsResponse> = safeApiCallCached(
        cacheKey = HifaCacheKeys.CRAVINGS,
        serializer = CravingsResponse.serializer(),
        forceNetwork = forceNetwork
    ) { api.getCravings() }

    suspend fun createCraving(req: CreateCravingRequest) = safeApiCall(tag = "cravings/create") { api.createCraving(req) }
    suspend fun respondCraving(id: Int, accept: Boolean) = safeApiCall(tag = "cravings/respond") { api.respondCraving(id, RespondCravingRequest(accept)) }
    suspend fun deleteCraving(id: Int) = safeApiCall(tag = "cravings/delete") { api.deleteCraving(id) }

    // Goals
    suspend fun getGoals(forceNetwork: Boolean = false): ApiResult<GoalsResponse> = safeApiCallCached(
        cacheKey = HifaCacheKeys.GOALS,
        serializer = GoalsResponse.serializer(),
        forceNetwork = forceNetwork
    ) { api.getGoals() }

    suspend fun createGoal(req: CreateGoalRequest) = safeApiCall(tag = "goals/create") { api.createGoal(req) }
    suspend fun addGoalProgress(id: Int, delta: Double) = safeApiCall(tag = "goals/progress") { api.addGoalProgress(id, GoalProgressRequest(delta)) }
    suspend fun finishGoal(id: Int) = safeApiCall(tag = "goals/finish") { api.finishGoal(id) }
    suspend fun deleteGoal(id: Int) = safeApiCall(tag = "goals/delete") { api.deleteGoal(id) }

    // Capsules
    suspend fun getCapsules(forceNetwork: Boolean = false): ApiResult<CapsulesResponse> = safeApiCallCached(
        cacheKey = HifaCacheKeys.CAPSULES,
        serializer = CapsulesResponse.serializer(),
        forceNetwork = forceNetwork
    ) { api.getCapsules() }

    suspend fun createCapsule(req: CreateCapsuleRequest) = safeApiCall(tag = "capsules/create") { api.createCapsule(req) }
    suspend fun deleteCapsule(id: Int) = safeApiCall(tag = "capsules/delete") { api.deleteCapsule(id) }

    // Notebooks
    suspend fun getNotebooks(forceNetwork: Boolean = false): ApiResult<NotebooksResponse> = safeApiCallCached(
        cacheKey = HifaCacheKeys.NOTEBOOKS,
        serializer = NotebooksResponse.serializer(),
        forceNetwork = forceNetwork
    ) { api.getNotebooks() }

    suspend fun createNotebook(title: String, icon: String) = safeApiCall(tag = "notebooks/create") { api.createNotebook(CreateNotebookRequest(title, icon)) }
    suspend fun deleteNotebook(id: Int) = safeApiCall(tag = "notebooks/delete") { api.deleteNotebook(id) }
    suspend fun createNotebookPage(notebookId: Int, title: String) = safeApiCall(tag = "notebooks/create-page") { api.createNotebookPage(notebookId, CreatePageRequest(title)) }
    suspend fun updateNotebookPage(pageId: Int, title: String?, markdown: String?) = safeApiCall(tag = "notebooks/update-page") { api.updateNotebookPage(pageId, UpdatePageRequest(title, markdown)) }
    suspend fun deleteNotebookPage(pageId: Int) = safeApiCall(tag = "notebooks/delete-page") { api.deleteNotebookPage(pageId) }

    // Roulettes
    suspend fun getRoulettes(forceNetwork: Boolean = false): ApiResult<RoulettesResponse> = safeApiCallCached(
        cacheKey = HifaCacheKeys.ROULETTES,
        serializer = RoulettesResponse.serializer(),
        forceNetwork = forceNetwork
    ) { api.getRoulettes() }

    suspend fun createRoulette(
        name: String,
        options: List<String>,
        idempotencyKey: String? = null
    ): ApiResult<RouletteSingleResponse> {
        val resolvedKey = idempotencyKey?.trim()?.takeIf { it.isNotEmpty() } ?: UUID.randomUUID().toString()
        return safeApiCall(tag = "roulettes/create") {
            api.createRoulette(RouletteRequest(name, options), idempotencyKey = resolvedKey)
        }
    }
    suspend fun updateRoulette(id: Int, name: String, options: List<String>) = safeApiCall(tag = "roulettes/update") { api.updateRoulette(id, RouletteRequest(name, options)) }
    suspend fun deleteRoulette(id: Int) = safeApiCall(tag = "roulettes/delete") { api.deleteRoulette(id) }

    suspend fun exportRoulettes(
        format: String = "hifa",
        id: Int? = null
    ): ApiResult<RouletteExportResponse> = safeApiCall(tag = "roulettes/export") {
        api.exportRoulettes(format = format, id = id)
    }

    suspend fun previewRouletteImport(
        provider: String = "auto",
        filename: String? = null,
        content: String? = null,
        files: List<RouletteImportFileDto>? = null
    ): ApiResult<RouletteImportPreviewResponse> = safeApiCall(tag = "roulettes/import/preview") {
        api.previewRouletteImport(
            RouletteImportPreviewRequest(
                provider = provider,
                filename = filename,
                content = content,
                files = files
            )
        )
    }

    suspend fun commitRouletteImport(
        roulettes: List<RouletteImportCommitItem>,
        duplicateStrategy: String = "skip",
        idempotencyKey: String? = null
    ): ApiResult<RouletteImportCommitResponse> {
        val resolvedKey = idempotencyKey?.trim()?.takeIf { it.isNotEmpty() } ?: UUID.randomUUID().toString()
        return safeApiCall(tag = "roulettes/import/commit") {
            api.commitRouletteImport(
                request = RouletteImportCommitRequest(
                    duplicateStrategy = duplicateStrategy,
                    roulettes = roulettes
                ),
                idempotencyKey = resolvedKey
            )
        }
    }

    // Plans
    suspend fun getPlans(forceNetwork: Boolean = false): ApiResult<PlansResponse> = safeApiCallCached(
        cacheKey = HifaCacheKeys.PLANS,
        serializer = PlansResponse.serializer(),
        forceNetwork = forceNetwork
    ) { api.getPlans() }

    suspend fun createPlan(req: PlanUpsertRequest) = safeApiCall(tag = "plans/create") { api.createPlan(req) }
    suspend fun updatePlan(id: Int, req: PlanUpsertRequest) = safeApiCall(tag = "plans/update") { api.updatePlan(id, req) }
    suspend fun pickRandomPlan() = safeApiCall(tag = "plans/random") { api.pickRandomPlan() }
    suspend fun generateAiPlans() = safeApiCall(tag = "plans/ai") { api.generateAiPlans() }
    suspend fun selectWeekPlan(id: Int) = safeApiCall(tag = "plans/select") { api.selectWeekPlan(id) }
    suspend fun deletePlan(id: Int) = safeApiCall(tag = "plans/delete") { api.deletePlan(id) }

    // Cycle
    suspend fun getCycle(month: String, forceNetwork: Boolean = false): ApiResult<CycleResponse> = safeApiCallCached(
        cacheKey = HifaCacheKeys.cycle(month),
        serializer = CycleResponse.serializer(),
        forceNetwork = forceNetwork,
        onFreshSuccess = { data ->
            appContext?.let { ctx ->
                runCatching { WidgetSnapshotStore.applyCycle(ctx, data) }
            }
        }
    ) { api.getCycle(month) }

    suspend fun saveCycleLog(req: CycleLogRequest) = safeApiCall(tag = "cycle/save-log") { api.saveCycleLog(req) }
    suspend fun deleteCycleLog(date: String) = safeApiCall(tag = "cycle/delete-log") { api.deleteCycleLog(date) }
    suspend fun updateCycleSettings(req: CycleSettingsRequest) = safeApiCall(tag = "cycle/settings") { api.updateCycleSettings(req) }
    suspend fun setCycleCalibrationBannerVisible(visible: Boolean) =
        safeApiCall(tag = "cycle/calibration") { api.updateCycleCalibrationBanner(CycleCalibrationBannerRequest(visible)) }

    // Games: Juegos+
    suspend fun getKamasutraGame(forceNetwork: Boolean = false): ApiResult<KamasutraGamesResponse> = safeApiCallCached(
        cacheKey = HifaCacheKeys.KAMASUTRA,
        serializer = KamasutraGamesResponse.serializer(),
        forceNetwork = forceNetwork
    ) { api.getKamasutraGame() }

    suspend fun rollKamasutraDice(diceCount: Int) =
        safeApiCall(tag = "games/kamasutra/roll") { api.rollKamasutraDice(RollKamasutraRequest(diceCount = if (diceCount == 2) 2 else 1)) }

    suspend fun updateKamasutraRoll(id: Int, liked: Boolean? = null, completed: Boolean? = null) =
        safeApiCall(tag = "games/kamasutra/update") { api.updateKamasutraRoll(id, UpdateKamasutraRollRequest(liked = liked, completed = completed)) }

    suspend fun deleteKamasutraRoll(id: Int) = safeApiCall(tag = "games/kamasutra/delete") { api.deleteKamasutraRoll(id) }
}
