package com.example.hifa.franco.calegari.data.model

import kotlinx.serialization.Serializable

@Serializable
data class DashboardPersonDto(
    val first_name: String = "",
    val avatar_url: String = "",
    val tastes: TastesDto = TastesDto()
)

@Serializable
data class DashboardTaskDto(
    val id: Int = 0,
    val title: String = "",
    val priority: String = "media",
    val due_datetime: String = ""
)

@Serializable
data class DashboardEventDto(
    val id: Int = 0,
    val title: String = "",
    val start_datetime: String = ""
)

@Serializable
data class DashboardGoalDto(
    val id: Int = 0,
    val title: String = "",
    val goal_type: String = "monetary",
    val current_value: Double = 0.0,
    val target_value: Double = 1.0
)

@Serializable
data class DashboardCapsuleDto(
    val title: String = "",
    val unlock_at: String = ""
)

@Serializable
data class DashboardWeekPlanDto(
    val title: String = "",
    val category: String = ""
)

@Serializable
data class DashboardResponse(
    val days_together: Int = 0,
    val relationship_start: String = "",
    val motto: String = "",
    val balance: Double = 0.0,
    val month_expense: Double = 0.0,
    val streak_count: Int = 0,
    val longest_streak: Int = 0,
    val answered_today: Int = 0,
    val pending_tasks: List<DashboardTaskDto> = emptyList(),
    val upcoming_events: List<DashboardEventDto> = emptyList(),
    val active_goals: List<DashboardGoalDto> = emptyList(),
    val pending_cravings: Int = 0,
    val next_capsule: DashboardCapsuleDto? = null,
    val week_plan: DashboardWeekPlanDto? = null,
    val next_period: String = "",
    val me: DashboardPersonDto = DashboardPersonDto(),
    val partner: DashboardPersonDto = DashboardPersonDto()
)
