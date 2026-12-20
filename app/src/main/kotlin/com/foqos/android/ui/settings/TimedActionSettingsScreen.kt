package com.foqos.android.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.RadioButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.foqos.android.ui.home.HomeViewModel
import com.foqos.android.service.session.TimedActionSettings
import com.foqos.android.service.session.TimedActionSettingsStore
import com.foqos.android.service.session.FullScreenModeStore
import com.foqos.android.service.session.TimedActionProof
import com.foqos.android.ui.activitylab.ReusablePhysicalCatalog
import com.foqos.android.data.model.PhysicalUnblockItem
import com.foqos.android.data.model.PhysicalUnblockType

/** Configuration is global: the shield can start only one action timer at a time. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimedActionSettingsScreen(
    onBack: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val profiles = state.profiles
    val context = LocalContext.current
    val store = remember(context) { TimedActionSettingsStore(context) }
    val fullScreenStore = remember(context) { FullScreenModeStore(context) }
    val editingLocked = state.loading || state.activeSessions.any { session ->
        fullScreenStore.enabled(session.profileId)
    }
    val catalog = remember(context) { ReusablePhysicalCatalog(context) }
    val availableCredentials = (
        catalog.items() + profiles.flatMap { it.physicalUnblockItems }
    ).distinctBy { it.id }
    var draft by remember { mutableStateOf(store.read()) }
    var saved by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    @Composable
    fun NumericSetting(title: String, value: Int, onUpdate: (Int) -> Unit) {
        OutlinedTextField(
            value = value.toString(),
            onValueChange = { text ->
                text.toIntOrNull()?.takeIf { it in 1..1440 }?.let {
                    onUpdate(it)
                    saved = false
                }
            },
            label = { Text(title) },
            enabled = !editingLocked,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("期限付きアクションの設定") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "戻る")
                    }
                },
            )
        },
    ) { inset ->
        Column(
            modifier = Modifier.fillMaxSize().padding(inset)
                .verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (editingLocked) {
                Text(
                    if (state.loading) "プロファイルの状態を確認中。設定はまだ変更できないよ。"
                    else "全画面ブロックのプロファイルが稼働中のため、期限付きアクションの設定は変更できないよ。完全停止すると編集できる。",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Text("一時休止するために必要なアクション", style = MaterialTheme.typography.titleMedium)
            listOf(
                TimedActionProof.MANUAL to "自己申告（完了ボタン）",
                TimedActionProof.NFC to "NFCタグ",
                TimedActionProof.QR to "QRコード",
            ).forEach { (mode, title) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(
                        enabled = !editingLocked,
                        selected = draft.proof == mode,
                        onClick = {
                            draft = draft.copy(proof = mode, credentialId = null, credentialCode = null)
                            saved = false
                        },
                    )
                    Text(title)
                }
            }
            if (draft.proof == TimedActionProof.MANUAL) {
                OutlinedTextField(
                    value = draft.requiredAction,
                    onValueChange = {
                        draft = draft.copy(requiredAction = it.take(150))
                        saved = false
                    },
                    enabled = !editingLocked,
                    label = { Text("完了する作業・動作") },
                    supportingText = { Text("自己申告で完了する設定だよ。") },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                val requestedType = if (draft.proof == TimedActionProof.NFC)
                    PhysicalUnblockType.NFC else PhysicalUnblockType.QR_CODE
                Text("使用する登録済み${if (draft.proof == TimedActionProof.NFC) "NFCタグ" else "QRコード"}",
                    style = MaterialTheme.typography.titleSmall)
                val available = availableCredentials.filter {
                    it.type == requestedType && it.codeValue.isNotBlank()
                }
                if (available.isEmpty()) {
                    Text("登録済みのコードがないよ。先にプロファイルのNFC・QR登録から追加してね。",
                        color = MaterialTheme.colorScheme.error)
                }
                available.forEach { credential ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            enabled = !editingLocked,
                            selected = draft.credentialId == credential.id,
                            onClick = {
                                draft = draft.copy(
                                    credentialId = credential.id,
                                    credentialCode = PhysicalUnblockItem.normalizeCodeValue(
                                        credential.codeValue),
                                )
                                saved = false
                            },
                        )
                        Text(credential.name)
                    }
                }
                Text("登録済みのタグ・コードと一致したときだけ完了。期限切れならアラームは止まるけど、休止報酬は付かない。",
                    style = MaterialTheme.typography.bodySmall)
            }
            Text("休止先として選べるプロファイル", style = MaterialTheme.typography.titleMedium)
            if (profiles.isEmpty()) Text("プロファイルを作成するとここに表示されるよ")
            profiles.forEach { profile ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        enabled = !editingLocked,
                        checked = profile.id in draft.eligibleProfileIds,
                        onCheckedChange = { enabled ->
                            draft = draft.copy(eligibleProfileIds =
                                if (enabled) draft.eligibleProfileIds + profile.id
                                else draft.eligibleProfileIds - profile.id)
                            saved = false
                        },
                    )
                    Text(profile.name)
                }
            }
            Text("制限時間", style = MaterialTheme.typography.titleMedium)
            NumericSetting("デフォルトの制限時間（分）", draft.defaultDeadlineMinutes) {
                draft = draft.copy(defaultDeadlineMinutes = it)
            }
            NumericSetting("選べる制限時間の最大値（分）", draft.maxDeadlineMinutes) {
                draft = draft.copy(maxDeadlineMinutes = it)
            }
            Text("一時休止時間", style = MaterialTheme.typography.titleMedium)
            NumericSetting("デフォルトの一時休止時間（分）", draft.defaultPauseMinutes) {
                draft = draft.copy(defaultPauseMinutes = it)
            }
            NumericSetting("選べる一時休止時間の最大値（分）", draft.maxPauseMinutes) {
                draft = draft.copy(maxPauseMinutes = it)
            }
            Text("アラーム", style = MaterialTheme.typography.titleMedium)
            NumericSetting("停止ボタンを押した後、再び鳴るまでの間隔（分）", draft.alarmRepeatMinutes) {
                draft = draft.copy(alarmRepeatMinutes = it)
            }
            Text("期限超過後は、アラームを停止してもアクション完了または中止まで再通知する。",
                style = MaterialTheme.typography.bodySmall)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (saved) Text("保存したよ", color = MaterialTheme.colorScheme.primary)
            Button(
                enabled = !editingLocked,
                onClick = {
                // Recheck live session state, not only the previous composition snapshot.
                if (viewModel.uiState.value.loading ||
                    viewModel.uiState.value.activeSessions.any { session ->
                        fullScreenStore.enabled(session.profileId)
                    }) {
                    error = "全画面ブロック稼働中は変更できないよ。完全停止してから保存してね。"
                    return@Button
                }
                val requiredType = when (draft.proof) {
                    TimedActionProof.NFC -> PhysicalUnblockType.NFC
                    TimedActionProof.QR -> PhysicalUnblockType.QR_CODE
                    TimedActionProof.MANUAL -> null
                }
                val invalid = draft.requiredAction.isBlank() ||
                    draft.defaultDeadlineMinutes > draft.maxDeadlineMinutes ||
                    draft.defaultPauseMinutes > draft.maxPauseMinutes ||
                    draft.maxPauseMinutes > 180 ||
                    draft.alarmRepeatMinutes !in 1..180 ||
                    (draft.proof != TimedActionProof.MANUAL &&
                        (draft.credentialId.isNullOrBlank() ||
                            draft.credentialCode.isNullOrBlank() ||
                            availableCredentials.none { item ->
                                item.id == draft.credentialId &&
                                    item.type == requiredType &&
                                    PhysicalUnblockItem.normalizeCodeValue(item.codeValue) ==
                                        draft.credentialCode
                            }))
                if (invalid) error = "初期値・上限またはNFC/QRの選択を確認してね。休止時間と繰り返し間隔の上限は180分。"
                else {
                    val ok = store.save(draft)
                    saved = ok
                    error = if (ok) null else "保存できなかったよ"
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("設定を保存") }
        }
    }
}
