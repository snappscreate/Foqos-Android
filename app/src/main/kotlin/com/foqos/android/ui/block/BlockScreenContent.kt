package com.foqos.android.ui.block

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.ui.viewinterop.AndroidView
import android.widget.ImageView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Remaining soft-unblock allowance to offer on the block screen, if any. */
data class SoftUnblockInfo(val remainingOpens: Int, val accessMinutes: Int)

/**
 * One curated "fun block message" bundle, ported from iOS's
 * `ShieldConfigurationExtension.getFunBlockMessage` - keeps the tone light/encouraging rather than
 * scolding, matching the iOS shield's design intent.
 */
private data class FunMessage(val emoji: String, val title: String, val subtitle: (String) -> String)

private val FUN_MESSAGES = listOf(
    FunMessage("📵", "今はお休み") { name -> "${name}は後でも開ける。今やることを優先しよう。" },
    FunMessage("🧠", "ちょっと確認") { name -> "${name}を開くのは本当に必要？ それとも習慣？" },
    FunMessage("🎯", "目標に集中") { _ -> "目の前のことを一つ終わらせてから考えよう。" },
    FunMessage("⏳", "あと少しだけ") { _ -> "まず2分だけ、やるべきことを進めてみよう。" },
    FunMessage("🛡️", "集中を守ろう") { _ -> "自分で決めた時間を守っているところだよ。" },
    FunMessage("🔒", "今はブロック中") { _ -> "誘惑から離れて、やりたいことに戻ろう。" },
    FunMessage("🧱", "境界線を引こう") { _ -> "決めたルールを、今日も大切に。" },
    FunMessage("✨", "時間を取り戻そう") { _ -> "今日の小さな集中が、後で効いてくる。" },
    FunMessage("🌱", "自分のペースで") { _ -> "焦らず、ひとつずつ進めればいい。" },
    FunMessage("🌐", "寄り道はあとで") { name -> "${name}を見るのは、集中時間が終わってから。" },

)

/**
 * Deterministically (but not obviously repetitively) picks a [FunMessage] for [seedText] - mirrors
 * iOS's stable-per-title hashing so the same blocked app tends to show the same tone within a day,
 * without needing a random-number generator here.
 */
private fun pickFunMessage(seedText: String): FunMessage {
    val hash = seedText.fold(0) { acc, c -> acc * 31 + c.code }
    val index = (hash.takeIf { it >= 0 } ?: -hash).mod(FUN_MESSAGES.size)
    return FUN_MESSAGES[index]
}

/**
 * Full-screen block overlay content shown over a blocked app/website. Pure Compose function so it
 * can be previewed/iterated on without the surrounding [android.app.Activity] plumbing -
 * [com.foqos.android.service.overlay.BlockOverlayActivity] supplies all the state.
 */
@Composable
fun BlockScreenContent(
    profileName: String,
    blockedLabel: String,
    sessionStartEpochMillis: Long,
    softUnblockInfo: SoftUnblockInfo?,
    onGoBack: () -> Unit,
    onOpenFoqosHome: () -> Unit = onGoBack,
    onOpenAllowedApps: (() -> Unit)? = null,
    onOpenAndroidSettings: (() -> Unit)? = null,
    onOpenTemporarily: () -> Unit,
    onActivityChallenge: (() -> Unit)? = null,
    onScanPauseQr: (() -> Unit)? = null,
    selectedActivityLabel: String? = null,
    onChooseSubActivity: (() -> Unit)? = null,
    configuredStopAvailable: Boolean = false,
    configuredStopSelected: Boolean = false,
    onSelectConfiguredStop: () -> Unit = {},
    periodicPauseAvailable: Boolean = false,
    periodicPauseRemainingSeconds: Long = 0L,
    onActivatePeriodicPause: () -> Unit = {},
    onTimedAction: (() -> Unit)? = null,
    timedActionLabel: String? = null,
    onReservePause: (() -> Unit)? = null,
    reservationLabel: String? = null,
    fullScreenMode: Boolean = false,
    fullScreenShortcuts: (@Composable () -> Unit)? = null,
    blockedIcon: (@Composable () -> Unit)? = null,
    nfcReady: Boolean = false,
    onSimulateNfc: (() -> Unit)? = null,
    distanceDescription: String? = null,
    nfcMessage: String? = null,
    nfcInstruction: String? = null,
    sessionId: String? = null,
    modifier: Modifier = Modifier,
) {
    val message = remember(blockedLabel) { pickFunMessage(blockedLabel) }

    val primary = MaterialTheme.colorScheme.primary
    val background = MaterialTheme.colorScheme.background

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(primary, background),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onOpenFoqosHome,
                modifier = Modifier.size(44.dp),
            ) {
                Icon(Icons.Filled.Home, contentDescription = "Foqosのホームを開く",
                    tint = Color.White)
            }
            if (onOpenAndroidSettings != null) {
                IconButton(
                    onClick = onOpenAndroidSettings,
                    modifier = Modifier.size(44.dp),
                ) {
                    AndroidView(
                        factory = { context ->
                            ImageView(context).apply {
                                contentDescription = "Androidの設定を開く"
                                setImageDrawable(runCatching {
                                    context.packageManager.getApplicationIcon("com.android.settings")
                                }.getOrNull() ?: androidx.core.content.ContextCompat.getDrawable(
                                    context, android.R.drawable.ic_menu_preferences))
                            }
                        },
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxSize()
                .statusBarsPadding()
                .padding(start = 24.dp, end = 24.dp, top = 64.dp, bottom = 24.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!fullScreenMode) {
                Box(
                    modifier = Modifier
                        .padding(bottom = 8.dp)
                        .background(Color.White.copy(alpha = 0.15f), shape = RoundedCornerShape(32.dp))
                        .padding(20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (blockedIcon != null) blockedIcon() else Text(text = "🔒", fontSize = 40.sp)
                }
            }

            AnimatedContent(targetState = message, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "fun-message") { msg ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(text = "${msg.emoji}  ${msg.title}", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center)
                    Text(text = msg.subtitle(blockedLabel), fontSize = 16.sp, color = Color.White.copy(alpha = 0.88f), textAlign = TextAlign.Center)
                }
            }

            if (nfcReady) {
                Text(nfcInstruction ?: "登録したNFCをかざすと一時休止・解除できます",
                    fontSize = 14.sp, color = Color.White, textAlign = TextAlign.Center)
            }
            if (distanceDescription != null) {
                Text(distanceDescription, fontSize = 14.sp,
                    color = Color.White, textAlign = TextAlign.Center)
            }
            if (!nfcMessage.isNullOrBlank()) {
                Text(nfcMessage, fontSize = 14.sp, color = Color.White, textAlign = TextAlign.Center)
            }
            if (onSimulateNfc != null) {
                OutlinedButton(onClick = onSimulateNfc, modifier = Modifier.fillMaxWidth()) {
                    Text("開発用：NFCスキャンを再現")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (!fullScreenMode) Button(
                onClick = onGoBack,
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = "戻る")
            }

            if (periodicPauseAvailable) {
                OutlinedButton(
                    onClick = onActivatePeriodicPause,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = Color.White.copy(alpha = 0.76f),
                    ),
                ) {
                    val minutes = periodicPauseRemainingSeconds / 60
                    val seconds = periodicPauseRemainingSeconds % 60
                    Text("周期休憩（%d:%02d）".format(minutes, seconds))
                }
            }

            if (onScanPauseQr != null) {
                OutlinedButton(
                    onClick = onScanPauseQr,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                ) {
                    Icon(
                        imageVector = Icons.Default.QrCodeScanner,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("QRコードで一時休止")
                }
            }

            if (onActivityChallenge != null) {
                Button(
                    onClick = onActivityChallenge,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color.Black,
                    ),
                ) {
                    Text("動作判定の条件を選ぶ", fontWeight = FontWeight.Bold)
                }
            }

            if (onTimedAction != null) {
                OutlinedButton(
                    onClick = onTimedAction,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                ) {
                    Text(timedActionLabel ?: "期限付きアクションを開始")
                }
            }

            if (fullScreenShortcuts != null) fullScreenShortcuts()

            if (onOpenAllowedApps != null && !fullScreenMode) {
                OutlinedButton(
                    onClick = onOpenAllowedApps,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                ) { Text("許可アプリを開く") }
            }
            if (configuredStopAvailable) {
                OutlinedButton(
                    onClick = onSelectConfiguredStop,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                ) {
                    Text(if (configuredStopSelected) "停止用NFCを待機中（タップで一時休止に戻す）"
                         else "NFCでブロックを完全停止する")
                }
            }
            if (onChooseSubActivity != null) {
                OutlinedButton(
                    onClick = onChooseSubActivity,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                ) { Text("別の動作判定（サブ条件）に切り替える") }
            }

            if (softUnblockInfo != null && softUnblockInfo.remainingOpens > 0) {
                OutlinedButton(
                    onClick = onOpenTemporarily,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = "Open for ${softUnblockInfo.accessMinutes} min (${softUnblockInfo.remainingOpens} left)")
                }
            }
            if (onReservePause != null) {
                OutlinedButton(
                    onClick = onReservePause,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                ) {
                    Text(reservationLabel ?: "一時休止を予約")
                }
            }
        }
    }
}

private fun formatElapsed(elapsedMillis: Long): String {
    val totalSeconds = elapsedMillis / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }
}
