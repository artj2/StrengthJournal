package com.strengthjournal.app.ui.screens

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.strengthjournal.app.BuildConfig
import com.strengthjournal.app.R
import com.strengthjournal.app.data.backup.BackupStorageHelper
import com.strengthjournal.app.data.local.PreferencesRepository
import com.strengthjournal.app.domain.model.ApiKeyDuration
import com.strengthjournal.app.domain.model.ApiKeyExpiryState
import com.strengthjournal.app.domain.model.DistanceUnit
import com.strengthjournal.app.domain.model.HiddenWorkoutItem
import com.strengthjournal.app.domain.model.SyncRangePreset
import com.strengthjournal.app.domain.model.WeightUnit
import com.strengthjournal.app.ui.components.ApiKeyExpiryBanner
import com.strengthjournal.app.ui.util.Formatters
import com.strengthjournal.app.ui.viewmodel.SettingsViewModel
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val prefs = uiState.preferences
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var showApiKeyDialog by remember { mutableStateOf(false) }
    var showRemoveKeyConfirm by remember { mutableStateOf(false) }
    var showCustomDatePicker by remember { mutableStateOf(false) }
    var showHiddenWorkoutsDialog by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        viewModel.refreshBackupInfo()
        viewModel.snackbarMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_navigate_back)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                ApiKeyExpiryBanner(
                    expiryState = prefs.expiryState,
                    onClick = { showApiKeyDialog = true }
                )

                // 1. Garmin Connect Card
                OutlinedCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_garmin_section),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.settings_api_key_label),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (prefs.hasApiKey && prefs.apiKeyMaskedPreview != null) {
                                    stringResource(
                                        R.string.settings_api_key_configured,
                                        prefs.apiKeyMaskedPreview
                                    )
                                } else {
                                    stringResource(R.string.settings_api_key_not_set)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )

                            val expirySummary = when (val state = prefs.expiryState) {
                                is ApiKeyExpiryState.Active -> pluralStringResource(
                                    R.plurals.settings_api_key_expires_in,
                                    state.daysRemaining.toInt(),
                                    state.daysRemaining.toInt(),
                                    Formatters.formatShortDate(state.expiresAtEpochMs)
                                )
                                is ApiKeyExpiryState.ExpiringSoon -> {
                                    val dateStr = Formatters.formatShortDate(state.expiresAtEpochMs)
                                    if (state.daysRemaining == 0L) {
                                        stringResource(R.string.settings_api_key_expires_today, dateStr)
                                    } else {
                                        pluralStringResource(
                                            R.plurals.settings_api_key_expires_in,
                                            state.daysRemaining.toInt(),
                                            state.daysRemaining.toInt(),
                                            dateStr
                                        )
                                    }
                                }
                                is ApiKeyExpiryState.Expired -> stringResource(
                                    R.string.settings_api_key_expired_on,
                                    Formatters.formatShortDate(state.expiresAtEpochMs)
                                )
                                ApiKeyExpiryState.NotConfigured -> null
                            }

                            if (expirySummary != null) {
                                val expiryColor = when (prefs.expiryState) {
                                    is ApiKeyExpiryState.Expired -> MaterialTheme.colorScheme.error
                                    is ApiKeyExpiryState.ExpiringSoon -> MaterialTheme.colorScheme.tertiary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                Text(
                                    text = expirySummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = expiryColor
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(onClick = { showApiKeyDialog = true }) {
                                Text(
                                    text = stringResource(
                                        if (prefs.hasApiKey) R.string.action_update_api_key
                                        else R.string.action_set_api_key
                                    )
                                )
                            }
                            if (prefs.hasApiKey) {
                                OutlinedButton(
                                    onClick = { viewModel.testConnection() },
                                    enabled = !uiState.isTestingConnection
                                ) {
                                    if (uiState.isTestingConnection) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(text = stringResource(R.string.testing_connection))
                                    } else {
                                        Text(text = stringResource(R.string.action_test_connection))
                                    }
                                }
                                TextButton(onClick = { showRemoveKeyConfirm = true }) {
                                    Text(
                                        text = stringResource(R.string.action_remove_api_key),
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. Sync Start Date Card
                OutlinedCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_sync_range_section),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = stringResource(R.string.settings_sync_range_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            FilterChip(
                                selected = prefs.syncRangePreset == SyncRangePreset.MONTHS_12,
                                onClick = { viewModel.setSyncRangePreset(SyncRangePreset.MONTHS_12) },
                                label = { Text(text = stringResource(R.string.sync_preset_12_months)) }
                            )
                            FilterChip(
                                selected = prefs.syncRangePreset == SyncRangePreset.MONTHS_6,
                                onClick = { viewModel.setSyncRangePreset(SyncRangePreset.MONTHS_6) },
                                label = { Text(text = stringResource(R.string.sync_preset_6_months)) }
                            )
                            FilterChip(
                                selected = prefs.syncRangePreset == SyncRangePreset.MONTH_1,
                                onClick = { viewModel.setSyncRangePreset(SyncRangePreset.MONTH_1) },
                                label = { Text(text = stringResource(R.string.sync_preset_1_month)) }
                            )
                            FilterChip(
                                selected = prefs.syncRangePreset == SyncRangePreset.NONE,
                                onClick = { viewModel.setSyncRangePreset(SyncRangePreset.NONE) },
                                label = { Text(text = stringResource(R.string.sync_preset_none)) }
                            )
                            FilterChip(
                                selected = prefs.syncRangePreset == SyncRangePreset.CUSTOM,
                                onClick = { showCustomDatePicker = true },
                                label = { Text(text = stringResource(R.string.sync_preset_custom)) }
                            )
                        }

                        val startDateStr = Formatters.formatShortDate(prefs.syncStartEpochMs)
                        Text(
                            text = if (prefs.syncRangePreset == SyncRangePreset.NONE) {
                                stringResource(R.string.sync_range_none_summary, startDateStr)
                            } else {
                                stringResource(R.string.sync_range_from_date, startDateStr)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )

                        Text(
                            text = if (prefs.lastSyncedEpochMs != null) {
                                stringResource(
                                    R.string.settings_last_synced,
                                    Formatters.formatDateTime(prefs.lastSyncedEpochMs)
                                )
                            } else {
                                stringResource(R.string.settings_never_synced)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // 3. Display Card
                OutlinedCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_display_section),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.settings_weight_unit_label),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            SingleChoiceSegmentedButtonRow {
                                SegmentedButton(
                                    selected = prefs.weightUnit == WeightUnit.KG,
                                    onClick = { viewModel.setWeightUnit(WeightUnit.KG) },
                                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                                ) {
                                    Text(text = stringResource(R.string.unit_kg))
                                }
                                SegmentedButton(
                                    selected = prefs.weightUnit == WeightUnit.LBS,
                                    onClick = { viewModel.setWeightUnit(WeightUnit.LBS) },
                                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                                ) {
                                    Text(text = stringResource(R.string.unit_lbs))
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.settings_distance_unit_label),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            SingleChoiceSegmentedButtonRow {
                                SegmentedButton(
                                    selected = prefs.distanceUnit == DistanceUnit.KM,
                                    onClick = { viewModel.setDistanceUnit(DistanceUnit.KM) },
                                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                                ) {
                                    Text(text = stringResource(R.string.unit_km))
                                }
                                SegmentedButton(
                                    selected = prefs.distanceUnit == DistanceUnit.MI,
                                    onClick = { viewModel.setDistanceUnit(DistanceUnit.MI) },
                                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                                ) {
                                    Text(text = stringResource(R.string.unit_mi))
                                }
                            }
                        }
                    }
                }

                // 4. Cloud Backup Card
                val backupSettings = uiState.cloudBackupSettings
                val estimatedBytes = uiState.estimatedBackupBytes
                val quotaBytes = BackupStorageHelper.ANDROID_AUTO_BACKUP_QUOTA_BYTES
                val isOverQuota = backupSettings.quotaExceeded ||
                    (estimatedBytes != null && estimatedBytes > quotaBytes)

                OutlinedCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.settings_cloud_backup_section),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = backupSettings.enabled,
                                onCheckedChange = { viewModel.setCloudBackupEnabled(it) }
                            )
                        }

                        Text(
                            text = stringResource(R.string.settings_cloud_backup_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        val sizeLine = if (estimatedBytes != null) {
                            stringResource(
                                R.string.settings_cloud_backup_size_format,
                                Formatters.formatStorageSize(context, estimatedBytes),
                                Formatters.formatStorageSize(context, quotaBytes)
                            )
                        } else {
                            stringResource(R.string.settings_cloud_backup_calculating)
                        }
                        Text(
                            text = sizeLine,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = if (isOverQuota) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )

                        if (isOverQuota) {
                            val reportedBytes = if (backupSettings.quotaExceeded && backupSettings.lastExceededDataBytes > 0L) {
                                backupSettings.lastExceededDataBytes
                            } else {
                                estimatedBytes ?: 0L
                            }
                            val reportedLimit = if (backupSettings.quotaExceeded && backupSettings.lastQuotaBytes > 0L) {
                                backupSettings.lastQuotaBytes
                            } else {
                                quotaBytes
                            }
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.errorContainer
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = stringResource(
                                            R.string.settings_cloud_backup_quota_warning,
                                            Formatters.formatStorageSize(context, reportedBytes),
                                            Formatters.formatStorageSize(context, reportedLimit)
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    OutlinedButton(
                                        onClick = { viewModel.compactDatabase() },
                                        enabled = !uiState.isCompactingDatabase
                                    ) {
                                        if (uiState.isCompactingDatabase) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(text = stringResource(R.string.compacting_database))
                                        } else {
                                            Text(text = stringResource(R.string.action_compact_database))
                                        }
                                    }
                                }
                            }
                        }

                        Text(
                            text = when {
                                backupSettings.enabled -> stringResource(R.string.settings_cloud_backup_on_info)
                                backupSettings.hasEverBeenEnabled -> stringResource(R.string.settings_cloud_backup_off_cleared_info)
                                else -> stringResource(R.string.settings_cloud_backup_off_default_info)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (backupSettings.enabled || backupSettings.hasEverBeenEnabled) {
                            OutlinedButton(
                                onClick = {
                                    val opened = openAndroidBackupSettings(context)
                                    if (!opened) {
                                        coroutineScope.launch {
                                            snackbarHostState.showSnackbar(
                                                context.getString(R.string.cloud_backup_settings_unavailable)
                                            )
                                        }
                                    }
                                }
                            ) {
                                Text(text = stringResource(R.string.action_android_backup_settings))
                            }
                        }
                    }
                }

                // 5. Hidden Workouts Card
                OutlinedCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_hidden_workouts_section),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (uiState.hiddenWorkouts.isEmpty()) {
                                    stringResource(R.string.settings_hidden_workouts_none)
                                } else {
                                    pluralStringResource(
                                        R.plurals.settings_hidden_workouts_count,
                                        uiState.hiddenWorkouts.size,
                                        uiState.hiddenWorkouts.size
                                    )
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (uiState.hiddenWorkouts.isNotEmpty()) {
                            OutlinedButton(onClick = { showHiddenWorkoutsDialog = true }) {
                                Text(text = stringResource(R.string.action_manage_hidden))
                            }
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.settings_version_footer, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        }
    }

    // Scoped dialog state: freshly initialized every time the dialog opens
    if (showApiKeyDialog) {
        ApiKeyEntryDialog(
            initialDuration = prefs.apiKeyDurationDays
                ?.let { ApiKeyDuration.fromDays(it) }
                ?: ApiKeyDuration.DAYS_90,
            onDismiss = { showApiKeyDialog = false },
            onSave = { rawKey, duration ->
                viewModel.saveApiKey(rawKey, duration)
                showApiKeyDialog = false
            }
        )
    }

    if (showRemoveKeyConfirm) {
        AlertDialog(
            onDismissRequest = { showRemoveKeyConfirm = false },
            title = { Text(text = stringResource(R.string.remove_api_key_dialog_title)) },
            text = { Text(text = stringResource(R.string.remove_api_key_dialog_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.removeApiKey()
                        showRemoveKeyConfirm = false
                    }
                ) {
                    Text(
                        text = stringResource(R.string.action_remove_api_key),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showRemoveKeyConfirm = false }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showCustomDatePicker) {
        val localDate = Instant.ofEpochMilli(prefs.syncStartEpochMs)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
        val initialUtcMillis = localDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)

        DatePickerDialog(
            onDismissRequest = { showCustomDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val selectedUtcMillis = datePickerState.selectedDateMillis
                        if (selectedUtcMillis != null) {
                            val pickedLocalDate = Instant.ofEpochMilli(selectedUtcMillis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                            val localStartOfDayMs = pickedLocalDate
                                .atStartOfDay(ZoneId.systemDefault())
                                .toInstant()
                                .toEpochMilli()
                            viewModel.setCustomSyncStartDate(localStartOfDayMs)
                        }
                        showCustomDatePicker = false
                    }
                ) {
                    Text(text = stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomDatePicker = false }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showHiddenWorkoutsDialog) {
        HiddenWorkoutsDialog(
            hiddenWorkouts = uiState.hiddenWorkouts,
            onRestore = { id ->
                viewModel.restoreWorkout(id)
                if (uiState.hiddenWorkouts.size <= 1) {
                    showHiddenWorkoutsDialog = false
                }
            },
            onDismiss = { showHiddenWorkoutsDialog = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ApiKeyEntryDialog(
    initialDuration: ApiKeyDuration,
    onDismiss: () -> Unit,
    onSave: (String, ApiKeyDuration) -> Unit
) {
    var apiKeyDraft by remember { mutableStateOf("") }
    var selectedDuration by remember { mutableStateOf(initialDuration) }
    var keyVisible by remember { mutableStateOf(false) }

    val sanitizedKey = remember(apiKeyDraft) {
        PreferencesRepository.sanitizeAndValidateApiKey(apiKeyDraft)
    }
    val hasInvalidCharacters = apiKeyDraft.isNotBlank() && sanitizedKey == null

    val calculatedExpiryEpochMs = remember(selectedDuration) {
        val zone = ZoneId.systemDefault()
        LocalDate.now(zone)
            .plusDays(selectedDuration.days.toLong())
            .atStartOfDay(zone)
            .toInstant()
            .toEpochMilli()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.api_key_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.api_key_dialog_helper),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = apiKeyDraft,
                    onValueChange = { apiKeyDraft = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(text = stringResource(R.string.api_key_input_label)) },
                    singleLine = true,
                    isError = hasInvalidCharacters,
                    supportingText = if (hasInvalidCharacters) {
                        { Text(text = stringResource(R.string.api_key_invalid_characters_error)) }
                    } else {
                        null
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (sanitizedKey != null) {
                                onSave(sanitizedKey, selectedDuration)
                            }
                        }
                    ),
                    visualTransformation = if (keyVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(onClick = { keyVisible = !keyVisible }) {
                            Icon(
                                imageVector = if (keyVisible) {
                                    Icons.Default.VisibilityOff
                                } else {
                                    Icons.Default.Visibility
                                },
                                contentDescription = stringResource(R.string.cd_toggle_key_visibility)
                            )
                        }
                    }
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.api_key_duration_label),
                        style = MaterialTheme.typography.labelLarge
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ApiKeyDuration.entries.forEach { duration ->
                            val labelRes = when (duration) {
                                ApiKeyDuration.DAYS_30 -> R.string.api_key_duration_30_days
                                ApiKeyDuration.DAYS_90 -> R.string.api_key_duration_90_days
                                ApiKeyDuration.DAYS_180 -> R.string.api_key_duration_180_days
                                ApiKeyDuration.YEAR_1 -> R.string.api_key_duration_1_year
                            }
                            FilterChip(
                                selected = selectedDuration == duration,
                                onClick = { selectedDuration = duration },
                                label = { Text(text = stringResource(labelRes)) }
                            )
                        }
                    }
                    Text(
                        text = stringResource(
                            R.string.api_key_calculated_expiry,
                            Formatters.formatShortDate(calculatedExpiryEpochMs)
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    sanitizedKey?.let { onSave(it, selectedDuration) }
                },
                enabled = sanitizedKey != null
            ) {
                Text(text = stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
private fun HiddenWorkoutsDialog(
    hiddenWorkouts: List<HiddenWorkoutItem>,
    onRestore: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.hidden_workouts_dialog_title)) },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(hiddenWorkouts, key = { it.workoutId }) { workout ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = workout.routineName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = Formatters.formatShortDate(workout.startTimeEpochMs),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = { onRestore(workout.workoutId) }) {
                            Text(text = stringResource(R.string.action_restore))
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_close))
            }
        }
    )
}

private fun openAndroidBackupSettings(context: Context): Boolean {
    val candidates = listOf(
        Intent(Settings.ACTION_PRIVACY_SETTINGS),
        Intent(Settings.ACTION_SETTINGS)
    )
    for (intent in candidates) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val launched = runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        if (launched) return true
    }
    return false
}
