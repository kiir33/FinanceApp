package com.example.financeapp.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.financeapp.R
import com.example.financeapp.database.AppDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Result of the last sync, derived from locally persisted state.
 */
enum class SyncChipResult {
    Success, InProgress, Error, NeverSynced
}

/**
 * Small sync-status chip showing the last sync result, when it last synced, and the pending
 * upload count. Tapping it opens the Settings screen.
 *
 * Self-contained: reads [lastSyncedAt] and the pending outbox count from Room directly, so it can
 * be placed on the dashboard or settings without a ViewModel.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyncStatusChip(
    onSettingsClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var lastSyncedAt by remember { mutableStateOf<Long?>(null) }
    var pendingCount by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        scope.launch {
            val db = AppDatabase.getDatabase(context)
            lastSyncedAt = db.appSettingsDao().getLastSyncedAt()
            pendingCount = db.syncOutboxDao().getAllEntries().first().size
        }
    }

    val result: SyncChipResult = when {
        pendingCount > 0 -> SyncChipResult.InProgress
        lastSyncedAt != null -> SyncChipResult.Success
        else -> SyncChipResult.NeverSynced
    }

    val title: String
    val subtitle: String
    val chipColor: Color
    when (result) {
        SyncChipResult.Success -> {
            val last = lastSyncedAt?.let {
                SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()).format(Date(it))
            } ?: context.getString(R.string.sync_chip_never)
            title = context.getString(R.string.sync_chip_success)
            subtitle = context.getString(R.string.sync_chip_last_synced_format, last)
            chipColor = MaterialTheme.colorScheme.primary
        }
        SyncChipResult.InProgress -> {
            title = context.getString(R.string.sync_chip_in_progress)
            subtitle = context.getString(R.string.sync_chip_pending_format, pendingCount)
            chipColor = MaterialTheme.colorScheme.primary
        }
        SyncChipResult.Error -> {
            title = context.getString(R.string.sync_chip_error)
            subtitle = context.getString(R.string.sync_chip_no_pending)
            chipColor = MaterialTheme.colorScheme.error
        }
        SyncChipResult.NeverSynced -> {
            title = context.getString(R.string.sync_chip_never)
            subtitle = context.getString(R.string.sync_chip_no_pending)
            chipColor = MaterialTheme.colorScheme.secondary
        }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onSettingsClick() },
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)
        )
    ) {
        Row(
            modifier = Modifier.padding(12.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Colored status dot.
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(chipColor),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = chipColor
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            IconButton(onClick = onSettingsClick) {
                androidx.compose.material3.Icon(
                    imageVector = androidx.compose.material.icons.filled.Settings,
                    contentDescription = stringResource(R.string.sync_chip_open_settings),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
