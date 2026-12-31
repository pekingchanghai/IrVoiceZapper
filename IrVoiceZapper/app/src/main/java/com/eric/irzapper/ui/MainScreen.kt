@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.eric.irzapper.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eric.irzapper.MainViewModel
import com.eric.irzapper.SendStatus
import com.eric.irzapper.UiState
import com.eric.irzapper.ir.NecProtocolEncoder
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 主界面：单 Activity + Compose。
 * 结构：TopAppBar（设备名 + 红外状态徽章 + 调试）→ 反馈卡片 → 120dp 语音大按钮 → 遥控按键区 → 数字键/调试底部弹层。
 */
@Composable
fun MainScreen(vm: MainViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    val haptic: () -> Unit = { haptics.performHapticFeedback(HapticFeedbackType.LongPress) }

    // 运行时申请麦克风权限：授权成功后直接进入聆听
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.toggleListening() else vm.onMicPermissionDenied()
    }
    fun hasMicPermission(): Boolean =
        context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    // 每次发码（语音命中或手动按键）触发一次轻震动
    LaunchedEffect(state.sendSeq) {
        if (state.sendSeq > 0L) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    Scaffold(
        containerColor = BgColor,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = BgColor,
                    titleContentColor = TextPrimary
                ),
                title = {
                    Column {
                        Text("海信 IP911N", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 2.dp)
                        ) {
                            Box(
                                Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (state.irReady) SuccessColor else WarningColor)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = if (state.irReady) "红外就绪" else "模拟模式",
                                fontSize = 12.sp,
                                color = if (state.irReady) SuccessColor else WarningColor
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { haptic(); vm.openDebug() }) {
                        Icon(Icons.Default.Settings, contentDescription = "调试", tint = TextPrimary)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            FeedbackCard(state)

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                VoiceButton(
                    listening = state.isListening,
                    onTap = {
                        haptic()
                        if (hasMicPermission()) vm.toggleListening()
                        else permLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    onHoldStart = {
                        haptic()
                        if (hasMicPermission()) vm.startPressToTalk()
                        else permLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    onHoldEnd = { vm.stopPressToTalk() }
                )
            }

            RemotePad(
                onKey = { id -> vm.sendKey(id) },
                onOpenNumbers = { vm.openNumPad() }
            )
            Spacer(Modifier.height(8.dp))
        }
    }

    if (state.numPadOpen) {
        NumberPadSheet(onDismiss = vm::closeNumPad, onDigit = { d -> vm.sendKey("NUM_$d") })
    }
    if (state.debugOpen) {
        DebugSheet(
            state = state,
            onDismiss = vm::closeDebug,
            onSendKey = { id -> vm.sendKey(id) },
            onAddressInput = vm::setAddressInput,
            onApplyAddress = vm::applyAddressOverride,
            onPickAddress = { code -> vm.setAddressOverride(code) },
            onClearAddress = vm::clearAddressOverride
        )
    }
    if (state.showNoIrDialog) {
        NoIrDialog(onDismiss = vm::dismissNoIrDialog)
    }
}

// ---------------- 反馈卡片 ----------------

@Composable
private fun FeedbackCard(state: UiState) {
    val voiceLine = when {
        state.isListening -> state.partialText.ifEmpty { "正在听…请说出指令，例如“声音大点”" }
        state.voiceText.isNotEmpty() -> "“${state.voiceText}”"
        else -> "说一句话，或按下方按键控制"
    }
    val voiceColor = when {
        state.isListening -> PrimaryColor
        state.voiceText.isNotEmpty() -> TextPrimary
        else -> TextSecondary
    }
    val (statusText, statusColor) = when (val s = state.status) {
        is SendStatus.Idle -> (if (state.isListening) "聆听中…" else "等待指令") to TextSecondary
        is SendStatus.Success -> "✓ 红外已发送" to SuccessColor
        is SendStatus.Simulated -> "◐ 模拟发送（无红外硬件，已打印日志）" to WarningColor
        is SendStatus.NoMatch -> "未匹配到指令，请换个说法或按按键" to WarningColor
        is SendStatus.Error -> "✗ ${s.message}" to PowerColor
    }

    Surface(
        color = CardColor,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .heightIn(min = 112.dp)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp)
        ) {
            Text(
                text = voiceLine,
                fontSize = 17.sp,
                color = voiceColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = state.matchedLabel?.let { "指令：$it" } ?: "指令：—",
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
                color = if (state.matchedLabel != null) TextPrimary else TextSecondary,
                maxLines = 1
            )
            Spacer(Modifier.height(4.dp))
            Text(text = statusText, fontSize = 14.sp, color = statusColor, maxLines = 1)
        }
    }
}

// ---------------- 语音大按钮 ----------------

@Composable
private fun VoiceButton(
    listening: Boolean,
    onTap: () -> Unit,
    onHoldStart: () -> Unit,
    onHoldEnd: () -> Unit
) {
    val transition = rememberInfiniteTransition(label = "voicePulse")
    val pulseScale by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.26f,
        animationSpec = infiniteRepeatable(tween(850, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulseScale"
    )
    val pulseAlpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(850), RepeatMode.Reverse),
        label = "pulseAlpha"
    )

    Box(modifier = Modifier.size(172.dp), contentAlignment = Alignment.Center) {
        if (listening) {
            Box(
                Modifier
                    .size(124.dp)
                    .graphicsLayer {
                        scaleX = pulseScale
                        scaleY = pulseScale
                        alpha = pulseAlpha
                    }
                    .clip(CircleShape)
                    .background(PrimaryColor)
            )
        }
        Box(
            modifier = Modifier
                .size(120.dp)
                .clip(CircleShape)
                .background(if (listening) PrimaryColor else Color(0xFF2563EB))
                .border(
                    width = 2.dp,
                    color = if (listening) TextPrimary.copy(alpha = 0.85f) else PrimaryColor.copy(alpha = 0.55f),
                    shape = CircleShape
                )
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        // 长按超时仍按住 → 按住说话；超时前松手 → 点击说话
                        val upBeforeTimeout = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            waitForUpOrCancellation()
                        }
                        if (upBeforeTimeout == null) {
                            onHoldStart()
                            waitForUpOrCancellation()
                            onHoldEnd()
                        } else {
                            onTap()
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("🎤", fontSize = 28.sp)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (listening) "正在听…" else "点击说话",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (listening) "点按结束" else "也可按住说",
                    color = Color.White.copy(alpha = 0.8f),
                    fontSize = 10.sp
                )
            }
        }
    }
}

// ---------------- 遥控按键区 ----------------

@Composable
private fun RemotePad(onKey: (String) -> Unit, onOpenNumbers: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        // 顶部一排：电源 / 静音 / 主页 / 返回
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PadButton("电源", Modifier.weight(1f), bg = PowerColor, contentColor = Color.White) { onKey("POWER") }
            PadButton("静音", Modifier.weight(1f)) { onKey("MUTE") }
            PadButton("主页", Modifier.weight(1f)) { onKey("HOME") }
            PadButton("返回", Modifier.weight(1f)) { onKey("BACK") }
        }
        Spacer(Modifier.height(12.dp))

        // 中部三列：音量+/- ｜ 五向方向盘 ｜ 频道+/-
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(188.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                PadButton("音量 +", Modifier.fillMaxWidth().height(86.dp), fontSize = 18.sp) { onKey("VOL_UP") }
                PadButton("音量 −", Modifier.fillMaxWidth().height(86.dp), fontSize = 18.sp) { onKey("VOL_DOWN") }
            }

            Box(
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .size(184.dp)
                    .clip(CircleShape)
                    .background(CardColor)
            ) {
                DPadButton(Icons.Default.KeyboardArrowUp, "上", Modifier.align(Alignment.TopCenter).padding(top = 6.dp)) { onKey("UP") }
                DPadButton(Icons.Default.KeyboardArrowDown, "下", Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp)) { onKey("DOWN") }
                DPadButton(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "左", Modifier.align(Alignment.CenterStart).padding(start = 6.dp)) { onKey("LEFT") }
                DPadButton(Icons.AutoMirrored.Filled.KeyboardArrowRight, "右", Modifier.align(Alignment.CenterEnd).padding(end = 6.dp)) { onKey("RIGHT") }
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(PrimaryColor)
                        .clickable { onKey("OK") },
                    contentAlignment = Alignment.Center
                ) {
                    Text("OK", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                PadButton("频道 +", Modifier.fillMaxWidth().height(86.dp), fontSize = 18.sp) { onKey("CH_UP") }
                PadButton("频道 −", Modifier.fillMaxWidth().height(86.dp), fontSize = 18.sp) { onKey("CH_DOWN") }
            }
        }

        Spacer(Modifier.height(12.dp))
        PadButton("展开数字键 0-9", Modifier.fillMaxWidth().height(50.dp), fontSize = 16.sp) { onOpenNumbers() }
    }
}

@Composable
private fun PadButton(
    text: String,
    modifier: Modifier = Modifier,
    bg: Color = CardColor,
    contentColor: Color = TextPrimary,
    fontSize: TextUnit = 17.sp,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = contentColor, fontSize = fontSize, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun DPadButton(icon: ImageVector, desc: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(KeyColor)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = desc, tint = TextPrimary, modifier = Modifier.size(32.dp))
    }
}

// ---------------- 数字键盘弹层 ----------------

@Composable
private fun NumberPadSheet(onDismiss: () -> Unit, onDigit: (String) -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = CardColor) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("数字键 0-9", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(14.dp))
            val rows = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9"),
                listOf("", "0", "")
            )
            for (row in rows) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    for (d in row) {
                        if (d.isEmpty()) {
                            Spacer(Modifier.size(68.dp))
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(68.dp)
                                    .clip(CircleShape)
                                    .background(KeyColor)
                                    .clickable { onDigit(d) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(d, color = TextPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

// ---------------- 调试面板 ----------------

@Composable
private fun DebugSheet(
    state: UiState,
    onDismiss: () -> Unit,
    onSendKey: (String) -> Unit,
    onAddressInput: (String) -> Unit,
    onApplyAddress: () -> Unit,
    onPickAddress: (Int) -> Unit,
    onClearAddress: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = CardColor) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 28.dp)
        ) {
            Text("调试面板", color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))

            DebugRow("设备", state.deviceName, TextSecondary)
            DebugRow(
                "红外发射器 hasIrEmitter",
                if (state.irReady) "✓ 可用" else "✗ 不可用（模拟模式）",
                if (state.irReady) SuccessColor else WarningColor
            )
            DebugRow("支持载波频率范围", state.carrierSummary, TextSecondary)
            DebugRow(
                "系统语音识别",
                if (state.voiceAvailable) "✓ 可用（zh-CN，优先离线）" else "✗ 不可用（请启用系统语音服务，用按键兜底）",
                if (state.voiceAvailable) SuccessColor else PowerColor
            )
            DebugRow("协议 / 载波", "NEC · ${state.carrierHz} Hz", TextSecondary)
            DebugRow("JSON 默认用户码", "0x%02X".format(state.jsonCustomCode), TextSecondary)

            Spacer(Modifier.height(10.dp))
            SectionTitle("最近一次语音 / 发送")
            if (state.voiceText.isNotEmpty()) {
                Text("最近识别文本：“${state.voiceText}”", color = TextPrimary, fontSize = 14.sp)
            }
            val ls = state.lastSend
            if (ls == null) {
                Text("暂无发送记录", color = TextSecondary, fontSize = 14.sp)
            } else {
                Text("按键：${ls.label}（${ls.keyId}）　命中指令：${state.matchedLabel ?: "—"}", color = TextPrimary, fontSize = 14.sp)
                Text(
                    "用户码 customCode = 0x%02X　命令码 commandCode = 0x%02X".format(ls.customCode, ls.commandCode),
                    color = TextPrimary, fontSize = 14.sp, fontFamily = FontFamily.Monospace
                )
                Text(
                    "NEC 十六进制字节：${ls.hex}",
                    color = TextPrimary, fontSize = 14.sp, fontFamily = FontFamily.Monospace
                )
                Text(
                    "脉冲数组：${ls.pattern.size} 项${if (ls.simulated) "（模拟发送，未真正发射）" else ""}",
                    color = TextSecondary, fontSize = 13.sp
                )
                Text(
                    "脉冲摘要：${NecProtocolEncoder.pulseSummary(ls.pattern)}",
                    color = TextSecondary, fontSize = 13.sp, fontFamily = FontFamily.Monospace
                )
            }

            Spacer(Modifier.height(12.dp))
            SectionTitle("地址码覆盖测试（批量试用户码）")
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = state.addressInput,
                    onValueChange = onAddressInput,
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    label = { Text("十六进制，如 0x3A") },
                    textStyle = TextStyle(fontSize = 15.sp, fontFamily = FontFamily.Monospace)
                )
                Spacer(Modifier.width(8.dp))
                Button(onClick = onApplyAddress) { Text("应用") }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "当前生效：" + (state.addressOverride?.let { "覆盖 0x%02X".format(it) } ?: "JSON 默认 0x%02X".format(state.jsonCustomCode)),
                color = TextSecondary,
                fontSize = 13.sp
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (c in state.candidates) {
                    FilterChip(
                        selected = state.addressOverride == c,
                        onClick = { onPickAddress(c) },
                        label = { Text("0x%02X".format(c), fontFamily = FontFamily.Monospace) }
                    )
                }
                TextButton(onClick = onClearAddress) { Text("清除覆盖") }
            }

            Spacer(Modifier.height(10.dp))
            SectionTitle("单键测试（点击直接发送，逐键验证码库）")
            val keys = state.keys
            for (chunk in keys.chunked(3)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (k in chunk) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(KeyColor)
                                .clickable { onSendKey(k.id) }
                                .padding(vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(k.label, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "0x%02X".format(k.command),
                                color = TextSecondary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                    repeat(3 - chunk.size) { Spacer(Modifier.weight(1f)) }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun DebugRow(label: String, value: String, valueColor: Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, color = TextSecondary, fontSize = 13.sp, modifier = Modifier.width(132.dp))
        Text(value, color = valueColor, fontSize = 13.sp, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, color = PrimaryColor, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 4.dp))
}

// ---------------- 无红外提示弹窗 ----------------

@Composable
private fun NoIrDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardColor,
        title = { Text("未检测到红外发射器", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 19.sp) },
        text = {
            Text(
                "此设备没有红外硬件（hasIrEmitter = false），将进入模拟模式：\n\n" +
                    "• 语音识别、指令匹配仍可正常测试\n" +
                    "• 每次“发送”只在界面与 Logcat 打印模拟的载波频率和脉冲序列，无法真正控制机顶盒\n\n" +
                    "带红外的手机（如 vivo X200）上会自动切换为真实红外发射。",
                color = TextSecondary,
                fontSize = 14.sp
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("知道了，进入模拟模式", color = PrimaryColor, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}
