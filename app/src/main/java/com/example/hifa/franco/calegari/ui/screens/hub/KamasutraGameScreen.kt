package com.example.hifa.franco.calegari.ui.screens.hub

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.hifa.franco.calegari.core.network.ApiResult
import com.example.hifa.franco.calegari.data.model.DiceRarityWeightsDto
import com.example.hifa.franco.calegari.data.model.KamasutraCollectionStatsDto
import com.example.hifa.franco.calegari.data.model.KamasutraDiceTablesDto
import com.example.hifa.franco.calegari.data.model.KamasutraPoseDto
import com.example.hifa.franco.calegari.data.model.KamasutraRollDto
import com.example.hifa.franco.calegari.data.repository.HifaRepository
import com.example.hifa.franco.calegari.ui.components.ConfirmDeleteDialog
import com.example.hifa.franco.calegari.ui.components.HifaErrorBanner
import com.example.hifa.franco.calegari.ui.components.HifaLoadingBox
import com.example.hifa.franco.calegari.ui.theme.HifaSuccess
import com.example.hifa.franco.calegari.ui.theme.HifaTheme
import com.example.hifa.franco.calegari.ui.theme.HifaWarning
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private class KamasutraSoundPlayer {
    private val generator: android.media.ToneGenerator? = runCatching {
        android.media.ToneGenerator(android.media.AudioManager.STREAM_MUSIC, 60)
    }.getOrNull()

    fun playRoll(rare: Boolean) {
        runCatching {
            val tone = if (rare) {
                android.media.ToneGenerator.TONE_PROP_BEEP2
            } else {
                android.media.ToneGenerator.TONE_PROP_BEEP
            }
            generator?.startTone(tone, if (rare) 240 else 120)
        }
    }

    fun playTimerDone() {
        runCatching {
            generator?.startTone(android.media.ToneGenerator.TONE_PROP_ACK, 320)
        }
    }

    fun release() {
        runCatching { generator?.release() }
    }
}

data class KamasutraGameUiState(
    val isLoading: Boolean = true,
    val isRolling: Boolean = false,
    val error: String? = null,
    val selectedTab: Int = 0,
    val diceCount: Int = 1,
    val displayedDice: List<Int> = listOf(6),
    val lastDiceTotal: Int? = null,
    val lastProbabilities: DiceRarityWeightsDto? = null,
    val diceTables: KamasutraDiceTablesDto = KamasutraDiceTablesDto(),
    val stats: KamasutraCollectionStatsDto = KamasutraCollectionStatsDto(),
    val poses: List<KamasutraPoseDto> = emptyList(),
    val rolls: List<KamasutraRollDto> = emptyList(),
    val activePose: KamasutraPoseDto? = null,
    val activeRollId: Int? = null,
    val timerTotalSeconds: Int = 480,
    val timerRemainingSeconds: Int = 480,
    val timerRunning: Boolean = false,
    val timerFinished: Boolean = false,
    val soundEnabled: Boolean = true,
    val showProbabilityTable: Boolean = false,
    val rarityFilter: String = "all",
    val statusFilter: String = "all",
    val detailPose: KamasutraPoseDto? = null,
    val confirmDeleteRoll: KamasutraRollDto? = null
)

@Composable
fun KamasutraGameScreen(
    repo: HifaRepository,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var state by remember { mutableStateOf(KamasutraGameUiState()) }

    val soundPlayer = remember { KamasutraSoundPlayer() }
    DisposableEffect(Unit) {
        onDispose { soundPlayer.release() }
    }

    fun syncActiveRollFromList(rolls: List<KamasutraRollDto>, poses: List<KamasutraPoseDto>) {
        val currentRollId = state.activeRollId
        if (currentRollId != null) {
            val matched = rolls.firstOrNull { it.id == currentRollId }
            if (matched != null) {
                val pose = poses.firstOrNull { it.key == matched.poseKey } ?: matched.pose ?: state.activePose
                state = state.copy(activePose = pose)
                return
            }
        }
        if (state.activePose == null && rolls.isNotEmpty()) {
            val latest = rolls.first()
            val pose = poses.firstOrNull { it.key == latest.poseKey } ?: latest.pose
            if (pose != null) {
                val secs = (latest.durationMinutes.takeIf { it > 0 } ?: pose.durationMinutes.coerceAtLeast(1)) * 60
                val table = if (latest.diceCount == 2) state.diceTables.twoDice else state.diceTables.oneDie
                state = state.copy(
                    diceCount = latest.diceCount,
                    displayedDice = latest.diceValues.ifEmpty { listOf(latest.diceValue.coerceIn(1, 6)) },
                    lastDiceTotal = latest.diceValue,
                    lastProbabilities = table[latest.diceValue.toString()],
                    activePose = pose,
                    activeRollId = latest.id,
                    timerTotalSeconds = secs,
                    timerRemainingSeconds = secs,
                    timerRunning = false,
                    timerFinished = false
                )
            }
        }
    }

    fun loadGame() {
        scope.launch {
            state = state.copy(isLoading = true, error = null)
            when (val res = repo.getKamasutraGame()) {
                is ApiResult.Success -> {
                    val data = res.data
                    state = state.copy(
                        isLoading = false,
                        error = null,
                        diceTables = data.diceTables,
                        stats = data.collectionStats,
                        poses = data.poses,
                        rolls = data.rolls
                    )
                    syncActiveRollFromList(data.rolls, data.poses)
                }

                is ApiResult.Error -> {
                    state = state.copy(isLoading = false, error = res.message)
                }
            }
        }
    }

    LaunchedEffect(Unit) { loadGame() }

    // Countdown timer loop (no Handler/TimerTask leaks)
    LaunchedEffect(state.timerRunning, state.activePose?.key) {
        if (!state.timerRunning) return@LaunchedEffect
        while (state.timerRunning && state.timerRemainingSeconds > 0) {
            delay(1.seconds)
            val next = (state.timerRemainingSeconds - 1).coerceAtLeast(0)
            if (next == 0) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                if (state.soundEnabled) soundPlayer.playTimerDone()
                state = state.copy(
                    timerRemainingSeconds = 0,
                    timerRunning = false,
                    timerFinished = true
                )
            } else {
                state = state.copy(timerRemainingSeconds = next)
            }
        }
    }

    fun performRoll() {
        if (state.isRolling) return
        val count = state.diceCount
        scope.launch {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            state = state.copy(isRolling = true, error = null, timerRunning = false, timerFinished = false)

            val apiDeferred = async { repo.rollKamasutraDice(count) }

            // Mantener el giro 3D fluido al menos 720ms antes de aterrizar en la cara real
            delay(720.milliseconds)

            when (val res = apiDeferred.await()) {
                is ApiResult.Success -> {
                    val data = res.data
                    val resolvedPose = data.poses.firstOrNull { it.key == data.pose?.key }
                        ?: data.pose
                        ?: data.roll?.pose
                    val durationSecs = ((resolvedPose?.durationMinutes ?: data.roll?.durationMinutes ?: 8)
                        .coerceAtLeast(1)) * 60

                    if (state.soundEnabled) {
                        soundPlayer.playRoll(rare = data.rarity == "legendary" || data.rarity == "epic")
                    }

                    state = state.copy(
                        isRolling = false,
                        error = null,
                        diceCount = data.diceCount,
                        displayedDice = data.diceValues.ifEmpty { listOf(data.diceValue.coerceIn(1, 6)) },
                        lastDiceTotal = data.diceValue,
                        lastProbabilities = data.probabilities,
                        diceTables = data.diceTables.takeIf { it.oneDie.isNotEmpty() || it.twoDice.isNotEmpty() }
                            ?: state.diceTables,
                        stats = data.collectionStats,
                        poses = data.poses.ifEmpty { state.poses },
                        rolls = data.rolls.ifEmpty { state.rolls },
                        activePose = resolvedPose,
                        activeRollId = data.roll?.id,
                        timerTotalSeconds = durationSecs,
                        timerRemainingSeconds = durationSecs,
                        timerRunning = false,
                        timerFinished = false
                    )
                }

                is ApiResult.Error -> {
                    state = state.copy(isRolling = false, error = res.message)
                }
            }
        }
    }

    fun toggleRollFlags(roll: KamasutraRollDto, liked: Boolean? = null, completed: Boolean? = null) {
        scope.launch {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            when (val res = repo.updateKamasutraRoll(roll.id, liked = liked, completed = completed)) {
                is ApiResult.Success -> {
                    val d = res.data
                    state = state.copy(
                        stats = d.collectionStats,
                        poses = d.poses.ifEmpty { state.poses },
                        rolls = d.rolls,
                        error = null
                    )
                    syncActiveRollFromList(d.rolls, state.poses)
                }

                is ApiResult.Error -> {
                    state = state.copy(error = res.message)
                }
            }
        }
    }

    fun deleteRoll(roll: KamasutraRollDto) {
        scope.launch {
            state = state.copy(confirmDeleteRoll = null)
            when (val res = repo.deleteKamasutraRoll(roll.id)) {
                is ApiResult.Success -> {
                    val d = res.data
                    val clearedActiveRoll = if (state.activeRollId == roll.id) null else state.activeRollId
                    state = state.copy(
                        stats = d.collectionStats,
                        poses = d.poses.ifEmpty { state.poses },
                        rolls = d.rolls,
                        activeRollId = clearedActiveRoll,
                        error = null
                    )
                }

                is ApiResult.Error -> {
                    state = state.copy(error = res.message)
                }
            }
        }
    }

    KamasutraGameContent(
        state = state,
        onBack = onBack,
        onRefresh = ::loadGame,
        onToggleSound = { state = state.copy(soundEnabled = !state.soundEnabled) },
        onSelectTab = { state = state.copy(selectedTab = it) },
        onSelectDiceCount = { newCount ->
            val currentFaces = if (newCount == 2) {
                listOf(state.displayedDice.firstOrNull() ?: 4, 6)
            } else {
                listOf(state.displayedDice.firstOrNull() ?: 6)
            }
            state = state.copy(diceCount = newCount, displayedDice = currentFaces)
        },
        onRoll = ::performRoll,
        onToggleProbabilityTable = { state = state.copy(showProbabilityTable = !state.showProbabilityTable) },
        onToggleTimer = {
            if (state.timerRemainingSeconds == 0) {
                state = state.copy(
                    timerRemainingSeconds = state.timerTotalSeconds,
                    timerRunning = true,
                    timerFinished = false
                )
            } else {
                state = state.copy(timerRunning = !state.timerRunning, timerFinished = false)
            }
        },
        onAddFiveMinutes = {
            state = state.copy(
                timerTotalSeconds = state.timerTotalSeconds + 300,
                timerRemainingSeconds = state.timerRemainingSeconds + 300,
                timerFinished = false
            )
        },
        onResetTimer = {
            val baseSecs = ((state.activePose?.durationMinutes ?: 8).coerceAtLeast(1)) * 60
            state = state.copy(
                timerTotalSeconds = baseSecs,
                timerRemainingSeconds = baseSecs,
                timerRunning = false,
                timerFinished = false
            )
        },
        onToggleFavorite = { roll -> toggleRollFlags(roll, liked = !roll.liked) },
        onToggleCompleted = { roll -> toggleRollFlags(roll, completed = !roll.completed) },
        onRequestDeleteRoll = { roll -> state = state.copy(confirmDeleteRoll = roll) },
        onDismissDeleteRoll = { state = state.copy(confirmDeleteRoll = null) },
        onConfirmDeleteRoll = { roll -> deleteRoll(roll) },
        onSelectRarityFilter = { state = state.copy(rarityFilter = it) },
        onSelectStatusFilter = { state = state.copy(statusFilter = it) },
        onOpenPoseDetail = { state = state.copy(detailPose = it) },
        onDismissPoseDetail = { state = state.copy(detailPose = null) },
        onPracticePose = { pose, linkedRollId ->
            val secs = pose.durationMinutes.coerceAtLeast(1) * 60
            state = state.copy(
                selectedTab = 0,
                detailPose = null,
                activePose = pose,
                activeRollId = linkedRollId,
                timerTotalSeconds = secs,
                timerRemainingSeconds = secs,
                timerRunning = false,
                timerFinished = false
            )
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KamasutraGameContent(
    state: KamasutraGameUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onToggleSound: () -> Unit,
    onSelectTab: (Int) -> Unit,
    onSelectDiceCount: (Int) -> Unit,
    onRoll: () -> Unit,
    onToggleProbabilityTable: () -> Unit,
    onToggleTimer: () -> Unit,
    onAddFiveMinutes: () -> Unit,
    onResetTimer: () -> Unit,
    onToggleFavorite: (KamasutraRollDto) -> Unit,
    onToggleCompleted: (KamasutraRollDto) -> Unit,
    onRequestDeleteRoll: (KamasutraRollDto) -> Unit,
    onDismissDeleteRoll: () -> Unit,
    onConfirmDeleteRoll: (KamasutraRollDto) -> Unit,
    onSelectRarityFilter: (String) -> Unit,
    onSelectStatusFilter: (String) -> Unit,
    onOpenPoseDetail: (KamasutraPoseDto) -> Unit,
    onDismissPoseDetail: () -> Unit,
    onPracticePose: (KamasutraPoseDto, Int?) -> Unit
) {
    val activeRoll = remember(state.rolls, state.activeRollId) {
        state.activeRollId?.let { id -> state.rolls.firstOrNull { it.id == id } }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Juegos+",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${state.stats.unlockedCount}/${state.stats.totalPoses} poses desbloqueadas",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
                    }
                },
                actions = {
                    IconButton(onClick = onToggleSound) {
                        Icon(
                            imageVector = if (state.soundEnabled) {
                                Icons.AutoMirrored.Rounded.VolumeUp
                            } else {
                                Icons.AutoMirrored.Rounded.VolumeOff
                            },
                            contentDescription = if (state.soundEnabled) "Silenciar sonidos" else "Activar sonidos"
                        )
                    }
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Actualizar")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            state.error?.let { err ->
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    HifaErrorBanner(err)
                }
            }

            CollectionStatsStrip(
                stats = state.stats,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )

            SecondaryTabRow(selectedTabIndex = state.selectedTab) {
                Tab(
                    selected = state.selectedTab == 0,
                    onClick = { onSelectTab(0) },
                    text = { Text("Dados", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    icon = { Icon(Icons.Rounded.Casino, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
                Tab(
                    selected = state.selectedTab == 1,
                    onClick = { onSelectTab(1) },
                    text = { Text("Colección", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    icon = { Icon(Icons.Rounded.GridView, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
                Tab(
                    selected = state.selectedTab == 2,
                    onClick = { onSelectTab(2) },
                    text = { Text("Historial", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    icon = { Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
            }

            if (state.isLoading && state.poses.isEmpty()) {
                HifaLoadingBox()
            } else {
                when (state.selectedTab) {
                    0 -> KamasutraDiceTab(
                        state = state,
                        activeRoll = activeRoll,
                        onSelectDiceCount = onSelectDiceCount,
                        onRoll = onRoll,
                        onToggleProbabilityTable = onToggleProbabilityTable,
                        onToggleTimer = onToggleTimer,
                        onAddFiveMinutes = onAddFiveMinutes,
                        onResetTimer = onResetTimer,
                        onToggleFavorite = onToggleFavorite,
                        onToggleCompleted = onToggleCompleted
                    )

                    1 -> KamasutraCollectionTab(
                        poses = state.poses,
                        rarityFilter = state.rarityFilter,
                        statusFilter = state.statusFilter,
                        onSelectRarityFilter = onSelectRarityFilter,
                        onSelectStatusFilter = onSelectStatusFilter,
                        onSelectPose = onOpenPoseDetail
                    )

                    else -> KamasutraHistoryTab(
                        rolls = state.rolls,
                        poses = state.poses,
                        onToggleFavorite = onToggleFavorite,
                        onToggleCompleted = onToggleCompleted,
                        onRequestDelete = onRequestDeleteRoll,
                        onPracticeRoll = { roll, pose -> onPracticePose(pose, roll.id) },
                        onGoToDice = { onSelectTab(0) }
                    )
                }
            }
        }
    }

    state.detailPose?.let { pose ->
        PoseDetailDialog(
            pose = pose,
            onDismiss = onDismissPoseDetail,
            onPractice = { onPracticePose(pose, null) }
        )
    }

    state.confirmDeleteRoll?.let { roll ->
        ConfirmDeleteDialog(
            title = "Eliminar tirada",
            message = "¿Querés borrar \"${roll.poseName}\" del historial de tiradas?",
            onConfirm = { onConfirmDeleteRoll(roll) },
            onDismiss = onDismissDeleteRoll
        )
    }
}

@Composable
private fun CollectionStatsStrip(
    stats: KamasutraCollectionStatsDto,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp, horizontal = 8.dp)
        ) {
            StatPill(value = "${stats.unlockedCount}/${stats.totalPoses}", label = "Poses")
            StatPill(value = stats.completedPosesCount.toString(), label = "Completadas")
            StatPill(value = stats.favoritePosesCount.toString(), label = "Favoritas")
            StatPill(value = stats.totalRolls.toString(), label = "Tiradas")
        }
    }
}

@Composable
private fun StatPill(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KamasutraDiceTab(
    state: KamasutraGameUiState,
    activeRoll: KamasutraRollDto?,
    onSelectDiceCount: (Int) -> Unit,
    onRoll: () -> Unit,
    onToggleProbabilityTable: () -> Unit,
    onToggleTimer: () -> Unit,
    onAddFiveMinutes: () -> Unit,
    onResetTimer: () -> Unit,
    onToggleFavorite: (KamasutraRollDto) -> Unit,
    onToggleCompleted: (KamasutraRollDto) -> Unit
) {
    val activeVisuals = state.activePose?.let { kamasutraRarityVisuals(it.rarity) }
    val listState = rememberLazyListState()

    // Garantizar que al lanzar o al aterrizar el resultado los dados 3D queden visibles arriba
    LaunchedEffect(state.isRolling, state.activeRollId) {
        if (state.isRolling || state.activeRollId != null) {
            listState.animateScrollToItem(0)
        }
    }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "dice_stage", contentType = "dice_stage") {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp)
                ) {
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier
                            .widthIn(max = 320.dp)
                            .fillMaxWidth()
                    ) {
                        SegmentedButton(
                            selected = state.diceCount == 1,
                            onClick = { onSelectDiceCount(1) },
                            enabled = !state.isRolling,
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                        ) {
                            Text("1 Dado", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        SegmentedButton(
                            selected = state.diceCount == 2,
                            onClick = { onSelectDiceCount(2) },
                            enabled = !state.isRolling,
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                        ) {
                            Text("2 Dados", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    // Bandeja superior de mesa 3D: muestra los dados de frente con el resultado que salió
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
                        border = BorderStroke(
                            width = 1.dp,
                            color = (activeVisuals?.primary ?: MaterialTheme.colorScheme.outline).copy(alpha = 0.28f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .clickable(enabled = !state.isRolling, onClick = onRoll)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp, horizontal = 8.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                val diceFaces = if (state.diceCount == 2) {
                                    listOf(
                                        state.displayedDice.getOrElse(0) { 4 },
                                        state.displayedDice.getOrElse(1) { 6 }
                                    )
                                } else {
                                    listOf(state.displayedDice.firstOrNull() ?: 6)
                                }
                                diceFaces.forEachIndexed { idx, face ->
                                    key(idx) {
                                        KamasutraDiceCube(
                                            value = face,
                                            rolling = state.isRolling,
                                            diceIndex = idx,
                                            size = if (state.diceCount == 2) 120.dp else 136.dp,
                                            accentColor = activeVisuals?.primary ?: MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }

                            state.lastDiceTotal?.let { total ->
                                val breakdown = if (state.displayedDice.size > 1) {
                                    "Salió ${state.displayedDice.joinToString(" + ")} = $total"
                                } else {
                                    "Salió $total"
                                }
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                                ) {
                                    Text(
                                        text = if (state.isRolling) "Girando..." else breakdown,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }

                    Button(
                        onClick = onRoll,
                        enabled = !state.isRolling,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .widthIn(max = 320.dp)
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                    ) {
                        if (state.isRolling) {
                            CircularProgressIndicator(
                                strokeWidth = 2.5.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("Lanzando...", fontWeight = FontWeight.SemiBold)
                        } else {
                            Icon(Icons.Rounded.Casino, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (state.diceCount == 2) "Lanzar 2 dados" else "Lanzar dado",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    state.lastProbabilities?.let { probs ->
                        ProbabilityBarSection(weights = probs)
                    }

                    TextButton(
                        onClick = onToggleProbabilityTable,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier.widthIn(max = 320.dp)
                    ) {
                        Text(
                            text = if (state.showProbabilityTable) {
                                "Ocultar probabilidades"
                            } else {
                                "Tabla de probabilidades (${if (state.diceCount == 2) "2D" else "1D"})"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = if (state.showProbabilityTable) {
                                Icons.Rounded.ExpandLess
                            } else {
                                Icons.Rounded.ExpandMore
                            },
                            contentDescription = null
                        )
                    }

                    AnimatedVisibility(visible = state.showProbabilityTable) {
                        val table = if (state.diceCount == 2) {
                            state.diceTables.twoDice
                        } else {
                            state.diceTables.oneDie
                        }
                        DiceProbabilityTable(
                            table = table,
                            highlightedValue = state.lastDiceTotal?.toString()
                        )
                    }
                }
            }
        }

        if (state.activePose != null) {
            item(key = "active_pose_${state.activePose.key}", contentType = "active_pose") {
                ActivePoseCard(
                    pose = state.activePose,
                    activeRoll = activeRoll,
                    timerTotalSeconds = state.timerTotalSeconds,
                    timerRemainingSeconds = state.timerRemainingSeconds,
                    timerRunning = state.timerRunning,
                    timerFinished = state.timerFinished,
                    onToggleTimer = onToggleTimer,
                    onAddFiveMinutes = onAddFiveMinutes,
                    onResetTimer = onResetTimer,
                    onToggleFavorite = onToggleFavorite,
                    onToggleCompleted = onToggleCompleted
                )
            }
        } else {
            item(key = "empty_pose_prompt", contentType = "empty_prompt") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = "Lanzá el dado para revelar una postura",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Números más altos aumentan la probabilidad de sacar cartas Épicas o Legendarias.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProbabilityBarSection(weights: DiceRarityWeightsDto) {
    val total = (weights.common + weights.rare + weights.epic + weights.legendary).coerceAtLeast(1)
    val isDark = isHifaDarkSurface()
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val segments = listOf(
        Triple("common", "Común", weights.common),
        Triple("rare", "Raro", weights.rare),
        Triple("epic", "Épico", weights.epic),
        Triple("legendary", "Leg.", weights.legendary)
    )

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .drawWithCache {
                    val barWidth = this.size.width
                    val coloredRects = buildList<Triple<Color, Float, Float>> {
                        var cursorX = 0f
                        segments.forEach { (rarityKey, _, pct) ->
                            if (pct > 0) {
                                val segW = barWidth * (pct.toFloat() / total.toFloat())
                                add(Triple(kamasutraRarityVisuals(rarityKey).primary, cursorX, segW))
                                cursorX += segW
                            }
                        }
                    }
                    onDrawBehind {
                        drawRect(color = trackColor)
                        coloredRects.forEach { (color, x, w) ->
                            drawRect(
                                color = color,
                                topLeft = Offset(x, 0f),
                                size = Size(w, size.height)
                            )
                        }
                    }
                }
        )
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            segments.forEach { (rarityKey, shortLabel, pct) ->
                val vis = kamasutraRarityVisuals(rarityKey)
                Text(
                    text = "$shortLabel $pct%",
                    style = MaterialTheme.typography.labelSmall,
                    color = vis.badgeContent(isDark),
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun DiceProbabilityTable(
    table: Map<String, DiceRarityWeightsDto>,
    highlightedValue: String?
) {
    if (table.isEmpty()) return
    val sorted = remember(table) {
        table.entries.sortedBy { it.key.toIntOrNull() ?: 99 }
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text("Dado", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.9f))
            Text("Común", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text("Raro", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text("Épico", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text("Leg.", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        }
        HorizontalDivider()
        sorted.forEach { (diceKey, w) ->
            val isHighlighted = diceKey == highlightedValue
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isHighlighted) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                } else {
                    Color.Transparent
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = diceKey,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isHighlighted) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier.weight(0.9f)
                    )
                    Text("${w.common}%", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                    Text("${w.rare}%", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                    Text("${w.epic}%", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                    Text("${w.legendary}%", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ActivePoseCard(
    pose: KamasutraPoseDto,
    activeRoll: KamasutraRollDto?,
    timerTotalSeconds: Int,
    timerRemainingSeconds: Int,
    timerRunning: Boolean,
    timerFinished: Boolean,
    onToggleTimer: () -> Unit,
    onAddFiveMinutes: () -> Unit,
    onResetTimer: () -> Unit,
    onToggleFavorite: (KamasutraRollDto) -> Unit,
    onToggleCompleted: (KamasutraRollDto) -> Unit
) {
    val visuals = kamasutraRarityVisuals(pose.rarity)
    val isDark = isHifaDarkSurface()

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, visuals.primary.copy(alpha = 0.55f))
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            // Badges row: rarity + rating + difficulty
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                RarityBadge(rarity = pose.rarity, labelOverride = pose.rarityLabel.ifBlank { visuals.label })

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Star,
                            contentDescription = null,
                            tint = HifaWarning,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = String.format(Locale.US, "%.1f", pose.rating),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(Modifier.weight(1f))

                Text(
                    text = pose.difficulty,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Pose vector artwork frame
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.55f else 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                KamasutraPoseIllustration(
                    poseKey = pose.key,
                    rarity = pose.rarity,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }

            // Title + Sanskrit + Vibe
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = pose.name,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                val subtitle = buildString {
                    if (pose.sanskritName.isNotBlank()) append(pose.sanskritName)
                    if (pose.vibe.isNotBlank()) {
                        if (isNotEmpty()) append(" • ")
                        append(pose.vibe)
                    }
                }
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        fontStyle = FontStyle.Italic,
                        color = visuals.badgeContent(isDark)
                    )
                }
            }

            if (pose.summary.isNotBlank()) {
                Text(
                    text = pose.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // Instructions card
            if (pose.instructions.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Text(
                            text = "Cómo disfrutarla",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = pose.instructions,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Countdown Timer Card
            PoseTimerCard(
                durationLabel = pose.durationLabel,
                totalSeconds = timerTotalSeconds,
                remainingSeconds = timerRemainingSeconds,
                isRunning = timerRunning,
                isFinished = timerFinished,
                accentColor = visuals.primary,
                onToggleTimer = onToggleTimer,
                onAddFiveMinutes = onAddFiveMinutes,
                onResetTimer = onResetTimer
            )

            // Action Buttons (linked to a saved roll)
            activeRoll?.let { roll ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (roll.liked) {
                        FilledTonalButton(
                            onClick = { onToggleFavorite(roll) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.Favorite, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Favorita", maxLines = 1)
                        }
                    } else {
                        OutlinedButton(
                            onClick = { onToggleFavorite(roll) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.FavoriteBorder, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Favorita", maxLines = 1)
                        }
                    }

                    if (roll.completed) {
                        Button(
                            onClick = { onToggleCompleted(roll) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = HifaSuccess,
                                contentColor = Color.White
                            ),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Completada", maxLines = 1)
                        }
                    } else {
                        OutlinedButton(
                            onClick = { onToggleCompleted(roll) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.TaskAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Completar", maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PoseTimerCard(
    durationLabel: String,
    totalSeconds: Int,
    remainingSeconds: Int,
    isRunning: Boolean,
    isFinished: Boolean,
    accentColor: Color,
    onToggleTimer: () -> Unit,
    onAddFiveMinutes: () -> Unit,
    onResetTimer: () -> Unit
) {
    val progress = if (totalSeconds > 0) {
        (remainingSeconds.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(
            width = 1.dp,
            color = if (isFinished) HifaSuccess else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (isFinished) "¡Tiempo cumplido!" else "Temporizador ($durationLabel)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isFinished) HifaSuccess else MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = formatTimerMmSs(remainingSeconds),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            LinearProgressIndicator(
                progress = { progress },
                color = if (isFinished) HifaSuccess else accentColor,
                trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape)
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                FilledTonalButton(
                    onClick = onToggleTimer,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Icon(
                        imageVector = if (isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = when {
                            isRunning -> "Pausar"
                            remainingSeconds == 0 -> "Repetir"
                            else -> "Iniciar"
                        },
                        maxLines = 1
                    )
                }

                OutlinedButton(
                    onClick = onAddFiveMinutes,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(2.dp))
                    Text("5 min", maxLines = 1)
                }

                IconButton(onClick = onResetTimer) {
                    Icon(Icons.Rounded.Replay, contentDescription = "Reiniciar temporizador")
                }
            }
        }
    }
}

@Composable
private fun RarityBadge(
    rarity: String,
    labelOverride: String? = null
) {
    val vis = kamasutraRarityVisuals(rarity)
    val isDark = isHifaDarkSurface()
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = vis.badgeContainer(isDark)
    ) {
        Text(
            text = labelOverride ?: vis.label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = vis.badgeContent(isDark),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun KamasutraCollectionTab(
    poses: List<KamasutraPoseDto>,
    rarityFilter: String,
    statusFilter: String,
    onSelectRarityFilter: (String) -> Unit,
    onSelectStatusFilter: (String) -> Unit,
    onSelectPose: (KamasutraPoseDto) -> Unit
) {
    val filteredPoses = remember(poses, rarityFilter, statusFilter) {
        poses.filter { pose ->
            val rarityOk = rarityFilter == "all" || pose.rarity.equals(rarityFilter, ignoreCase = true)
            val statusOk = when (statusFilter) {
                "unlocked" -> pose.unlocked
                "locked" -> !pose.unlocked
                "favorites" -> pose.isFavorite
                else -> true
            }
            rarityOk && statusOk
        }
    }

    val rarityFilters = remember {
        listOf(
            "all" to "Todas",
            "common" to "Común",
            "rare" to "Raro",
            "epic" to "Épico",
            "legendary" to "Legendario"
        )
    }
    val statusFilters = remember {
        listOf(
            "all" to "Estado: Todas",
            "unlocked" to "Desbloqueadas",
            "locked" to "Sin salir",
            "favorites" to "Favoritas"
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(rarityFilters, key = { it.first }, contentType = { "rarity_chip" }) { (key, label) ->
                FilterChip(
                    selected = rarityFilter == key,
                    onClick = { onSelectRarityFilter(key) },
                    label = { Text(label) }
                )
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(statusFilters, key = { it.first }, contentType = { "status_chip" }) { (key, label) ->
                FilterChip(
                    selected = statusFilter == key,
                    onClick = { onSelectStatusFilter(key) },
                    label = { Text(label) }
                )
            }
        }

        if (filteredPoses.isEmpty()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp)
            ) {
                Text(
                    text = "No hay posturas que coincidan con los filtros seleccionados.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(
                    items = filteredPoses,
                    key = { it.key },
                    contentType = { "pose_grid_card" }
                ) { pose ->
                    PoseCollectionCard(
                        pose = pose,
                        onClick = { onSelectPose(pose) }
                    )
                }
            }
        }
    }
}

@Composable
private fun PoseCollectionCard(
    pose: KamasutraPoseDto,
    onClick: () -> Unit
) {
    val vis = kamasutraRarityVisuals(pose.rarity)
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (pose.unlocked) {
                MaterialTheme.colorScheme.surface
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            }
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (pose.unlocked) vis.primary.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(12.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                RarityBadge(rarity = pose.rarity, labelOverride = pose.rarityLabel.ifBlank { vis.label })
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (!pose.unlocked) {
                        Icon(
                            Icons.Rounded.Lock,
                            contentDescription = "Sin desbloquear",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    if (pose.isFavorite) {
                        Icon(
                            Icons.Rounded.Favorite,
                            contentDescription = "Favorita",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    if (pose.completedCount > 0) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = "Completada",
                            tint = HifaSuccess,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            KamasutraPoseIllustration(
                poseKey = pose.key,
                rarity = pose.rarity,
                locked = !pose.unlocked,
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = pose.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = pose.durationLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "★ ${String.format(Locale.US, "%.1f", pose.rating)}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun PoseDetailDialog(
    pose: KamasutraPoseDto,
    onDismiss: () -> Unit,
    onPractice: () -> Unit
) {
    val vis = kamasutraRarityVisuals(pose.rarity)
    val isDark = isHifaDarkSurface()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RarityBadge(rarity = pose.rarity, labelOverride = pose.rarityLabel.ifBlank { vis.label })
                    Text(
                        text = "★ ${String.format(Locale.US, "%.1f", pose.rating)} • ${pose.difficulty}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(pose.name, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    KamasutraPoseIllustration(
                        poseKey = pose.key,
                        rarity = pose.rarity,
                        locked = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp)
                    )
                }

                if (pose.sanskritName.isNotBlank() || pose.vibe.isNotBlank()) {
                    Text(
                        text = listOf(pose.sanskritName, pose.vibe).filter { it.isNotBlank() }.joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        fontStyle = FontStyle.Italic,
                        color = vis.badgeContent(isDark)
                    )
                }

                Text(pose.summary, style = MaterialTheme.typography.bodyMedium)

                if (pose.instructions.isNotBlank()) {
                    Text(
                        text = "Cómo disfrutarla",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = pose.instructions,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = "Duración sugerida: ${pose.durationLabel} • Salió ${pose.timesRolled}x • Completada ${pose.completedCount}x",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(onClick = onPractice) {
                Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Practicar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar")
            }
        }
    )
}

@Composable
private fun KamasutraHistoryTab(
    rolls: List<KamasutraRollDto>,
    poses: List<KamasutraPoseDto>,
    onToggleFavorite: (KamasutraRollDto) -> Unit,
    onToggleCompleted: (KamasutraRollDto) -> Unit,
    onRequestDelete: (KamasutraRollDto) -> Unit,
    onPracticeRoll: (KamasutraRollDto, KamasutraPoseDto) -> Unit,
    onGoToDice: () -> Unit
) {
    if (rolls.isEmpty()) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    Icons.Rounded.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(40.dp)
                )
                Text(
                    text = "Todavía no hay tiradas guardadas",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Cada vez que lancen el dado quedará registrado acá para marcar favoritas o completadas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FilledTonalButton(onClick = onGoToDice) {
                    Icon(Icons.Rounded.Casino, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Ir a los dados")
                }
            }
        }
        return
    }

    val poseByKey = remember(poses) { poses.associateBy { it.key } }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(
            items = rolls,
            key = { it.id },
            contentType = { "roll_history_row" }
        ) { roll ->
            val pose = poseByKey[roll.poseKey] ?: roll.pose
            RollHistoryCard(
                roll = roll,
                onClick = { pose?.let { onPracticeRoll(roll, it) } },
                onToggleFavorite = { onToggleFavorite(roll) },
                onToggleCompleted = { onToggleCompleted(roll) },
                onDelete = { onRequestDelete(roll) }
            )
        }
    }
}

@Composable
private fun RollHistoryCard(
    roll: KamasutraRollDto,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleCompleted: () -> Unit,
    onDelete: () -> Unit
) {
    val vis = kamasutraRarityVisuals(roll.rarity)
    val diceText = if (roll.diceValues.size > 1) {
        "${roll.diceValues.joinToString(" + ")} = ${roll.diceValue}"
    } else {
        "Dado ${roll.diceValue}"
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.width(84.dp)
                ) {
                    KamasutraPoseIllustration(
                        poseKey = roll.poseKey,
                        rarity = roll.rarity,
                        modifier = Modifier.padding(4.dp)
                    )
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    RarityBadge(rarity = roll.rarity, labelOverride = roll.rarityLabel.ifBlank { vis.label })
                    Text(
                        text = roll.poseName.ifBlank { roll.pose?.name ?: "Postura" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = buildString {
                        append(diceText)
                        if (roll.rolledByName.isNotBlank()) {
                            append(" • ")
                            append(roll.rolledByName)
                        }
                    }
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (roll.liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = if (roll.liked) "Quitar favorita" else "Marcar favorita",
                        tint = if (roll.liked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onToggleCompleted) {
                    Icon(
                        imageVector = if (roll.completed) Icons.Rounded.CheckCircle else Icons.Rounded.TaskAlt,
                        contentDescription = if (roll.completed) "Desmarcar completada" else "Marcar completada",
                        tint = if (roll.completed) HifaSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Eliminar tirada",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

private fun formatTimerMmSs(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}

// ==================== PREVIEWS ====================

private val previewSamplePoses = listOf(
    KamasutraPoseDto(
        key = "yab_yum",
        name = "Yab Yum",
        sanskritName = "Unión Tántrica",
        rarity = "legendary",
        rating = 9.8,
        durationMin = 15,
        durationMax = 30,
        durationMinutes = 20,
        durationLabel = "15 – 30 min",
        difficulty = "Tántrica",
        vibe = "Conexión profunda y respiración sincronizada",
        summary = "Abrazo sentado frente a frente que maximiza la cercanía emocional y el contacto visual.",
        instructions = "Una persona se sienta con las piernas cruzadas y su pareja se acomoda sobre su regazo rodeando su cintura con las piernas. Sincronicen la respiración con movimientos suaves.",
        rarityLabel = "Legendario",
        unlocked = true,
        timesRolled = 2,
        isFavorite = true,
        completedCount = 1
    ),
    KamasutraPoseDto(
        key = "el_arbol",
        name = "El Árbol",
        sanskritName = "Vrikshasana",
        rarity = "epic",
        rating = 8.7,
        durationMin = 5,
        durationMax = 10,
        durationMinutes = 8,
        durationLabel = "5 – 10 min",
        difficulty = "Avanzada",
        vibe = "Intensa y apasionada",
        summary = "Postura de pie con apoyo en pared para una experiencia llena de adrenalina.",
        rarityLabel = "Épico",
        unlocked = true,
        timesRolled = 1
    ),
    KamasutraPoseDto(
        key = "silla_apasionada",
        name = "La Silla Apasionada",
        sanskritName = "Asana",
        rarity = "rare",
        rating = 8.2,
        durationMin = 8,
        durationMax = 15,
        durationMinutes = 10,
        durationLabel = "8 – 15 min",
        difficulty = "Intermedia",
        vibe = "Cercanía y control",
        rarityLabel = "Raro",
        unlocked = false
    ),
    KamasutraPoseDto(
        key = "misionero_clasico",
        name = "El Misionero Clásico",
        sanskritName = "Prasrita",
        rarity = "common",
        rating = 7.2,
        durationMin = 5,
        durationMax = 10,
        durationMinutes = 8,
        durationLabel = "5 – 10 min",
        difficulty = "Básica",
        vibe = "Cercanía y contacto visual",
        rarityLabel = "Común",
        unlocked = true,
        timesRolled = 3,
        completedCount = 2
    )
)

private fun samplePreviewState(tab: Int = 0): KamasutraGameUiState {
    val featured = previewSamplePoses.first()
    val sampleRoll = KamasutraRollDto(
        id = 101,
        rolledByName = "Franco",
        diceCount = 2,
        diceValues = listOf(5, 6),
        diceValue = 11,
        rarity = "legendary",
        rarityLabel = "Legendario",
        poseKey = featured.key,
        poseName = featured.name,
        durationMinutes = featured.durationMinutes,
        liked = true,
        completed = false,
        pose = featured
    )
    return KamasutraGameUiState(
        isLoading = false,
        selectedTab = tab,
        diceCount = 2,
        displayedDice = listOf(5, 6),
        lastDiceTotal = 11,
        lastProbabilities = DiceRarityWeightsDto(common = 2, rare = 16, epic = 38, legendary = 44),
        stats = KamasutraCollectionStatsDto(
            totalPoses = 20,
            unlockedCount = 9,
            completedPosesCount = 5,
            favoritePosesCount = 3,
            totalRolls = 18
        ),
        poses = previewSamplePoses,
        rolls = listOf(sampleRoll),
        activePose = featured,
        activeRollId = sampleRoll.id,
        timerTotalSeconds = 1200,
        timerRemainingSeconds = 845
    )
}

@Preview(name = "Juegos+ — Claro", showSystemUi = false)
@Composable
fun KamasutraDiceLightPreview() {
    HifaTheme(themePreference = "light") {
        KamasutraGameContent(
            state = samplePreviewState(tab = 0),
            onBack = {},
            onRefresh = {},
            onToggleSound = {},
            onSelectTab = {},
            onSelectDiceCount = {},
            onRoll = {},
            onToggleProbabilityTable = {},
            onToggleTimer = {},
            onAddFiveMinutes = {},
            onResetTimer = {},
            onToggleFavorite = {},
            onToggleCompleted = {},
            onRequestDeleteRoll = {},
            onDismissDeleteRoll = {},
            onConfirmDeleteRoll = {},
            onSelectRarityFilter = {},
            onSelectStatusFilter = {},
            onOpenPoseDetail = {},
            onDismissPoseDetail = {},
            onPracticePose = { _, _ -> }
        )
    }
}

@Preview(name = "Juegos+ — Oscuro", showSystemUi = false)
@Composable
fun KamasutraDiceDarkPreview() {
    HifaTheme(themePreference = "dark") {
        KamasutraGameContent(
            state = samplePreviewState(tab = 0),
            onBack = {},
            onRefresh = {},
            onToggleSound = {},
            onSelectTab = {},
            onSelectDiceCount = {},
            onRoll = {},
            onToggleProbabilityTable = {},
            onToggleTimer = {},
            onAddFiveMinutes = {},
            onResetTimer = {},
            onToggleFavorite = {},
            onToggleCompleted = {},
            onRequestDeleteRoll = {},
            onDismissDeleteRoll = {},
            onConfirmDeleteRoll = {},
            onSelectRarityFilter = {},
            onSelectStatusFilter = {},
            onOpenPoseDetail = {},
            onDismissPoseDetail = {},
            onPracticePose = { _, _ -> }
        )
    }
}

@Preview(name = "Juegos+ Colección — Oscuro", showSystemUi = false)
@Composable
fun KamasutraCollectionDarkPreview() {
    HifaTheme(themePreference = "dark") {
        KamasutraGameContent(
            state = samplePreviewState(tab = 1),
            onBack = {},
            onRefresh = {},
            onToggleSound = {},
            onSelectTab = {},
            onSelectDiceCount = {},
            onRoll = {},
            onToggleProbabilityTable = {},
            onToggleTimer = {},
            onAddFiveMinutes = {},
            onResetTimer = {},
            onToggleFavorite = {},
            onToggleCompleted = {},
            onRequestDeleteRoll = {},
            onDismissDeleteRoll = {},
            onConfirmDeleteRoll = {},
            onSelectRarityFilter = {},
            onSelectStatusFilter = {},
            onOpenPoseDetail = {},
            onDismissPoseDetail = {},
            onPracticePose = { _, _ -> }
        )
    }
}
