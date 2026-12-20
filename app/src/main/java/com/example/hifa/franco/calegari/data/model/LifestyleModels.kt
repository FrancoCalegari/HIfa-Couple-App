package com.example.hifa.franco.calegari.data.model

import kotlinx.serialization.Serializable

// --- Daily Question & Streak ---
@Serializable
data class DailyQuestionItemDto(
    val id: Int = 0,
    val question_text: String = ""
)

@Serializable
data class DailyAnswerDto(
    val id: Int = 0,
    val couple_id: Int = 0,
    val question_id: Int = 0,
    val date_str: String = "",
    val user_id: Int = 0,
    val answer_text: String = "",
    val first_name: String = ""
)

@Serializable
data class DailyQuestionResponse(
    val date: String = "",
    val question: DailyQuestionItemDto = DailyQuestionItemDto(),
    val answers: List<DailyAnswerDto> = emptyList(),
    val streak_count: Int = 0,
    val stored_streak_before_break: Int = 0,
    val longest_streak: Int = 0,
    val last_streak_date: String = "",
    val streak_broken: Boolean = false,
    val streak_recoveries_left: Int = 3,
    val streak_recovery_month: String = ""
)

@Serializable
data class DailyAnswerRequest(
    val answer_text: String,
    val date: String? = null
)

@Serializable
data class DailyAnswerResponse(
    val ok: Boolean = true,
    val both_answered: Boolean = false,
    val streak_count: Int = 0,
    val longest_streak: Int = 0
)

@Serializable
data class RecoverStreakResponse(
    val ok: Boolean = true,
    val streak_count: Int = 0,
    val streak_recoveries_left: Int = 0
)

// --- Cravings ---
@Serializable
data class CravingDto(
    val id: Int = 0,
    val couple_id: Int = 0,
    val owner_user_id: Int = 0,
    val suggested_by_user_id: Int? = null,
    val status: String = "active",
    val title: String = "",
    val url: String = "",
    val price: Double = 0.0,
    val photo_url: String = "",
    val description: String = "",
    val owner_name: String? = null,
    val suggested_by_name: String? = null
)

@Serializable
data class CravingsResponse(
    val cravings: List<CravingDto> = emptyList()
)

@Serializable
data class CreateCravingRequest(
    val title: String,
    val suggest_to_partner: Boolean = false,
    val price: Double = 0.0,
    val url: String = "",
    val photo_url: String = "",
    val description: String = ""
)

@Serializable
data class RespondCravingRequest(
    val accept: Boolean
)

// --- Goals ---
@Serializable
data class GoalDto(
    val id: Int = 0,
    val couple_id: Int = 0,
    val created_by: Int = 0,
    val creator_name: String? = null,
    val title: String = "",
    val description: String = "",
    val goal_type: String = "monetary",
    val target_value: Double = 1.0,
    val current_value: Double = 0.0,
    val frequency: String = "diaria",
    val last_checkin_date: String = "",
    val target_date: String = "",
    val finished: Int = 0,
    val created_at: String = ""
)

@Serializable
data class GoalsResponse(
    val goals: List<GoalDto> = emptyList()
)

@Serializable
data class CreateGoalRequest(
    val title: String,
    val goal_type: String,
    val target_value: Double = 1.0,
    val frequency: String = "diaria",
    val target_date: String = "",
    val description: String = ""
)

@Serializable
data class GoalProgressRequest(
    val delta: Double = 1.0
)

// --- Time Capsules ---
@Serializable
data class CapsuleDto(
    val id: Int = 0,
    val title: String = "",
    val author_user_id: Int = 0,
    val author_name: String? = null,
    val unlock_at: String = "",
    val created_at: String = "",
    val locked: Boolean = true,
    val body: String = "",
    val photo_url: String = ""
)

@Serializable
data class CapsulesResponse(
    val capsules: List<CapsuleDto> = emptyList()
)

@Serializable
data class CreateCapsuleRequest(
    val title: String,
    val body: String,
    val unlock_at: String,
    val photo_url: String = ""
)

// --- Notitas & Shared Notes ---
@Serializable
data class NotitaDto(
    val id: Int = 0,
    val couple_id: Int = 0,
    val author_user_id: Int = 0,
    val text_content: String = "",
    val drawing_data_url: String = "",
    val updated_at: String = "",
    val first_name: String = "",
    val avatar_url: String = ""
)

@Serializable
data class NotitasResponse(
    val notitas: List<NotitaDto> = emptyList()
)

@Serializable
data class SaveNotitaRequest(
    val text_content: String,
    val drawing_data_url: String = ""
)

@Serializable
data class SharedNoteDto(
    val id: Int = 0,
    val couple_id: Int = 0,
    val author_user_id: Int = 0,
    val author_name: String? = null,
    val title: String = "",
    val content: String = "",
    val photo_url: String = "",
    val created_at: String = ""
)

@Serializable
data class SharedNotesResponse(
    val notes: List<SharedNoteDto> = emptyList()
)

@Serializable
data class CreateSharedNoteRequest(
    val title: String,
    val content: String = "",
    val photo_url: String = ""
)

// --- Notebooks ---
@Serializable
data class NotebookPageDto(
    val id: Int = 0,
    val notebook_id: Int = 0,
    val couple_id: Int = 0,
    val title: String = "",
    val markdown_content: String = "",
    val updated_at: String = ""
)

@Serializable
data class NotebookDto(
    val id: Int = 0,
    val couple_id: Int = 0,
    val title: String = "",
    val icon: String = "📓",
    val pages: List<NotebookPageDto> = emptyList()
)

@Serializable
data class NotebooksResponse(
    val notebooks: List<NotebookDto> = emptyList()
)

@Serializable
data class CreateNotebookRequest(
    val title: String,
    val icon: String = "📓"
)

@Serializable
data class CreatePageRequest(
    val title: String,
    val markdown_content: String = ""
)

@Serializable
data class UpdatePageRequest(
    val title: String? = null,
    val markdown_content: String? = null
)

// --- Roulettes ---
@Serializable
data class RouletteDto(
    val id: Int = 0,
    val couple_id: Int = 0,
    val name: String = "",
    val options: List<String> = emptyList()
)

@Serializable
data class RoulettesResponse(
    val roulettes: List<RouletteDto> = emptyList()
)

@Serializable
data class RouletteRequest(
    val name: String,
    val options: List<String>
)

@Serializable
data class RouletteSingleResponse(
    val ok: Boolean = true,
    val id: Int = 0,
    val roulette: RouletteDto? = null,
    val deduplicated: Boolean = false,
    val reason: String? = null
)

@Serializable
data class RouletteExportResponse(
    val ok: Boolean = true,
    val format: String = "hifa",
    val filename: String = "",
    val mimeType: String = "application/json; charset=utf-8",
    val content: String = "",
    val count: Int = 0,
    val roulettes: List<RouletteDto> = emptyList()
)

@Serializable
data class RouletteImportFileDto(
    val filename: String,
    val content: String
)

@Serializable
data class RouletteImportPreviewRequest(
    val provider: String = "auto",
    val filename: String? = null,
    val content: String? = null,
    val files: List<RouletteImportFileDto>? = null
)

@Serializable
data class RouletteImportMeta(
    val app: String? = null,
    val fileformat: String? = null,
    val appversion: String? = null,
    val platform: String? = null,
    val colors: List<String> = emptyList()
)

@Serializable
data class RouletteImportItemDto(
    val name: String = "",
    val options: List<String> = emptyList(),
    val valid: Boolean = true,
    val error: String? = null,
    val provider: String = "hifa",
    val sourceFile: String? = null,
    val duplicateOfId: Int? = null,
    val duplicateOfName: String? = null,
    val duplicateKind: String? = null,
    val meta: RouletteImportMeta? = null
)

@Serializable
data class RouletteImportSummaryDto(
    val total: Int = 0,
    val validCount: Int = 0,
    val invalidCount: Int = 0,
    val duplicateCount: Int = 0
)

@Serializable
data class RouletteImportPreviewResponse(
    val ok: Boolean = true,
    val provider: String = "hifa",
    val providersSupported: List<String> = emptyList(),
    val items: List<RouletteImportItemDto> = emptyList(),
    val summary: RouletteImportSummaryDto = RouletteImportSummaryDto()
)

@Serializable
data class RouletteImportCommitItem(
    val included: Boolean = true,
    val name: String,
    val options: List<String>
)

@Serializable
data class RouletteImportCommitRequest(
    val duplicateStrategy: String = "skip",
    val roulettes: List<RouletteImportCommitItem>
)

@Serializable
data class RouletteImportCommitResponse(
    val ok: Boolean = true,
    val duplicateStrategy: String = "skip",
    val createdCount: Int = 0,
    val updatedCount: Int = 0,
    val skippedCount: Int = 0,
    val deduplicated: Boolean = false,
    val roulettes: List<RouletteDto> = emptyList()
)

// --- Plans & Journaling ---
@Serializable
data class PlanMediaDto(
    val url: String = "",
    val type: String = "image",
    val name: String = ""
)

@Serializable
data class PlanDto(
    val id: Int = 0,
    val couple_id: Int? = null,
    val title: String = "",
    val category: String = "Cita",
    val weather: String = "Cualquiera",
    val source: String = "user",
    val selected_for_week: Int = 0,
    val description: String = "",
    val location: String = "",
    val planned_by: String = "",
    val planned_date: String = "",
    val status: String = "pending",
    val rating: Int = 0,
    val journal_text: String = "",
    val mood: String = "",
    val media: List<PlanMediaDto> = emptyList()
)

@Serializable
data class PlansResponse(
    val plans: List<PlanDto> = emptyList()
)

@Serializable
data class PlanUpsertRequest(
    val title: String,
    val category: String = "Cita",
    val weather: String = "Cualquiera",
    val description: String = "",
    val location: String = "",
    val planned_by: String = "",
    val planned_date: String = "",
    val status: String = "pending",
    val rating: Int = 0,
    val journal_text: String = "",
    val mood: String = "",
    val media: List<PlanMediaDto> = emptyList()
)

@Serializable
data class PlanSingleResponse(
    val ok: Boolean = true,
    val id: Int = 0,
    val plan: PlanDto? = null,
    val chosen: PlanDto? = null
)

@Serializable
data class AiPlansResponse(
    val provider: String = "SpiderIA",
    val model: String? = null,
    val plans: List<PlanDto> = emptyList()
)

// --- Menstrual Cycle ---
@Serializable
data class CycleSettingsDto(
    val lastStart: String = "",
    val periodDays: Int = 5,
    val cycleDays: Int = 28,
    val contraceptive_method: String = "pastillas_28",
    val notes: String = "",
    val showCalibrationBanner: Boolean = true,
    val history: List<String> = emptyList()
)

@Serializable
data class UpcomingCycleDto(
    val cycleNumber: Int = 1,
    val periodStart: String = "",
    val periodEnd: String = "",
    val ovulationDate: String = "",
    val fertileStart: String = "",
    val fertileEnd: String = ""
)

@Serializable
data class CycleProjectionsDto(
    val lastStart: String = "",
    val cycleDays: Int = 28,
    val periodDays: Int = 5,
    val nextPeriodStart: String = "",
    val nextPeriodEnd: String = "",
    val ovulationDate: String = "",
    val fertileWindow: String = "",
    val upcomingCycles: List<UpcomingCycleDto> = emptyList()
)

@Serializable
data class CycleAnalysisDto(
    val algorithmActive: Boolean = false,
    val cyclesRecorded: Int = 0,
    val cyclesNeeded: Int = 3,
    val progressPercent: Int = 0,
    val averageCycleDays: Int = 28,
    val averagePeriodDays: Int = 5,
    val standardDeviation: Double = 0.0,
    val regularity: String = "En aprendizaje"
)

@Serializable
data class CycleLogDto(
    val id: Int = 0,
    val couple_id: Int = 0,
    val date: String = "",
    val contraceptive: String = "",
    val intimacy: Int = 0,
    val flow: String = "ninguno",
    val is_period_start: Int = 0,
    val notes: String = ""
)

@Serializable
data class CycleResponse(
    val month: String = "",
    val settings: CycleSettingsDto = CycleSettingsDto(),
    val projections: CycleProjectionsDto = CycleProjectionsDto(),
    val analysis: CycleAnalysisDto = CycleAnalysisDto(),
    val logs: List<CycleLogDto> = emptyList(),
    val todayLog: CycleLogDto? = null
)

@Serializable
data class CycleLogRequest(
    val date: String,
    val contraceptive: String = "",
    val intimacy: Boolean = false,
    val flow: String = "ninguno",
    val is_period_start: Boolean = false,
    val notes: String = ""
)

@Serializable
data class CycleSettingsRequest(
    val contraceptive_method: String,
    val cycleDays: Int,
    val periodDays: Int,
    val lastStart: String,
    val notes: String = "",
    val showCalibrationBanner: Boolean = true,
    val history: List<String> = emptyList()
)

@Serializable
data class CycleCalibrationBannerRequest(
    val showCalibrationBanner: Boolean
)

@Serializable
data class ReceiptOcrManifestDto(
    val architecture: String = "",
    val supportsOcrPagesBbox: Boolean = false,
    val maxPagesPerRequest: Int = 8,
    val recommendedClientEngine: String = "",
    val supportsAiTextRefinement: Boolean = false
)

@Serializable
data class MobileManifestReleaseDto(
    val id: Int = 0,
    val platform: String = "android",
    val channel: String = "stable",
    val versionCode: Int = 0,
    val versionName: String = "",
    val minSupportedVersionCode: Int = 1,
    val mandatory: Boolean = false,
    val apkUrl: String = "",
    val fileName: String = "",
    val sizeBytes: Long = 0L,
    val sha256: String = "",
    val changelog: String = "",
    val source: String = "",
    val publishedAt: String = ""
)

@Serializable
data class MobileManifestAppUpdateDto(
    val checkVersionPath: String = "/api/v1/mobile/version",
    val downloadPath: String = "/api/v1/mobile/download",
    val publishWebhookPath: String = "/api/v1/mobile/releases/publish",
    val githubRepo: String = "",
    val distributionStrategy: String = "",
    val latest: MobileManifestReleaseDto? = null
)

// --- Discovery ---
@Serializable
data class MobileManifestResponse(
    val ok: Boolean = true,
    val schemaVersion: String = "",
    val packageName: String = "",
    val min_supported_android_version: String? = null,
    val min_supported_android_version_code: Int = 1,
    val latest_android_version: String? = null,
    val latest_android_version_code: Int? = null,
    val android_releases_api: String = "",
    val appUpdate: MobileManifestAppUpdateDto? = null,
    val receiptOcr: ReceiptOcrManifestDto? = null
)
