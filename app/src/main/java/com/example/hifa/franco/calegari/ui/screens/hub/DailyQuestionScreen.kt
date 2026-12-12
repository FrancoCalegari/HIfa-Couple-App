package com.example.hifa.franco.calegari.ui.screens.hub

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.hifa.franco.calegari.core.network.ApiResult
import com.example.hifa.franco.calegari.data.model.DailyQuestionResponse
import com.example.hifa.franco.calegari.data.model.UserDto
import com.example.hifa.franco.calegari.data.repository.HifaRepository
import com.example.hifa.franco.calegari.ui.components.HifaBadge
import com.example.hifa.franco.calegari.ui.components.HifaErrorBanner
import com.example.hifa.franco.calegari.ui.components.HifaLoadingBox
import com.example.hifa.franco.calegari.ui.theme.HifaDanger
import com.example.hifa.franco.calegari.ui.theme.HifaWarning
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyQuestionScreen(
    repo: HifaRepository,
    user: UserDto,
    partner: UserDto?,
    onBack: () -> Unit
) {
    var dq by remember { mutableStateOf<DailyQuestionResponse?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var isBusy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var answerInput by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    suspend fun load() {
        isLoading = true
        error = null
        when (val res = repo.getDailyQuestion()) {
            is ApiResult.Success -> {
                dq = res.data
                val myAns = res.data.answers.find { it.user_id == user.id }
                if (myAns != null && answerInput.isBlank()) {
                    answerInput = myAns.answer_text
                }
            }
            is ApiResult.Error -> error = res.message
        }
        isLoading = false
    }

    LaunchedEffect(Unit) { load() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Pregunta del Día", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
                    }
                },
                actions = {
                    IconButton(onClick = { scope.launch { load() } }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Actualizar")
                    }
                }
            )
        }
    ) { padding ->
        if (isLoading && dq == null) {
            HifaLoadingBox("Cargando pregunta del día...", Modifier.padding(padding))
        } else {
            val data = dq ?: DailyQuestionResponse()
            val myAns = data.answers.find { it.user_id == user.id }
            val partnerAns = data.answers.find { it.user_id != user.id }

            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                HifaErrorBanner(message = error, onDismiss = { error = null })
                if (!statusMsg.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(statusMsg!!, modifier = Modifier.padding(12.dp))
                    }
                }

                // Streak stats
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.weight(1f)) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = HifaDanger)
                            Text("Racha", style = MaterialTheme.typography.labelSmall)
                            Text("${data.streak_count} días", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.weight(1f)) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = HifaWarning)
                            Text("Récord", style = MaterialTheme.typography.labelSmall)
                            Text("${data.longest_streak} días", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.weight(1f)) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Icon(Icons.Rounded.Favorite, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Recuperar", style = MaterialTheme.typography.labelSmall)
                            Text("${data.streak_recoveries_left} / 3", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        scope.launch {
                            isBusy = true
                            when (val res = repo.recoverStreak()) {
                                is ApiResult.Success -> {
                                    statusMsg = "¡Racha recuperada! (${res.data.streak_recoveries_left} restantes)"
                                    load()
                                }
                                is ApiResult.Error -> error = res.message
                            }
                            isBusy = false
                        }
                    },
                    enabled = !isBusy && data.streak_recoveries_left > 0,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (data.streak_broken && data.stored_streak_before_break > 0) {
                            "Recuperar Racha de ${data.stored_streak_before_break} días (${data.streak_recoveries_left}/3 disp.)"
                        } else {
                            "Usar Recuperación de Racha (${data.streak_recoveries_left}/3 este mes)"
                        }
                    )
                }

                // Today's question
                Card(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        HifaBadge(text = "Pregunta del ${data.date}")
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "“${data.question.question_text}”",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Cuando ambos contestan, la racha suma +1 día automáticamente.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(14.dp))
                        OutlinedTextField(
                            value = answerInput,
                            onValueChange = { answerInput = it },
                            label = { Text("Tu respuesta de hoy *") },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = {
                                scope.launch {
                                    isBusy = true
                                    when (val res = repo.answerDailyQuestion(answerInput)) {
                                        is ApiResult.Success -> {
                                            statusMsg = if (res.data.both_answered) {
                                                "¡Ambos respondieron! Racha actual: ${res.data.streak_count} días"
                                            } else {
                                                "Respuesta guardada."
                                            }
                                            load()
                                        }
                                        is ApiResult.Error -> error = res.message
                                    }
                                    isBusy = false
                                }
                            },
                            enabled = !isBusy && answerInput.isNotBlank(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (myAns != null) "Actualizar mi respuesta" else "Enviar mi respuesta")
                        }
                    }
                }

                // Answers
                Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Tu Respuesta (${user.first_name})", fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Text(myAns?.answer_text ?: "Aún no contestaste hoy.", color = if (myAns == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                    }
                }

                Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Respuesta de ${partner?.first_name ?: "tu Pareja"}", fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        val partnerText = when {
                            partnerAns == null -> "Todavía no contestó hoy."
                            myAns == null -> "🔒 ¡Tu pareja ya contestó! Escribe tu respuesta arriba para revelar la suya."
                            else -> partnerAns.answer_text
                        }
                        Text(partnerText)
                    }
                }
            }
        }
    }
}
