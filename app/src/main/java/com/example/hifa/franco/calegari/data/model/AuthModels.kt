package com.example.hifa.franco.calegari.data.model

import kotlinx.serialization.Serializable

@Serializable
data class LoginRequest(
    val email: String,
    val password: String
)

@Serializable
data class RegisterRequest(
    val first_name: String,
    val last_name: String,
    val age: Int,
    val email: String,
    val password: String,
    val avatar_url: String? = null
)

@Serializable
data class AuthResponse(
    val token: String = "",
    val user: UserDto? = null
)

@Serializable
data class TastesDto(
    val shirt_size: String = "",
    val pants_size: String = "",
    val shoe_size: String = "",
    val coat_size: String = "",
    val favorite_food: String = "",
    val favorite_flowers: String = "",
    val favorite_brands: String = "",
    val favorite_series_movies: String = "",
    val favorite_color: String = "",
    val favorite_weather: String = "",
    val favorite_plan: String = "",
    val additional_tastes: String = ""
)

@Serializable
data class UserDto(
    val id: Int = 0,
    val first_name: String = "",
    val last_name: String = "",
    val age: Int = 18,
    val email: String = "",
    val avatar_url: String = "",
    val couple_id: Int? = null,
    val pair_code: String = "",
    val role: String = "user",
    val theme: String = "system",
    val language: String = "es",
    val currency: String = "ARS",
    val notifications_enabled: Int = 1,
    val profile_completed: Int = 0,
    val tastes: TastesDto = TastesDto()
)

@Serializable
data class SharedInfoDto(
    val motto: String = ""
)

@Serializable
data class CoupleDto(
    val id: Int = 0,
    val user1_id: Int? = null,
    val user2_id: Int? = null,
    val relationship_start: String = "",
    val shared_info: SharedInfoDto = SharedInfoDto(),
    val streak_count: Int = 0,
    val longest_streak: Int = 0,
    val last_streak_date: String = "",
    val streak_recoveries_left: Int = 3,
    val streak_recovery_month: String = ""
)

@Serializable
data class NotificationDto(
    val id: Int = 0,
    val couple_id: Int = 0,
    val target_user_id: Int? = null,
    val title: String = "",
    val body: String = "",
    val type: String = "info",
    val read: Int = 0,
    val created_at: String = ""
)

@Serializable
data class MeResponse(
    val user: UserDto = UserDto(),
    val partner: UserDto? = null,
    val couple: CoupleDto? = null,
    val notifications: List<NotificationDto> = emptyList()
)

@Serializable
data class PairCodeResponse(
    val pair_code: String = ""
)

@Serializable
data class CoupleLinkRequest(
    val code: String
)

@Serializable
data class CoupleLinkResponse(
    val ok: Boolean = false,
    val couple_id: Int = 0
)

@Serializable
data class CoupleProfileRequest(
    val relationship_start: String,
    val shared_info: SharedInfoDto,
    val my_tastes: TastesDto
)

@Serializable
data class CoupleProfileResponse(
    val ok: Boolean = false,
    val profiles_ready: Boolean = false
)

@Serializable
data class UserSettingsRequest(
    val first_name: String,
    val last_name: String,
    val age: Int,
    val email: String,
    val theme: String,
    val language: String,
    val currency: String,
    val notifications_enabled: Boolean,
    val avatar_url: String? = null,
    val new_password: String? = null
)

@Serializable
data class UserSettingsResponse(
    val ok: Boolean = false,
    val user: UserDto = UserDto(),
    val token: String? = null
)

@Serializable
data class UploadRequest(
    val filename: String,
    val dataUrl: String
)

@Serializable
data class UploadResponse(
    val url: String = "",
    val localUrl: String = ""
)

@Serializable
data class OkResponse(
    val ok: Boolean = true,
    val id: Int? = null
)

@Serializable
data class ErrorResponse(
    val error: String = "Error desconocido"
)
