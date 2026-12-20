package com.foqos.android.ui.home

import com.foqos.android.service.session.FocusUsageCounterStore

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import android.content.Intent
import com.foqos.android.service.overlay.BlockOverlayActivity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.foqos.android.R
import com.foqos.android.BuildConfig
import com.foqos.android.data.model.StrategyPauseTimerData
import com.foqos.android.ui.activitylab.UnlockMethod
import com.foqos.android.ui.activitylab.ProfileUnlockPolicyStore
import com.foqos.android.data.model.PhysicalUnblockType
import com.foqos.android.service.session.FullScreenModeStore
import com.foqos.android.service.session.TimedActionStore
import com.foqos.android.receiver.TimedActionReceiver
import com.foqos.android.service.session.PeriodicAccessStore
import com.foqos.android.service.session.PeriodicAccessSchedule
import com.foqos.android.data.model.BlockedProfile
import com.foqos.android.domain.strategy.StrategyRegistry
import com.foqos.android.ui.common.formatScheduleSummary
import com.foqos.android.ui.common.strategyEmoji
import com.foqos.android.ui.common.DeveloperUiVisibility
import com.foqos.android.ui.insights.charts.HeatmapChart
import com.foqos.android.ui.insights.charts.MonthlyGridChart
import com.foqos.android.ui.insights.charts.WeeklyBarChart
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onCreateProfile: () -> Unit,
    onEditProfile: (String) -> Unit,
    onOpenInsights: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTimedActionSettings: () -> Unit = {},
    onOpenActiveSession: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
                viewModel.refreshLocationState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
    }

    val context = LocalContext.current
    val fullScreenStore = remember(context) { FullScreenModeStore(context) }
    val timedActionStore = remember(context) { TimedActionStore(context) }
    val periodicStore = remember(context) { PeriodicAccessStore(context) }
    val unlockStore = remember(context) { ProfileUnlockPolicyStore(context) }
    var periodicNow by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            periodicNow = System.currentTimeMillis()
            delay(1_000L)
        }
    }
    var deleteCandidate by remember { mutableStateOf<BlockedProfile?>(null) }
    var showBookmarkDialog by remember { mutableStateOf(false) }
    var bookmarkTitle by remember { mutableStateOf("") }
    var bookmarkUrl by remember { mutableStateOf("") }
    var bookmarkError by remember { mutableStateOf<String?>(null) }
    var bookmarkRefresh by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(uiState.loading, uiState.profiles.map { it.id }) {
        if (!uiState.loading && fullScreenStore.migrateProfileBookmarks(uiState.profiles.map { it.id })) {
            bookmarkRefresh++
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    IconButton(onClick = { showBookmarkDialog = true }) {
                        Icon(Icons.Filled.Bookmarks, contentDescription = "ブックマークを管理")
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.home_settings_action))
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onCreateProfile,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.home_create_profile_action))
            }
        },
        bottomBar = {
            AnimatedVisibility(visible = uiState.activeSession != null) {
                val session = uiState.activeSession
                val profile = uiState.activeProfile
                if (session != null && profile != null) {
                    ActiveSessionBar(
                        profileName = if (uiState.activeSessions.size > 1) "${profile.name} ほか${uiState.activeSessions.size - 1}件" else profile.name,
                        sessionId = session.id,

                    )
                }
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                AnimatedVisibility(visible = uiState.permissionsMissing) {
                    AlertBanner(
                        text = stringResource(R.string.home_alert_permissions_missing),
                        onClick = onOpenSettings,
                    )
                }
            }
            item {
                AnimatedVisibility(visible = uiState.scheduleOutOfSync) {
                    AlertBanner(
                        text = stringResource(R.string.home_alert_schedule_out_of_sync),
                        onClick = {},
                    )
                }
            }

            if (BuildConfig.DEBUG && DeveloperUiVisibility.showDiagnosticControls && uiState.locationRule != null) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("開発用・位置範囲の擬似切替", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "現在の判定: " + when (uiState.locationInside) {
                                    true -> "範囲内"
                                    false -> "範囲外"
                                    null -> "未判定"
                                },
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { viewModel.simulateLocation(true) }) {
                                    Text("範囲に入る")
                                }
                                Button(onClick = { viewModel.simulateLocation(false) }) {
                                    Text("範囲から出る")
                                }
                            }
                            Text("次の実際の入退出イベントまで手動状態を維持", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            if (uiState.profiles.isEmpty()) {
                item { EmptyProfilesState(onCreateProfile = onCreateProfile) }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("ブックマーク", style = MaterialTheme.typography.titleMedium)
                            TextButton(onClick = { showBookmarkDialog = true }) { Text("登録・管理") }
                        }
                        bookmarkRefresh
                        val bookmarks = fullScreenStore.globalBookmarks()
                        Text(
                            if (bookmarks.isEmpty()) "登録されたブックマークはありません"
                            else "${bookmarks.size}件登録済み。許可したサイトのみ全画面ブロックに表示される。",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onOpenTimedActionSettings,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("期限付きアクション", style = MaterialTheme.typography.titleMedium)
                            Text("必要な動作・制限時間・休止対象・アラームの設定",
                                style = MaterialTheme.typography.bodySmall)
                        }
                        Text("設定")
                    }
                }
                val running = timedActionStore.read()
                if (running != null) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("実行中：${running.title}",
                                style = MaterialTheme.typography.titleSmall)
                            val seconds = ((running.deadlineMillis - periodicNow) / 1000L)
                                .coerceAtLeast(0L)
                            Text(
                                if (running.expired || seconds == 0L) "期限切れ・アラーム対象"
                                else "残り ${seconds / 60}分${seconds % 60}秒",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            if (running.expired || seconds == 0L) {
                                OutlinedButton(onClick = {
                                    context.sendBroadcast(Intent(
                                        context, TimedActionReceiver::class.java,
                                    ).apply {
                                        action = TimedActionReceiver.ACTION_SILENCE
                                        putExtra(TimedActionReceiver.EXTRA_ACTION_ID, running.id)
                                    })
                                }) { Text("アラームを止める") }
                            }
                            TextButton(onClick = { timedActionStore.clear() }) {
                                Text("アクションを中止")
                            }
                        }
                    }
                }
            }
            item {
                ActivityChartCard(
                    uiState = uiState,
                    onChartTypeSelected = viewModel::setChartType,
                )
            }

            if (uiState.profiles.isNotEmpty()) {
                items(uiState.profiles, key = { it.id }) { profile ->
                    val session = uiState.activeSessions.firstOrNull { it.profileId == profile.id }
                    val recurringConfig = periodicStore.read(profile.id)
                    val anchor = session?.let {
                        maxOf(it.startTime.toEpochMilli(),
                            it.pauseEndTime?.toEpochMilli() ?: 0L,
                            it.breakEndTime?.toEpochMilli() ?: 0L)
                    } ?: 0L
                    val activatedAt = session?.let { periodicStore.activatedAt(profile.id, it.id, anchor) } ?: 0L
                    val recurringActive = session != null && PeriodicAccessSchedule.isActive(
                        recurringConfig, anchor, activatedAt, periodicNow)
                    val activitySelection = session?.let {
                        com.foqos.android.ui.activitylab.ActivityUnlockStore(context)
                            .selection(profile.id, it.id)
                    }
                    val recurringEligible = session != null && activitySelection == null &&
                        !session.isPauseActive() &&
                        !session.isBreakActive() && !recurringActive &&
                        PeriodicAccessSchedule.isAvailable(recurringConfig, anchor, activatedAt, periodicNow)
                    ProfileCard(
                        profile = profile,
                        isActive = session != null,
                        activeSession = session,
                        isLocationProfile = profile.id in uiState.locationStates,
                        locationInside = uiState.locationStates[profile.id]?.second,
                        fullScreenMode = fullScreenStore.enabled(profile.id),
                        periodicEligible = recurringEligible,
                        periodicActive = recurringActive,
                        periodicRemainingSeconds = if (recurringEligible) recurringConfig.accessMinutes.toLong() * 60L
                            else if (session != null) (
                                PeriodicAccessSchedule.remainingMillis(recurringConfig, anchor, activatedAt, periodicNow) + 999L
                            ) / 1000L else 0L,
                        independentUnlock = if (unlockStore.configured(profile.id)) unlockStore.read(profile.id) else null,
                        onStopRequested = { viewModel.stopActiveSession(profile.id) },
                        onCardClick = { onEditProfile(profile.id) },
                        onPlayStop = {
                            if (session != null && recurringEligible) {
                                viewModel.activatePeriodicAccess(profile.id)
                            } else if (session != null && unlockStore.configured(profile.id)) {
                                val policy = unlockStore.read(profile.id)
                                if (profile.id in uiState.locationStates &&
                                    uiState.locationStates[profile.id]?.second == false) {
                                    viewModel.onLocationProfileAction(profile.id)
                                } else if (policy.pause == UnlockMethod.NFC ||
                                    policy.pause == UnlockMethod.ACTIVITY) {
                                    context.startActivity(Intent(context, BlockOverlayActivity::class.java).apply {
                                        putExtra(BlockOverlayActivity.EXTRA_PACKAGE_NAME,
                                            BlockOverlayActivity.FULL_SCREEN_HOME_TARGET)
                                        putExtra(BlockOverlayActivity.EXTRA_LOCATION_PAUSE_REQUEST, true)
                                        putExtra(BlockOverlayActivity.EXTRA_PROFILE_ID, profile.id)
                                    })
                                } else {
                                    viewModel.requestConfiguredPause(profile.id)
                                }
                            } else if (session != null) {
                                if (recurringEligible) {
                                    viewModel.activatePeriodicAccess(profile.id)
                                } else if (profile.id in uiState.locationStates) {
                                    val strategy = StrategyRegistry.byId(profile.strategyId)
                                    val inside = uiState.locationStates[profile.id]?.second == true
                                    val requiresNfc = strategy.usesNfc ||
                                        profile.physicalUnblockItems.any { it.type == PhysicalUnblockType.NFC }
                                    if (inside && requiresNfc) {
                                        // Display the existing NFC-capable shield; a tap alone
                                        // must not pause the session.
                                        context.startActivity(Intent(context, BlockOverlayActivity::class.java).apply {
                                            putExtra(
                                                BlockOverlayActivity.EXTRA_PACKAGE_NAME,
                                                BlockOverlayActivity.FULL_SCREEN_HOME_TARGET,
                                            )
                                            putExtra(BlockOverlayActivity.EXTRA_LOCATION_PAUSE_REQUEST, true)
                                            putExtra(BlockOverlayActivity.EXTRA_PROFILE_ID, profile.id)
                                        })
                                    } else {
                                        viewModel.onLocationProfileAction(profile.id)
                                    }
                                } else viewModel.stopActiveSession(profile.id)
                            } else {
                                viewModel.startProfile(profile.id)
                            }
                        },
                        onEdit = { onEditProfile(profile.id) },
                        onInsights = { onOpenInsights(profile.id) },
                        onDuplicate = { viewModel.duplicateProfile(profile.id) },
                        onDeleteRequested = { deleteCandidate = profile },
                    )
                }
            }
        }
    }

    if (showBookmarkDialog) {
        AlertDialog(
            onDismissRequest = { showBookmarkDialog = false },
            title = { Text("ブックマークの登録・管理") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 450.dp)
                        .verticalScroll(androidx.compose.foundation.rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("登録先はFoqos共通。ブロック画面に表示するには、対象プロファイルでサイトの許可も必要。",
                        style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = bookmarkTitle,
                        onValueChange = { bookmarkTitle = it },
                        label = { Text("名前") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = bookmarkUrl,
                        onValueChange = { bookmarkUrl = it },
                        label = { Text("URL（https://...）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        enabled = bookmarkTitle.isNotBlank() && bookmarkUrl.isNotBlank(),
                        onClick = {
                            if (fullScreenStore.saveGlobalBookmark(bookmarkTitle, bookmarkUrl)) {
                                bookmarkTitle = ""
                                bookmarkUrl = ""
                                bookmarkError = null
                                bookmarkRefresh++
                            } else bookmarkError = "名前と有効なHTTPS URLを入力してね"
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("登録") }
                    bookmarkError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    fullScreenStore.globalBookmarks().toSortedMap().forEach { (url, label) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(label, style = MaterialTheme.typography.bodyMedium)
                                Text(url, style = MaterialTheme.typography.bodySmall)
                            }
                            TextButton(onClick = {
                                fullScreenStore.removeGlobalBookmark(url)
                                bookmarkRefresh++
                            }) { Text("削除") }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBookmarkDialog = false }) { Text("閉じる") }
            },
        )
    }

    deleteCandidate?.let { profile ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text(stringResource(R.string.home_delete_profile_title)) },
            text = { Text(stringResource(R.string.home_delete_profile_message, profile.name)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteProfile(profile.id)
                    deleteCandidate = null
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun AlertBanner(text: String, onClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActivityChartCard(uiState: HomeViewModel.UiState, onChartTypeSelected: (ChartType) -> Unit) {
    var menuExpanded by remember { mutableStateOf(false) }

    Card(modifier = Modifier.fillMaxWidth().animateContentSize()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = stringResource(R.string.home_activity_title), style = MaterialTheme.typography.titleMedium)
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.home_chart_type_action))
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.chart_type_heatmap)) }, onClick = {
                            onChartTypeSelected(ChartType.HEATMAP); menuExpanded = false
                        })
                        DropdownMenuItem(text = { Text(stringResource(R.string.chart_type_weekly)) }, onClick = {
                            onChartTypeSelected(ChartType.WEEKLY); menuExpanded = false
                        })
                        DropdownMenuItem(text = { Text(stringResource(R.string.chart_type_monthly)) }, onClick = {
                            onChartTypeSelected(ChartType.MONTHLY); menuExpanded = false
                        })
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            when (uiState.chartType) {
                ChartType.HEATMAP -> HeatmapChart(days = uiState.heatmapDays)
                ChartType.WEEKLY -> uiState.weeklyAggregation?.let { WeeklyBarChart(aggregation = it) }
                ChartType.MONTHLY -> uiState.monthlyAggregation?.let { MonthlyGridChart(aggregation = it) }
            }
        }
    }
}

@Composable
private fun EmptyProfilesState(onCreateProfile: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(text = "🎯", style = MaterialTheme.typography.displayMedium)
        Text(
            text = stringResource(R.string.home_empty_title),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.home_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onCreateProfile) { Text(stringResource(R.string.home_empty_cta)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfileCard(
    profile: BlockedProfile,
    isActive: Boolean,
    activeSession: com.foqos.android.data.model.BlockedProfileSession? = null,
    isLocationProfile: Boolean = false,
    locationInside: Boolean? = null,
    fullScreenMode: Boolean = false,
    periodicEligible: Boolean = false,
    periodicActive: Boolean = false,
    periodicRemainingSeconds: Long = 0L,
    onCardClick: () -> Unit,
    onPlayStop: () -> Unit,
    independentUnlock: com.foqos.android.ui.activitylab.ProfileUnlockPolicy? = null,
    onStopRequested: () -> Unit = {},
    onEdit: () -> Unit,
    onInsights: () -> Unit,
    onDuplicate: () -> Unit,
    onDeleteRequested: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val strategy = StrategyRegistry.byId(profile.strategyId)
    val blockedCount = profile.blockedPackages.size + profile.domains.size
    val locationProtected = isActive && isLocationProfile && locationInside == true
    val isPaused = activeSession?.isPauseActive() == true
    // While paused and inside: no further pause action. Paused and outside:
    // explicitly offer full Stop, because location status has priority.
    val showControl = !isActive || (!isPaused && !periodicActive) || (isLocationProfile && locationInside == false)


    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        colors = CardDefaults.cardColors(
            containerColor = if (isActive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        ),
        onClick = onCardClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(text = strategyEmoji(strategy), style = MaterialTheme.typography.headlineSmall)

            Column(modifier = Modifier.weight(1f)) {
                Text(text = profile.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = if (fullScreenMode) "全画面集中モード" else "アプリブロックモード",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (independentUnlock == null) {
                    Text(
                        text = strategy.name,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = pluralizeBlockedCount(blockedCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (BuildConfig.DEBUG) {
                    Text(
                        "DEBUG: NFC登録 ${profile.physicalUnblockItems.count { it.type == PhysicalUnblockType.NFC }}件",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (isLocationProfile) {
                    Text(
                        text = "位置連動：" + when (locationInside) {
                            true -> "範囲内"
                            false -> "範囲外"
                            null -> "判定待ち"
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (isActive && isLocationProfile && locationInside == false) {
                    Text("範囲外：自動一時休止中", style = MaterialTheme.typography.bodySmall)
                }
                if (isActive && (periodicEligible || periodicActive)) {
                    Text(
                        if (periodicActive) "周期休憩中：残り %d:%02d".format(
                            periodicRemainingSeconds / 60, periodicRemainingSeconds % 60)
                        else "周期休憩が使用可能：残り %d:%02d".format(
                            periodicRemainingSeconds / 60, periodicRemainingSeconds % 60),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (activeSession?.isPauseActive() == true) {
                    var nowMillis by remember(activeSession.id) { mutableStateOf(System.currentTimeMillis()) }
                    LaunchedEffect(activeSession.id, activeSession.pauseStartTime) {
                        while (true) {
                            nowMillis = System.currentTimeMillis()
                            delay(1000L)
                        }
                    }
                    val independentlySavedDuration =
                        com.foqos.android.ui.activitylab.ActivityUnlockStore(
                            androidx.compose.ui.platform.LocalContext.current
                        ).pauseMinutes(activeSession.id)
                    val pauseMinutes = independentlySavedDuration ?: if (profile.strategyId ==
                        com.foqos.android.domain.strategy.NfcPauseTimerBlockingStrategy.ID
                    ) StrategyPauseTimerData.fromJsonOrNull(profile.strategyDataJson).pauseDurationInMinutes
                    else profile.breakTimeInMinutes.coerceAtLeast(1)
                    val elapsedMs = nowMillis - (activeSession.pauseStartTime?.toEpochMilli() ?: nowMillis)
                    val leftSeconds = ((pauseMinutes * 60_000L - elapsedMs).coerceAtLeast(0L) + 999L) / 1000L
                    Text("一時休止中：残り ${leftSeconds / 60}分${leftSeconds % 60}秒",
                        style = MaterialTheme.typography.bodySmall)
                }
                profile.schedule?.takeIf { it.isConfigured }?.let { schedule ->
                    Text(
                        text = formatScheduleSummary(schedule),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (showControl) {
                IconButton(onClick = onPlayStop) {
                    Icon(
                        imageVector = when {
                            periodicEligible -> Icons.Filled.Pause
                            isActive && independentUnlock != null -> Icons.Filled.Pause
                            isActive && isLocationProfile && locationInside == true -> Icons.Filled.Pause
                            isActive -> Icons.Filled.Stop
                            else -> Icons.Filled.PlayArrow
                        },
                        contentDescription = when {
                            periodicEligible -> "周期休憩を開始"
                            isActive && independentUnlock != null -> "一時休止"
                            isActive && isLocationProfile && locationInside == true -> "一時休止"
                            isActive -> stringResource(R.string.home_stop_action)
                            else -> stringResource(R.string.home_start_action)
                        },
                    )
                }
            }

            if (isActive && independentUnlock != null &&
                !(independentUnlock.stop == UnlockMethod.MANUAL &&
                    isLocationProfile && locationInside == true)) {
                IconButton(onClick = onStopRequested) {
                    Icon(Icons.Filled.Stop, contentDescription = "完全停止")
                }
            }


            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.home_profile_menu_action))
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.action_edit)) }, onClick = { menuExpanded = false; onEdit() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.home_menu_insights)) }, onClick = { menuExpanded = false; onInsights() })
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.home_menu_duplicate)) },
                        enabled = !locationProtected,
                        onClick = { menuExpanded = false; if (!locationProtected) onDuplicate() },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_delete)) },
                        enabled = !locationProtected,
                        onClick = { menuExpanded = false; if (!locationProtected) onDeleteRequested() },
                    )
                }
            }
        }
    }
}

private fun pluralizeBlockedCount(count: Int): String = if (count == 1) "1 app/site blocked" else "$count apps/sites blocked"

@Composable
private fun ActiveSessionBar(profileName: String, sessionId: String) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val counter = remember(sessionId) { FocusUsageCounterStore(context) }
    var usageMillis by remember(sessionId) { androidx.compose.runtime.mutableLongStateOf(0L) }
    LaunchedEffect(sessionId) {
        while (true) {
            usageMillis = counter.elapsedMillis(sessionId)
            delay(1_000L)
        }
    }
    val elapsed = Duration.ofMillis(usageMillis)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(text = profileName, style = MaterialTheme.typography.titleSmall)
                Text(text = formatDuration(elapsed), style = MaterialTheme.typography.bodySmall)
            }
            Text("ブロック中", style = MaterialTheme.typography.labelMedium)
        }
    }
}

private fun formatDuration(duration: Duration): String {
    val totalSeconds = duration.seconds
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(java.util.Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(java.util.Locale.US, "%d:%02d", minutes, seconds)
    }
}
