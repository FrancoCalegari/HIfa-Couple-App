package com.example.hifa.franco.calegari.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.hifa.franco.calegari.core.sync.ChunkedSyncState
import com.example.hifa.franco.calegari.core.sync.SyncChunk

@Composable
fun ConnectivitySyncBanner(
    isOnline: Boolean,
    syncState: ChunkedSyncState,
    hasBottomNavigationBar: Boolean,
    modifier: Modifier = Modifier
) {
    val showOffline = !isOnline
    val showSyncing = isOnline && syncState.isSyncing
    val visible = showOffline || showSyncing

    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(expandFrom = Alignment.Bottom) + fadeIn(),
        exit = shrinkVertically(shrinkTowards = Alignment.Bottom) + fadeOut(),
        modifier = modifier
    ) {
        val containerColor = if (showOffline) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            MaterialTheme.colorScheme.primaryContainer
        }
        val contentColor = if (showOffline) {
            MaterialTheme.colorScheme.onErrorContainer
        } else {
            MaterialTheme.colorScheme.onPrimaryContainer
        }

        val currentChunk = syncState.currentChunk
        val progress = if (showSyncing && currentChunk != null) {
            val total = SyncChunk.PRIORITY_ORDER.size.toFloat().coerceAtLeast(1f)
            ((syncState.completedChunks.size + 0.35f) / total).coerceIn(0.15f, 0.95f)
        } else {
            null
        }

        val message = when {
            showOffline -> "Sin conexión · Mostrando datos guardados en caché"
            currentChunk == SyncChunk.ECONOMY_AND_PRODUCTS ->
                "Actualizando primero Economía y Productos (1/3)..."
            currentChunk == SyncChunk.CORE_APP ->
                "Actualizando Inicio y Agenda (2/3)..."
            currentChunk == SyncChunk.SECONDARY_HUB ->
                "Actualizando resto de la app (3/3)..."
            else -> "Sincronizando datos..."
        }

        Surface(
            color = containerColor,
            contentColor = contentColor,
            tonalElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .then(if (!hasBottomNavigationBar) Modifier.navigationBarsPadding() else Modifier)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (progress != null) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = containerColor
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = if (showOffline) Icons.Rounded.CloudOff else Icons.Rounded.Sync,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = message,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
