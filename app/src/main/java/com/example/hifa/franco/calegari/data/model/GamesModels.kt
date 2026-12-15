package com.example.hifa.franco.calegari.data.model

import kotlinx.serialization.Serializable

@Serializable
data class KamasutraRarityMetaDto(
    val key: String = "common",
    val label: String = "Común",
    val order: Int = 1,
    val color: String = "#94a3b8"
)

@Serializable
data class DiceRarityWeightsDto(
    val common: Int = 0,
    val rare: Int = 0,
    val epic: Int = 0,
    val legendary: Int = 0
)

@Serializable
data class KamasutraDiceTablesDto(
    val oneDie: Map<String, DiceRarityWeightsDto> = emptyMap(),
    val twoDice: Map<String, DiceRarityWeightsDto> = emptyMap()
)

@Serializable
data class KamasutraCollectionStatsDto(
    val totalPoses: Int = 20,
    val unlockedCount: Int = 0,
    val completedPosesCount: Int = 0,
    val favoritePosesCount: Int = 0,
    val totalRolls: Int = 0
)

@Serializable
data class KamasutraPoseDto(
    val key: String = "",
    val name: String = "",
    val sanskritName: String = "",
    val rarity: String = "common",
    val rating: Double = 7.0,
    val durationMin: Int = 5,
    val durationMax: Int = 10,
    val durationMinutes: Int = 8,
    val durationLabel: String = "5 – 10 min",
    val difficulty: String = "Básica",
    val vibe: String = "",
    val summary: String = "",
    val instructions: String = "",
    val rarityLabel: String = "Común",
    val rarityColor: String = "#94a3b8",
    val unlocked: Boolean = false,
    val timesRolled: Int = 0,
    val isFavorite: Boolean = false,
    val completedCount: Int = 0,
    val lastRolledAt: String = ""
)

@Serializable
data class KamasutraRollDto(
    val id: Int = 0,
    val coupleId: Int = 0,
    val userId: Int = 0,
    val rolledByName: String = "",
    val gameType: String = "kamasutra_dice",
    val diceCount: Int = 1,
    val diceValues: List<Int> = emptyList(),
    val diceValue: Int = 1,
    val rarity: String = "common",
    val rarityLabel: String = "Común",
    val poseKey: String = "",
    val poseName: String = "",
    val durationMinutes: Int = 8,
    val liked: Boolean = false,
    val completed: Boolean = false,
    val createdAt: String = "",
    val pose: KamasutraPoseDto? = null
)

@Serializable
data class KamasutraGamesResponse(
    val ok: Boolean = true,
    val rarities: List<KamasutraRarityMetaDto> = emptyList(),
    val diceTables: KamasutraDiceTablesDto = KamasutraDiceTablesDto(),
    val collectionStats: KamasutraCollectionStatsDto = KamasutraCollectionStatsDto(),
    val poses: List<KamasutraPoseDto> = emptyList(),
    val rolls: List<KamasutraRollDto> = emptyList()
)

@Serializable
data class RollKamasutraRequest(
    val diceCount: Int = 1
)

@Serializable
data class RollKamasutraResponse(
    val ok: Boolean = true,
    val diceCount: Int = 1,
    val diceValues: List<Int> = emptyList(),
    val diceValue: Int = 1,
    val rarity: String = "common",
    val rarityLabel: String = "Común",
    val probabilities: DiceRarityWeightsDto = DiceRarityWeightsDto(),
    val pose: KamasutraPoseDto? = null,
    val roll: KamasutraRollDto? = null,
    val rarities: List<KamasutraRarityMetaDto> = emptyList(),
    val diceTables: KamasutraDiceTablesDto = KamasutraDiceTablesDto(),
    val collectionStats: KamasutraCollectionStatsDto = KamasutraCollectionStatsDto(),
    val poses: List<KamasutraPoseDto> = emptyList(),
    val rolls: List<KamasutraRollDto> = emptyList()
)

@Serializable
data class UpdateKamasutraRollRequest(
    val liked: Boolean? = null,
    val completed: Boolean? = null
)

@Serializable
data class UpdateKamasutraRollResponse(
    val ok: Boolean = true,
    val roll: KamasutraRollDto? = null,
    val rarities: List<KamasutraRarityMetaDto> = emptyList(),
    val diceTables: KamasutraDiceTablesDto = KamasutraDiceTablesDto(),
    val collectionStats: KamasutraCollectionStatsDto = KamasutraCollectionStatsDto(),
    val poses: List<KamasutraPoseDto> = emptyList(),
    val rolls: List<KamasutraRollDto> = emptyList()
)

@Serializable
data class DeleteKamasutraRollResponse(
    val ok: Boolean = true,
    val id: Int = 0,
    val rarities: List<KamasutraRarityMetaDto> = emptyList(),
    val diceTables: KamasutraDiceTablesDto = KamasutraDiceTablesDto(),
    val collectionStats: KamasutraCollectionStatsDto = KamasutraCollectionStatsDto(),
    val poses: List<KamasutraPoseDto> = emptyList(),
    val rolls: List<KamasutraRollDto> = emptyList()
)
