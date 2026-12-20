package com.foqos.android.ui.activitylab

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.foqos.android.data.model.BlockedProfile
import com.foqos.android.data.model.PhysicalUnblockItem
import com.foqos.android.data.model.PhysicalUnblockType
import com.foqos.android.data.repository.ProfileRepository
import com.foqos.android.service.location.LocationAutomationStore
import com.foqos.android.service.nfc.NfcForegroundDispatchManager
import com.foqos.android.ui.physicalunlock.PhysicalUnlockEditor
import com.foqos.android.ui.settings.LocationAutomationSection
import com.foqos.android.ui.settings.LocationAutomationViewModel
import com.foqos.android.ui.profile.ProfileEditPending
import com.foqos.android.ui.common.DurationSliderField
import kotlinx.coroutines.launch

/** A single location toggle, and independent stop / pause authentication selectors. */
@Composable
fun ProfileUnlockPolicySection(
    profile: BlockedProfile,
    editingLocked: Boolean,
    isPersisted: Boolean,
    profileRepository: ProfileRepository,
    nfcDispatchManager: NfcForegroundDispatchManager,
    locationViewModel: LocationAutomationViewModel,
    editor: ProfileEditPending,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val policies = remember(profile.id) { ProfileUnlockPolicyStore(context) }
    val activityStore = remember(profile.id) { ActivityUnlockStore(context) }
    val locationStore = remember(profile.id) { LocationAutomationStore(context) }
    val locationState by remember(profile.id) { locationStore.observeState(profile.id) }
        .collectAsState(initial = null to null)
    val activeArea = editor.locationRule != null && editor.locationEnabled
    val current by profileRepository.observeById(profile.id).collectAsState(initial = null)
    val allProfiles by profileRepository.observeAll().collectAsState(initial = emptyList())
    val currentItems = editor.linkedPhysicalItems
    val catalog = remember { ReusablePhysicalCatalog(context) }
    // Import all existing registrations (including old profiles) without deleting
    // the reusable library when an owner profile is removed.
    val profileItems = allProfiles.flatMap { it.physicalUnblockItems } + currentItems
    // Only committed registrations may enter the shared reusable catalog.
    // Unsaved editor additions stay in currentItems until the parent Save.
    val savedPhysicalItems = allProfiles.flatMap { it.physicalUnblockItems }
    LaunchedEffect(savedPhysicalItems) { catalog.remember(savedPhysicalItems) }
    val reusableItems = (profileItems + catalog.items()).distinctBy { it.id }
    val policy = editor.policy
    var areaDialog by remember { mutableStateOf(false) }
    var closeAreaOnSave by remember { mutableStateOf(false) }
    var credentialsDialog by remember { mutableStateOf(false) }
    var activityDialog by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }

    LaunchedEffect(locationState.first, locationViewModel.status, closeAreaOnSave) {
        if (closeAreaOnSave && locationState.first != null &&
            locationStore.enabled(profile.id) &&
            locationViewModel.status == "このプロファイルの位置範囲を保存しました") {
            areaDialog = false
            closeAreaOnSave = false
        }
    }
    val reusableActivities = editor.library
    val existingActivities = editor.activities
    val mainId = editor.mainConditionId

    fun savePolicy(next: ProfileUnlockPolicy) {
        editor.policy = next
        error = null
    }

    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text("ブロック範囲を使用", style = MaterialTheme.typography.titleSmall)
                Text("範囲外で自動的に一時休止し、手動で完全停止も可能。完全停止後は再入域しても再開しない。",
                    style = MaterialTheme.typography.bodySmall)
            }
            Switch(
                checked = activeArea,
                enabled = !editingLocked,
                onCheckedChange = { enabled ->
                    if (enabled && editor.locationRule == null) {
                        closeAreaOnSave = true
                        areaDialog = true
                    } else {
                        editor.locationEnabled = enabled
                    }
                },
            )
        }
        if (!isPersisted) Text("新規プロファイルの位置範囲・タグも下書きとして設定できるよ。保存で確定する。",
            style = MaterialTheme.typography.bodySmall)
        if (editor.locationRule != null) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("設定中：半径 ${editor.locationRule!!.radiusMeters.toInt()}m",
                    modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                TextButton(enabled = !editingLocked, onClick = {
                    closeAreaOnSave = false
                    areaDialog = true
                }) { Text("範囲を編集") }
            }
        }
        Text("位置範囲の変更も上部の保存ボタンを押すまで反映されないよ。",
            style = MaterialTheme.typography.bodySmall)
        HorizontalDivider()
        Text("停止条件", style = MaterialTheme.typography.titleMedium)
        UnlockDropdown(policy.stop, listOf(
            UnlockMethod.MANUAL to "手動",
            UnlockMethod.NFC to "NFCタグ",
            UnlockMethod.QR to "QRコード",
        ), !editingLocked, onSelected = {
            savePolicy(policy.copy(stop = it, stopCredentialId = if (it == policy.stop) policy.stopCredentialId else null))
        })
        if (policy.stop == UnlockMethod.NFC || policy.stop == UnlockMethod.QR) {
            val kind = if (policy.stop == UnlockMethod.NFC) PhysicalUnblockType.NFC else PhysicalUnblockType.QR_CODE
            CredentialDropdown(
                title = if (kind == PhysicalUnblockType.NFC) "停止に使用するNFCタグ" else "停止に使用するQRコード",
                items = reusableItems.filter { it.type == kind }, selectedId = policy.stopCredentialId,
                enabled = !editingLocked,
                onSelect = { chosen ->
                    editor.linkedPhysicalItems = editor.linkedPhysicalItems.let { old ->
                        if (old.any { it.id == chosen.id }) old else old + chosen
                    }
                    savePolicy(editor.policy.copy(stopCredentialId = chosen.id))
                },
                onAdd = { credentialsDialog = true },
            )
        }
        HorizontalDivider()
        Text("一時休止条件", style = MaterialTheme.typography.titleMedium)
        Text("使用する方法をすべて選んでね。どれか1つ達成すれば一時休止（OR）。すべて未選択なら手動。",
            style = MaterialTheme.typography.bodySmall)
        val methods = policy.enabledPauseMethods()
        listOf(
            UnlockMethod.NFC to "NFCタグ",
            UnlockMethod.QR to "QRコード",
            UnlockMethod.ACTIVITY to "AI動作判定",
        ).forEach { (method, title) ->
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Checkbox(
                    checked = method in methods,
                    enabled = !editingLocked,
                    onCheckedChange = { checked ->
                        val updated = if (checked) methods + method else methods - method
                        var next = policy.copy(pauseMethods = updated)
                        if (checked && (method == UnlockMethod.NFC || method == UnlockMethod.QR)) {
                            val type = if (method == UnlockMethod.NFC)
                                PhysicalUnblockType.NFC else PhysicalUnblockType.QR_CODE
                            val available = reusableItems.filter {
                                it.type == type && it.codeValue.isNotBlank()
                            }
                            // If exactly one candidate exists, make it an actual selection,
                            // not just a name shown in the drop-down.
                            val picked = available.firstOrNull {
                                it.id == policy.pauseCredentialFor(method)
                            } ?: available.singleOrNull()
                            if (picked != null) {
                                editor.linkedPhysicalItems =
                                    editor.linkedPhysicalItems.filterNot { it.id == picked.id } + picked
                                next = if (method == UnlockMethod.NFC)
                                    next.copy(pauseNfcCredentialId = picked.id)
                                else next.copy(pauseQrCredentialId = picked.id)
                            }
                        }
                        savePolicy(next)
                    },
                )
                Text(title)
            }
        }
        if (methods.isEmpty()) {
            Text("手動で一時休止する設定だよ。", style = MaterialTheme.typography.bodySmall)
        }
        if (UnlockMethod.NFC in methods) {
            CredentialDropdown(
                title = "一時休止に使用するNFCタグ",
                items = reusableItems.filter { it.type == PhysicalUnblockType.NFC },
                selectedId = policy.pauseCredentialFor(UnlockMethod.NFC),
                enabled = !editingLocked,
                onSelect = { chosen ->
                    editor.linkedPhysicalItems = editor.linkedPhysicalItems.let { old ->
                        if (old.any { it.id == chosen.id }) old else old + chosen
                    }
                    savePolicy(editor.policy.copy(pauseNfcCredentialId = chosen.id))
                },
                onAdd = { credentialsDialog = true },
            )
            DurationSliderField(
                label = "NFC認証後の一時休止時間",
                value = policy.pauseMinutesFor(UnlockMethod.NFC),
                onValueChange = { savePolicy(policy.copy(pauseNfcMinutes = it)) },
                range = 1..180, enabled = !editingLocked,
            )
        }
        if (UnlockMethod.QR in methods) {
            CredentialDropdown(
                title = "一時休止に使用するQRコード",
                items = reusableItems.filter { it.type == PhysicalUnblockType.QR_CODE },
                selectedId = policy.pauseCredentialFor(UnlockMethod.QR),
                enabled = !editingLocked,
                onSelect = { chosen ->
                    editor.linkedPhysicalItems = editor.linkedPhysicalItems.let { old ->
                        if (old.any { it.id == chosen.id }) old else old + chosen
                    }
                    savePolicy(editor.policy.copy(pauseQrCredentialId = chosen.id))
                },
                onAdd = { credentialsDialog = true },
            )
            DurationSliderField(
                label = "QR認証後の一時休止時間",
                value = policy.pauseMinutesFor(UnlockMethod.QR),
                onValueChange = { savePolicy(policy.copy(pauseQrMinutes = it)) },
                range = 1..180, enabled = !editingLocked,
            )
        }
        if (UnlockMethod.ACTIVITY in methods) {
            Text("AI動作判定の達成セット", style = MaterialTheme.typography.titleSmall)
            ActivityChallengeSetEditor(
                profileId = profile.id,
                editingLocked = editingLocked,
                repository = profileRepository,
                editor = editor,
            )
        }
        if (methods.isEmpty()) {
            DurationSliderField(
                label = "認証後の一時休止時間",
                value = policy.pauseMinutes,
                onValueChange = { savePolicy(policy.copy(pauseMinutes = it)) },
                range = 1..180, enabled = !editingLocked,
            )
        }
        if (error != null) Text(error!!, color = MaterialTheme.colorScheme.error)
    }

    if (areaDialog) {
        Dialog(onDismissRequest = { areaDialog = false; closeAreaOnSave = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxWidth().padding(12.dp),
                shape = MaterialTheme.shapes.large,
                tonalElevation = 12.dp, shadowElevation = 16.dp,
                border = androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.outline)) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("ブロック範囲の設定", style = MaterialTheme.typography.titleLarge)
                    LocationAutomationSection(profile.id, editingLocked, isPersisted, locationViewModel, editor)
                    TextButton(onClick = { areaDialog = false; closeAreaOnSave = false }) { Text("閉じる") }
                }
            }
        }
    }

    if (credentialsDialog) {
        Dialog(onDismissRequest = { credentialsDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxWidth().padding(12.dp),
                shape = MaterialTheme.shapes.large, tonalElevation = 12.dp,
                shadowElevation = 16.dp,
                border = androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.outline)) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp)) {
                    Text("NFC・QRコードを登録", style = MaterialTheme.typography.titleLarge)
                    PhysicalUnlockEditor(profile.id, profileRepository, nfcDispatchManager,
                        editingLocked = editingLocked, editor = editor)
                    Text("登録したらここを閉じ、条件の選択欄からタグ・コードを選んでね",
                        style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { credentialsDialog = false }) { Text("閉じる") }
                }
            }
        }
    }
    if (activityDialog) {
        Dialog(onDismissRequest = { activityDialog = false; refresh++ },
            properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxWidth().padding(12.dp),
                shape = MaterialTheme.shapes.large, tonalElevation = 12.dp,
                shadowElevation = 16.dp,
                border = androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.outline)) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp)) {
                    Text("動作判定を登録", style = MaterialTheme.typography.titleLarge)
                    MovementLibrarySection(allProfiles, editingLocked, editor)
                    TextButton(onClick = { activityDialog = false; refresh++ }) { Text("閉じる") }
                }
            }
        }
    }
}

@Composable
private fun UnlockDropdown(
    value: UnlockMethod, options: List<Pair<UnlockMethod, String>>,
    enabled: Boolean, onSelected: (UnlockMethod) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        OutlinedButton(enabled = enabled, onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text(options.firstOrNull { it.first == value }?.second ?: "選択")
            Spacer(Modifier.weight(1f))
            Text("▾")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (method, label) ->
                DropdownMenuItem(text = { Text(label) }, onClick = {
                    onSelected(method)
                    expanded = false
                })
            }
        }
    }
}

@Composable
private fun CredentialDropdown(
    title: String, items: List<PhysicalUnblockItem>, selectedId: String?,
    enabled: Boolean, onSelect: (PhysicalUnblockItem) -> Unit, onAdd: () -> Unit,
) {
    Text(title, style = MaterialTheme.typography.bodySmall)
    var expanded by remember { mutableStateOf(false) }
    val selected = items.firstOrNull { it.id == selectedId }
    Box(Modifier.fillMaxWidth()) {
        OutlinedButton(enabled = enabled, onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text(selected?.name ?: "登録済みから選択")
            Spacer(Modifier.weight(1f))
            Text("▾")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            items.forEach { item ->
                DropdownMenuItem(text = { Text(item.name) }, onClick = {
                    onSelect(item)
                    expanded = false
                })
            }
            if (items.isEmpty()) {
                DropdownMenuItem(text = { Text("まだ登録されていないよ") }, enabled = false, onClick = {})
            }
        }
    }
    if (selected == null) {
        Text("この条件のタグ・コードが未設定。選択するまでブロックを開始できないよ",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
    OutlinedButton(onClick = onAdd, enabled = enabled) { Text("＋ 新しく登録") }
}

/** The booking delay is independent from the retry cooldown after a pause. */
@Composable
fun PauseReservationSettingsSection(editingLocked: Boolean, editor: ProfileEditPending) {
    val minimum = editor.policy.reservationMinimumDelayMinutes
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("休止予約はブロック画面から指定する。予約から休止開始までの最短待機時間を設定するよ。",
            style = MaterialTheme.typography.bodySmall)
        Text("最低 ${minimum / 60}時間 ${minimum % 60}分", style = MaterialTheme.typography.titleMedium)
        DurationSliderField(
            label = "予約の最低待機時間（時間）",
            value = minimum / 60,
            onValueChange = { editor.policy = editor.policy.copy(
                reservationMinimumDelayMinutes = (it * 60 + minimum % 60).coerceIn(0, 10080)) },
            range = 0..168, unit = "時間", enabled = !editingLocked,
        )
        DurationSliderField(
            label = "予約の最低待機時間（分）",
            value = minimum % 60,
            onValueChange = { editor.policy = editor.policy.copy(
                reservationMinimumDelayMinutes = ((minimum / 60) * 60 + it).coerceIn(0, 10080)) },
            range = 0..59, enabled = !editingLocked,
        )
    }
}

/** Cooldown settings belong immediately above periodic access, not inside the proof picker. */
@Composable
fun PauseRetryCooldownSection(profileId: String, editingLocked: Boolean, editor: ProfileEditPending) {
    val policy = editor.policy.copy(retryCooldownMinutes = editor.cooldownMinutes)
    fun save(value: Int) { editor.cooldownMinutes = value.coerceIn(0, 24 * 60 + 59) }
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("一時休止が終了して再ブロックされた時刻から計測。待機中は再挑戦できない。0時間0分なら制限なし。",
            style = MaterialTheme.typography.bodySmall)
        Text("${policy.retryCooldownMinutes / 60}時間 ${policy.retryCooldownMinutes % 60}分",
            style = MaterialTheme.typography.titleMedium)
        DurationSliderField(
            label = "時間", value = policy.retryCooldownMinutes / 60,
            onValueChange = { save(it * 60 + policy.retryCooldownMinutes % 60) },
            range = 0..24, enabled = !editingLocked, unit = "時間",
        )
        DurationSliderField(
            label = "分", value = policy.retryCooldownMinutes % 60,
            onValueChange = { save((policy.retryCooldownMinutes / 60) * 60 + it) },
            range = 0..59, enabled = !editingLocked,
        )
    }
}
