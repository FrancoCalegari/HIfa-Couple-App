package com.example.hifa.franco.calegari.data.model

import kotlinx.serialization.Serializable

@Serializable
data class TransactionDto(
    val id: Int = 0,
    val couple_id: Int = 0,
    val wallet_id: Int = 0,
    val user_id: Int = 0,
    val kind: String = "egreso",
    val scope: String = "compartido",
    val mode: String = "transferencia",
    val category: String = "",
    val amount: Double = 0.0,
    val description: String = "",
    val date: String = "",
    val wallet_name: String? = null,
    val wallet_type: String? = null,
    val user_first_name: String? = null,
    val user_last_name: String? = null
)

@Serializable
data class WalletDto(
    val id: Int = 0,
    val couple_id: Int = 0,
    val name: String = "",
    val type: String = "efectivo",
    val owner_user_id: Int? = null,
    val details: String = "",
    val initial_balance: Double = 0.0,
    val income: Double = 0.0,
    val expense: Double = 0.0,
    val balance: Double = 0.0,
    val transactions: List<TransactionDto> = emptyList()
)

@Serializable
data class RecurringServiceDto(
    val id: Int = 0,
    val couple_id: Int = 0,
    val wallet_id: Int = 0,
    val user_id: Int = 0,
    val name: String = "",
    val category: String = "Servicios y Suscripciones",
    val amount: Double = 0.0,
    val day_of_month: Int = 1,
    val scope: String = "compartido",
    val mode: String = "debito_automatico",
    val description: String = "",
    val active: Int = 1,
    val last_processed_date: String = "",
    val wallet_name: String? = null,
    val wallet_type: String? = null,
    val user_first_name: String? = null
)

@Serializable
data class CategoryTotalDto(
    val kind: String = "egreso",
    val category: String = "",
    val total: Double = 0.0,
    val count: Int = 0
)

@Serializable
data class GlobalAnalyticsDto(
    val totalIncome: Double = 0.0,
    val totalExpense: Double = 0.0,
    val netBalance: Double = 0.0,
    val byCategory: List<CategoryTotalDto> = emptyList()
)

@Serializable
data class EconomyResponse(
    val wallets: List<WalletDto> = emptyList(),
    val transactions: List<TransactionDto> = emptyList(),
    val recurringServices: List<RecurringServiceDto> = emptyList(),
    val globalAnalytics: GlobalAnalyticsDto = GlobalAnalyticsDto()
)

@Serializable
data class WalletRequest(
    val name: String,
    val type: String,
    val owner_user_id: Int? = null,
    val details: String = "",
    val initial_balance: Double = 0.0
)

@Serializable
data class TransactionRequest(
    val wallet_id: Int,
    val user_id: Int? = null,
    val kind: String,
    val scope: String = "compartido",
    val mode: String = "transferencia",
    val category: String,
    val amount: Double,
    val description: String = "",
    val date: String? = null
)

@Serializable
data class RecurringServiceRequest(
    val wallet_id: Int,
    val user_id: Int? = null,
    val name: String,
    val amount: Double,
    val day_of_month: Int,
    val category: String = "Servicios y Suscripciones",
    val scope: String = "compartido",
    val mode: String = "debito_automatico",
    val description: String = "",
    val active: Boolean = true
)

@Serializable
data class ToggleServiceRequest(
    val active: Boolean
)

@Serializable
data class ProcessDebitsResponse(
    val ok: Boolean = true,
    val applied: Int = 0
)
