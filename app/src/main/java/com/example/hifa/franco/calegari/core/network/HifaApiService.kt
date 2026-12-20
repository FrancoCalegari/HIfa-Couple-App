package com.example.hifa.franco.calegari.core.network

import com.example.hifa.franco.calegari.data.model.*
import retrofit2.http.*

interface HifaApiService {

    // Discovery
    @GET("mobile/manifest")
    suspend fun getMobileManifest(): MobileManifestResponse

    // Auth
    @POST("auth/login")
    suspend fun login(@Body request: LoginRequest): AuthResponse

    @POST("auth/register")
    suspend fun register(@Body request: RegisterRequest): AuthResponse

    @POST("auth/logout")
    suspend fun logout(): OkResponse

    @POST("upload")
    suspend fun uploadMedia(@Body request: UploadRequest): UploadResponse

    // Couple & Profile
    @GET("me")
    suspend fun getMe(): MeResponse

    @POST("couple/code")
    suspend fun regeneratePairCode(): PairCodeResponse

    @POST("couple/link")
    suspend fun linkCouple(@Body request: CoupleLinkRequest): CoupleLinkResponse

    @PUT("couple/profile")
    suspend fun updateCoupleProfile(@Body request: CoupleProfileRequest): CoupleProfileResponse

    @PUT("settings/user")
    suspend fun updateUserSettings(@Body request: UserSettingsRequest): UserSettingsResponse

    // Dashboard
    @GET("dashboard")
    suspend fun getDashboard(): DashboardResponse

    // Economy
    @GET("economy")
    suspend fun getEconomy(): EconomyResponse

    @POST("wallets")
    suspend fun createWallet(@Body request: WalletRequest): OkResponse

    @PUT("wallets/{id}")
    suspend fun updateWallet(@Path("id") id: Int, @Body request: WalletRequest): OkResponse

    @DELETE("wallets/{id}")
    suspend fun deleteWallet(@Path("id") id: Int): OkResponse

    @POST("transactions")
    suspend fun createTransaction(@Body request: TransactionRequest): OkResponse

    @DELETE("transactions/{id}")
    suspend fun deleteTransaction(@Path("id") id: Int): OkResponse

    @POST("recurring-services")
    suspend fun createRecurringService(@Body request: RecurringServiceRequest): OkResponse

    @PUT("recurring-services/{id}")
    suspend fun updateRecurringService(
        @Path("id") id: Int,
        @Body request: RecurringServiceRequest
    ): OkResponse

    @PATCH("recurring-services/{id}")
    suspend fun toggleRecurringService(
        @Path("id") id: Int,
        @Body request: ToggleServiceRequest
    ): OkResponse

    @DELETE("recurring-services/{id}")
    suspend fun deleteRecurringService(@Path("id") id: Int): OkResponse

    @POST("recurring-services/process")
    suspend fun processRecurringServices(): ProcessDebitsResponse

    // Tasks
    @GET("tasks")
    suspend fun getTasks(): TasksResponse

    @POST("tasks")
    suspend fun createTask(@Body request: TaskRequest): OkResponse

    @PATCH("tasks/{id}")
    suspend fun patchTask(@Path("id") id: Int, @Body request: TaskPatchRequest): OkResponse

    @DELETE("tasks/{id}")
    suspend fun deleteTask(@Path("id") id: Int): OkResponse

    // Lists
    @GET("lists")
    suspend fun getLists(): ListsResponse

    @POST("lists")
    suspend fun createList(@Body request: CreateListRequest): OkResponse

    @DELETE("lists/{id}")
    suspend fun deleteList(@Path("id") id: Int): OkResponse

    @POST("lists/{id}/items")
    suspend fun addListItem(@Path("id") listId: Int, @Body request: CreateListItemRequest): OkResponse

    @PUT("list-items/{id}")
    suspend fun updateListItem(@Path("id") id: Int, @Body request: EditListItemRequest): OkResponse

    @PATCH("list-items/{id}")
    suspend fun patchListItem(@Path("id") id: Int, @Body request: ToggleListItemRequest): OkResponse

    @DELETE("list-items/{id}")
    suspend fun deleteListItem(@Path("id") id: Int): OkResponse

    @POST("list-items/{id}/convert-to-product")
    suspend fun convertListItemToProduct(
        @Path("id") id: Int,
        @Body request: ProductUpsertRequest
    ): ConvertListItemToProductResponse

    @POST("lists/{id}/export-to-products")
    suspend fun exportListToProducts(
        @Path("id") listId: Int,
        @Body request: ExportListToProductsRequest
    ): ExportListToProductsResponse

    // Products Catalog
    @GET("products")
    suspend fun getProducts(
        @Query("q") query: String? = null,
        @Query("visibility") visibility: String? = null,
        @Query("category") category: String? = null
    ): ProductsResponse

    @GET("products/lookup")
    suspend fun lookupProductByBarcode(@Query("barcode") barcode: String): ProductLookupResponse

    @GET("products/global-economy")
    suspend fun getProductsGlobalEconomy(
        @Query("q") query: String? = null,
        @Query("category") category: String? = null,
        @Query("store") store: String? = null,
        @Query("sort") sort: String = "recent",
        @Query("limit") limit: Int = 50,
        @Query("offset") offset: Int = 0
    ): GlobalEconomyResponse

    @POST("products")
    suspend fun createProduct(@Body request: ProductUpsertRequest): ProductMutationResponse

    @PUT("products/{id}")
    suspend fun updateProduct(@Path("id") id: Int, @Body request: ProductUpsertRequest): ProductMutationResponse

    @DELETE("products/{id}")
    suspend fun deleteProduct(@Path("id") id: Int): OkResponse

    @POST("products/ai-scan")
    suspend fun aiScanProduct(@Body request: ProductAiScanRequest): ProductAiScanResponse

    @POST("products/scan-receipt")
    suspend fun scanReceipt(@Body request: ScanReceiptRequest): ScanReceiptResponse

    @POST("products/scan-receipt/commit")
    suspend fun commitReceiptScan(@Body request: CommitReceiptRequest): CommitReceiptResponse

    // Calendar & Notifications
    @GET("calendar")
    suspend fun getCalendar(): CalendarResponse

    @POST("calendar")
    suspend fun createCalendarEvent(@Body request: CreateCalendarEventRequest): OkResponse

    @DELETE("calendar/{id}")
    suspend fun deleteCalendarEvent(@Path("id") id: Int): OkResponse

    @POST("notifications/read")
    suspend fun markNotificationsRead(): OkResponse

    // Notitas & Shared Notes
    @GET("notitas")
    suspend fun getNotitas(): NotitasResponse

    @POST("notitas")
    suspend fun saveNotita(@Body request: SaveNotitaRequest): OkResponse

    @GET("notes")
    suspend fun getNotes(): SharedNotesResponse

    @POST("notes")
    suspend fun createNote(@Body request: CreateSharedNoteRequest): OkResponse

    @DELETE("notes/{id}")
    suspend fun deleteNote(@Path("id") id: Int): OkResponse

    // Daily Question & Streak
    @GET("daily-question")
    suspend fun getDailyQuestion(@Query("date") date: String? = null): DailyQuestionResponse

    @POST("daily-question/answer")
    suspend fun answerDailyQuestion(@Body request: DailyAnswerRequest): DailyAnswerResponse

    @POST("daily-question/recover")
    suspend fun recoverStreak(@Body body: Map<String, String> = emptyMap()): RecoverStreakResponse

    // Cravings
    @GET("cravings")
    suspend fun getCravings(): CravingsResponse

    @POST("cravings")
    suspend fun createCraving(@Body request: CreateCravingRequest): OkResponse

    @POST("cravings/{id}/respond")
    suspend fun respondCraving(@Path("id") id: Int, @Body request: RespondCravingRequest): OkResponse

    @DELETE("cravings/{id}")
    suspend fun deleteCraving(@Path("id") id: Int): OkResponse

    // Goals
    @GET("goals")
    suspend fun getGoals(): GoalsResponse

    @POST("goals")
    suspend fun createGoal(@Body request: CreateGoalRequest): OkResponse

    @POST("goals/{id}/progress")
    suspend fun addGoalProgress(@Path("id") id: Int, @Body request: GoalProgressRequest): OkResponse

    @POST("goals/{id}/finish")
    suspend fun finishGoal(@Path("id") id: Int): OkResponse

    @DELETE("goals/{id}")
    suspend fun deleteGoal(@Path("id") id: Int): OkResponse

    // Time Capsules
    @GET("capsules")
    suspend fun getCapsules(): CapsulesResponse

    @POST("capsules")
    suspend fun createCapsule(@Body request: CreateCapsuleRequest): OkResponse

    @DELETE("capsules/{id}")
    suspend fun deleteCapsule(@Path("id") id: Int): OkResponse

    // Notebooks
    @GET("notebooks")
    suspend fun getNotebooks(): NotebooksResponse

    @POST("notebooks")
    suspend fun createNotebook(@Body request: CreateNotebookRequest): OkResponse

    @DELETE("notebooks/{id}")
    suspend fun deleteNotebook(@Path("id") id: Int): OkResponse

    @POST("notebooks/{id}/pages")
    suspend fun createNotebookPage(@Path("id") notebookId: Int, @Body request: CreatePageRequest): OkResponse

    @PUT("pages/{id}")
    suspend fun updateNotebookPage(@Path("id") pageId: Int, @Body request: UpdatePageRequest): OkResponse

    @DELETE("pages/{id}")
    suspend fun deleteNotebookPage(@Path("id") pageId: Int): OkResponse

    // Roulettes
    @GET("roulettes")
    suspend fun getRoulettes(): RoulettesResponse

    @POST("roulettes")
    suspend fun createRoulette(
        @Body request: RouletteRequest,
        @Header("X-Idempotency-Key") idempotencyKey: String? = null
    ): RouletteSingleResponse

    @PUT("roulettes/{id}")
    suspend fun updateRoulette(@Path("id") id: Int, @Body request: RouletteRequest): RouletteSingleResponse

    @DELETE("roulettes/{id}")
    suspend fun deleteRoulette(@Path("id") id: Int): OkResponse

    @GET("roulettes/export")
    suspend fun exportRoulettes(
        @Query("format") format: String = "hifa",
        @Query("id") id: Int? = null
    ): RouletteExportResponse

    @POST("roulettes/import/preview")
    suspend fun previewRouletteImport(
        @Body request: RouletteImportPreviewRequest
    ): RouletteImportPreviewResponse

    @POST("roulettes/import/commit")
    suspend fun commitRouletteImport(
        @Body request: RouletteImportCommitRequest,
        @Header("X-Idempotency-Key") idempotencyKey: String? = null
    ): RouletteImportCommitResponse

    // Plans
    @GET("plans")
    suspend fun getPlans(): PlansResponse

    @POST("plans")
    suspend fun createPlan(@Body request: PlanUpsertRequest): PlanSingleResponse

    @PUT("plans/{id}")
    suspend fun updatePlan(@Path("id") id: Int, @Body request: PlanUpsertRequest): PlanSingleResponse

    @POST("plans/random")
    suspend fun pickRandomPlan(): PlanSingleResponse

    @POST("plans/ai")
    suspend fun generateAiPlans(): AiPlansResponse

    @POST("plans/{id}/select")
    suspend fun selectWeekPlan(@Path("id") id: Int): PlanSingleResponse

    @DELETE("plans/{id}")
    suspend fun deletePlan(@Path("id") id: Int): OkResponse

    // Menstrual Cycle
    @GET("cycle")
    suspend fun getCycle(@Query("month") month: String): CycleResponse

    @POST("cycle/log")
    suspend fun saveCycleLog(@Body request: CycleLogRequest): OkResponse

    @DELETE("cycle/log/{date}")
    suspend fun deleteCycleLog(@Path("date") date: String): OkResponse

    @PUT("cycle/settings")
    suspend fun updateCycleSettings(@Body request: CycleSettingsRequest): OkResponse

    @PUT("cycle/settings")
    suspend fun updateCycleCalibrationBanner(@Body request: CycleCalibrationBannerRequest): OkResponse

    // Games: Kamasutra Dice
    @GET("games/kamasutra")
    suspend fun getKamasutraGame(): KamasutraGamesResponse

    @POST("games/kamasutra/roll")
    suspend fun rollKamasutraDice(@Body request: RollKamasutraRequest): RollKamasutraResponse

    @PATCH("games/kamasutra/rolls/{id}")
    suspend fun updateKamasutraRoll(
        @Path("id") id: Int,
        @Body request: UpdateKamasutraRollRequest
    ): UpdateKamasutraRollResponse

    @DELETE("games/kamasutra/rolls/{id}")
    suspend fun deleteKamasutraRoll(@Path("id") id: Int): DeleteKamasutraRollResponse
}
