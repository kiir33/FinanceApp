package com.example.financeapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.financeapp.R
import com.example.financeapp.auth.SessionManager
import com.example.financeapp.database.AppDatabase
import com.example.financeapp.database.entities.SystemConfig
import com.example.financeapp.network.ApiModule
import com.example.financeapp.ui.main.BankViewModel
import androidx.navigation3.runtime.NavKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onNavigate: (NavKey) -> Unit,
    onBack: () -> Unit,
    viewModel: BankViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // Session / role — used to gate the ADMIN-only configs section.
    val session by SessionManager.currentSession.collectAsState()
    val isAdmin = session?.role == SessionManager.ROLE_ADMIN

    // ---------------------------------------------------------------------------
    // Loan-to-Savings Ratio (existing setting)
    // ---------------------------------------------------------------------------
    val ratio by viewModel.loanToSavingsRatio.collectAsState()
    var ratioInput by remember { mutableStateOf((ratio * 100).toInt().toString()) }
    var hasUserEdited by remember { mutableStateOf(false) }
    var ratioError by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    // The ratio is loaded asynchronously, so keep the field in sync until the user edits it.
    LaunchedEffect(ratio) {
        if (!hasUserEdited) {
            ratioInput = (ratio * 100).toInt().toString()
        }
    }

    // ---------------------------------------------------------------------------
    // BASE_URL override
    // ---------------------------------------------------------------------------
    var baseUrl by remember { mutableStateOf("") }
    var baseUrlInput by remember { mutableStateOf("") }
    var baseUrlError by remember { mutableStateOf<String?>(null) }
    var isApplyingBaseUrl by remember { mutableStateOf(false) }

    // ---------------------------------------------------------------------------
    // Auto-sync when online
    // ---------------------------------------------------------------------------
    var autoSync by remember { mutableStateOf(false) }

    // ---------------------------------------------------------------------------
    // Sync status (read-only)
    // ---------------------------------------------------------------------------
    var lastSyncedAt by remember { mutableStateOf<Long?>(null) }
    var lastSyncedText by remember { mutableStateOf("") }
    var pendingCount by remember { mutableStateOf(0) }

    // ---------------------------------------------------------------------------
    // Savings & Loan Configs (ADMIN only)
    // ---------------------------------------------------------------------------
    var systemConfigs by remember { mutableStateOf(emptyList<SystemConfig>()) }

    /** True when the URL points at a tunnel service that may change on restart. */
    fun isTunnelUrl(url: String): Boolean {
        val host = url.removePrefix("https://").removePrefix("http://").substringBefore("/").lowercase()
        return host.contains("trycloudflare.com") || host.contains("ngrok") || host.contains("cloudflared")
    }

    // Load all settings from Room / ApiModule.
    LaunchedEffect(Unit) {
        scope.launch {
            val db = AppDatabase.getDatabase(context)
            baseUrl = ApiModule.getBaseUrl(context)
            baseUrlInput = baseUrl
            autoSync = ApiModule.getAutoSync(context)
            lastSyncedAt = db.appSettingsDao().getLastSyncedAt()
            val syncedAt = lastSyncedAt
            lastSyncedText = if (syncedAt == null) {
                context.getString(R.string.settings_sync_never)
            } else {
                SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(syncedAt))
            }
            pendingCount = db.syncOutboxDao().getAllEntries().first().size
            systemConfigs = db.systemConfigDao().getAllConfigs().first()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(imageVector = Icons.Default.ArrowBack, contentDescription = stringResource(R.string.desc_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.primary
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // ===================================================================
            // BASE_URL Override card
            // ===================================================================
            Card(
                modifier = Modifier.fillMaxWidth(),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                )
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.settings_base_url_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.settings_base_url_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Input field
                    OutlinedTextField(
                        value = baseUrlInput,
                        onValueChange = { input ->
                            baseUrlInput = input
                            baseUrlError = null
                        },
                        label = { Text(stringResource(R.string.settings_base_url_label)) },
                        placeholder = { Text(stringResource(R.string.settings_base_url_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                        isError = baseUrlError != null,
                        supportingText = {
                            if (baseUrlError != null) {
                                Text(baseUrlError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                            } else if (isTunnelUrl(baseUrlInput)) {
                                Text(
                                    text = stringResource(R.string.settings_base_url_warning_tunnel),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.settings_base_url_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Apply button — calls ApiModule.setBaseUrl so the change takes effect immediately.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        androidx.compose.material3.Button(
                            onClick = {
                                var baseUrlErrorMsg: String? = null
                                if (baseUrlInput.isBlank()) {
                                    baseUrlErrorMsg = context.getString(R.string.settings_base_url_error_required)
                                } else if (
                                    !baseUrlInput.startsWith("https://") &&
                                        !baseUrlInput.startsWith("http://localhost")
                                ) {
                                    baseUrlErrorMsg = context.getString(R.string.settings_base_url_error_https)
                                } else {
                                    try {
                                        URL(baseUrlInput)
                                    } catch (_: Exception) {
                                        baseUrlErrorMsg = context.getString(R.string.settings_base_url_error_invalid)
                                    }
                                }
                                if (baseUrlErrorMsg != null) {
                                    baseUrlError = baseUrlErrorMsg
                                    return@Button
                                }
                                isApplyingBaseUrl = true
                                baseUrlError = null
                                scope.launch {
                                    try {
                                        ApiModule.setBaseUrl(context, baseUrlInput)
                                        baseUrl = baseUrlInput
                                        isApplyingBaseUrl = false
                                        snackbarHostState.showSnackbar(context.getString(R.string.settings_base_url_applied))
                                    } catch (_: Exception) {
                                        isApplyingBaseUrl = false
                                        baseUrlError = context.getString(R.string.settings_base_url_apply_failed)
                                    }
                                }
                            },
                            modifier = Modifier.height(40.dp),
                            enabled = !isApplyingBaseUrl,
                            shape = RoundedCornerShape(8.dp),
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary
                            )
                        ) {
                            if (isApplyingBaseUrl) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.settings_base_url_apply),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                    }
                }
            }

            // ===================================================================
            // Sync settings: auto-sync toggle + read-only sync status
            // ===================================================================
            Card(
                modifier = Modifier.fillMaxWidth(),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                )
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.settings_sync_status_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.settings_auto_sync_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Auto-sync when online toggle (stored under app_settings key "auto_sync").
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = autoSync,
                            onCheckedChange = { enabled ->
                                autoSync = enabled
                                scope.launch {
                                    ApiModule.setAutoSync(context, enabled)
                                    snackbarHostState.showSnackbar(context.getString(R.string.settings_auto_sync_saved))
                                }
                            }
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.settings_auto_sync_title),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.settings_auto_sync_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Last synced at (read-only, from AppSettingsDao.getLastSyncedAt).
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = stringResource(R.string.settings_sync_last_synced),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = lastSyncedText,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.settings_sync_pending_uploads),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = if (pendingCount == 0) {
                                    stringResource(R.string.settings_sync_uploads_none)
                                } else {
                                    stringResource(R.string.settings_sync_uploads_format, pendingCount)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // ===================================================================
            // Savings & Loan Configs section (ADMIN only — hidden for MEMBER)
            // ===================================================================
            if (isAdmin) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                    )
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Settings,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.settings_configs_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.settings_configs_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Column(modifier = Modifier.fillMaxWidth()) {
                            systemConfigs.forEach { config ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = config.configKey,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = config.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = config.configValue,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = config.configType,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                }
                                if (config != systemConfigs.lastOrNull()) {
                                    Divider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                                }
                            }
                        }
                    }
                }
            }

            Divider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))

            // ===================================================================
            // Loan-to-Savings Ratio card (existing)
            // ===================================================================
            Card(
                modifier = Modifier.fillMaxWidth(),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                )
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.settings_loan_to_savings_ratio_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.settings_loan_to_savings_ratio_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Input field
                    OutlinedTextField(
                        value = ratioInput,
                        onValueChange = { input ->
                            if (input.all { it.isDigit() } && input.length <= 3) {
                                ratioInput = input
                                hasUserEdited = true
                                ratioError = null
                            }
                        },
                        label = { Text(stringResource(R.string.settings_loan_to_savings_ratio_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number
                        ),
                        trailingIcon = {
                            Text(text = "%", modifier = Modifier.padding(end = 12.dp))
                        },
                        isError = ratioError != null,
                        supportingText = {
                            if (ratioError != null) {
                                Text(ratioError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                            } else {
                                Text(
                                    text = stringResource(R.string.settings_loan_to_savings_ratio_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Slider for quick adjustment
                    val sliderValue = ratioInput.toIntOrNull()?.coerceIn(10, 200)?.toFloat() ?: 80f
                    Slider(
                        value = sliderValue,
                        onValueChange = { newValue ->
                            ratioInput = newValue.toInt().toString()
                            hasUserEdited = true
                            ratioError = null
                        },
                        onValueChangeFinished = {},
                        valueRange = 10f..200f,
                        steps = 189,
                        modifier = Modifier.fillMaxWidth(),
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                        )
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Current value display
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.settings_current_value_format, (ratio * 100).toInt()),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = stringResource(R.string.settings_range_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Save button
                    androidx.compose.material3.Button(
                        onClick = {
                            val value = ratioInput.toIntOrNull()
                            if (value == null || value < 10 || value > 200) {
                                ratioError = context.getString(R.string.settings_error_ratio_range)
                                return@Button
                            }
                            isSaving = true
                            ratioError = null
                            val ratioDouble = value / 100.0
                            viewModel.updateLoanToSavingsRatio(ratioDouble,
                                onSuccess = {
                                    isSaving = false
                                    hasUserEdited = false
                                    scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.settings_saved)) }
                                },
                                onError = { error ->
                                    isSaving = false
                                    scope.launch { snackbarHostState.showSnackbar(error) }
                                }
                            )
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        enabled = !isSaving,
                        shape = RoundedCornerShape(12.dp),
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        if (isSaving) {
                            androidx.compose.material3.CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.settings_save),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }
            }

            // ===================================================================
            // Info card (existing)
            // ===================================================================
            Card(
                modifier = Modifier.fillMaxWidth(),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.1f)
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.settings_loan_to_savings_info_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.settings_loan_to_savings_info_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
