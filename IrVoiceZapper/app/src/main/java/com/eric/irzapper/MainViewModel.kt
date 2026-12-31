package com.eric.irzapper

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eric.irzapper.command.CommandMatcher
import com.eric.irzapper.command.ParsedCommand
import com.eric.irzapper.ir.IrCodeRepository
import com.eric.irzapper.ir.IrController
import com.eric.irzapper.ir.IrKey
import com.eric.irzapper.ir.NecProtocolEncoder
import com.eric.irzapper.voice.VoiceManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 发送反馈状态 */
sealed interface SendStatus {
    data object Idle : SendStatus
    data object Success : SendStatus
    data object Simulated : SendStatus
    data object NoMatch : SendStatus
    data class Error(val message: String) : SendStatus
}

/** 最近一次发送记录（调试面板用） */
data class LastSend(
    val keyId: String,
    val label: String,
    val customCode: Int,
    val commandCode: Int,
    val hex: String,
    val pattern: IntArray,
    val simulated: Boolean
) {
    override fun equals(other: Any?): Boolean = this === other
    override fun hashCode(): Int = System.identityHashCode(this)
}

/** 主界面状态（单一数据源） */
data class UiState(
    val deviceName: String = "海信 IP911N",
    val irReady: Boolean = false,
    val carrierSummary: String = "—",
    val carrierHz: Int = 38000,
    val voiceAvailable: Boolean = true,
    val jsonCustomCode: Int = 0x3A,
    val candidates: List<Int> = emptyList(),
    val keys: List<IrKey> = emptyList(),
    val isListening: Boolean = false,
    val partialText: String = "",
    val voiceText: String = "",
    val matchedLabel: String? = null,
    val status: SendStatus = SendStatus.Idle,
    val lastSend: LastSend? = null,
    val sendSeq: Long = 0L,
    val addressOverride: Int? = null,
    val addressInput: String = "",
    val debugOpen: Boolean = false,
    val numPadOpen: Boolean = false,
    val showNoIrDialog: Boolean = false
)

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val ir = IrController(app)
    private val voice = VoiceManager(app)
    private val prefs = app.getSharedPreferences("irzapper_cfg", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var sendJob: Job? = null

    // 语音本次会话内是否已自动从"离线"回退到"在线"重试过
    private var autoRetriedOnline = false
    private var lastPreferOffline = true

    private val voiceListener = object : VoiceManager.Listener {
        override fun onReady() {}
        override fun onEnd() {}
        override fun onPartial(text: String) {
            _state.update { it.copy(partialText = text) }
        }
        override fun onFinal(text: String) = handleFinalText(text)
        override fun onError(code: Int, message: String) = handleVoiceError(code, message)
    }

    init {
        val codeSet = runCatching { IrCodeRepository.load(app) }.getOrNull()
        _state.update {
            it.copy(
                deviceName = codeSet?.device ?: "海信 IP911N",
                irReady = ir.hasIrEmitter,
                carrierSummary = ir.carrierSummary,
                carrierHz = codeSet?.carrierHz ?: NecProtocolEncoder.CARRIER_HZ,
                voiceAvailable = voice.isAvailable,
                jsonCustomCode = codeSet?.customCode ?: 0x3A,
                candidates = codeSet?.candidates ?: emptyList(),
                keys = codeSet?.keys ?: emptyList(),
                addressInput = "0x%02X".format(codeSet?.customCode ?: 0x3A),
                showNoIrDialog = !ir.hasIrEmitter && !prefs.getBoolean(KEY_NO_IR_ACK, false)
            )
        }
    }

    // ---------------- 语音 ----------------

    /** 点击说话：未在听 → 开始；正在听 → 停止并出结果 */
    fun toggleListening() {
        if (_state.value.isListening) {
            stopListeningAndWaitResult()
        } else {
            autoRetriedOnline = false
            launchListening(preferOffline = true)
        }
    }

    /** 按住说话：按下开始 */
    fun startPressToTalk() {
        if (_state.value.isListening) return
        autoRetriedOnline = false
        launchListening(preferOffline = true)
    }

    /** 按住说话：松手结束并出结果 */
    fun stopPressToTalk() {
        if (_state.value.isListening) stopListeningAndWaitResult()
    }

    private fun launchListening(preferOffline: Boolean) {
        lastPreferOffline = preferOffline
        _state.update {
            it.copy(
                isListening = true,
                partialText = "",
                voiceText = "",
                matchedLabel = null,
                status = SendStatus.Idle
            )
        }
        val ok = voice.start(voiceListener, preferOffline)
        if (!ok) _state.update { it.copy(isListening = false) }
    }

    private fun stopListeningAndWaitResult() {
        _state.update { it.copy(isListening = false) }
        voice.stop()
    }

    private fun handleVoiceError(code: Int, message: String) {
        // 离线优先：离线识别不可用时（无离线模型/需要联网）自动用在线模式重试一次
        if (!autoRetriedOnline && lastPreferOffline && code in RETRY_WITH_ONLINE) {
            autoRetriedOnline = true
            _state.update { it.copy(isListening = true, partialText = "") }
            val ok = voice.start(voiceListener, preferOffline = false)
            if (!ok) _state.update { it.copy(isListening = false) }
            return
        }
        _state.update {
            it.copy(isListening = false, partialText = "", status = SendStatus.Error(message))
        }
    }

    private fun handleFinalText(text: String) {
        val t = text.trim()
        _state.update {
            it.copy(
                isListening = false,
                partialText = "",
                voiceText = if (t.isEmpty()) "（没有识别到内容）" else t
            )
        }
        if (t.isEmpty()) {
            _state.update { it.copy(matchedLabel = null, status = SendStatus.NoMatch) }
            return
        }
        val cmd = CommandMatcher.parse(t)
        if (cmd == null) {
            Log.i(TAG, "voice text not matched: $t")
            _state.update { it.copy(matchedLabel = null, status = SendStatus.NoMatch) }
            return
        }
        _state.update { it.copy(matchedLabel = cmd.label) }
        dispatch(cmd)
    }

    // ---------------- 发送 ----------------

    /** 发送一个语音解析出的指令（可能是多键序列，如"12"→1、2） */
    private fun dispatch(cmd: ParsedCommand) {
        sendJob?.cancel()
        sendJob = viewModelScope.launch {
            for ((index, keyId) in cmd.keyIds.withIndex()) {
                if (index > 0) delay(INTER_KEY_DELAY_MS)
                sendKeyInternal(keyId, sourceLabel = cmd.label)
            }
        }
    }

    /** 手动按一个键（遥控按钮 / 数字键盘 / 调试面板单键测试） */
    fun sendKey(keyId: String) {
        sendJob?.cancel()
        sendJob = viewModelScope.launch {
            sendKeyInternal(keyId, sourceLabel = null)
        }
    }

    private suspend fun sendKeyInternal(keyId: String, sourceLabel: String?) {
        val s = _state.value
        val key = s.keys.firstOrNull { it.id == keyId }
        if (key == null) {
            _state.update { it.copy(status = SendStatus.Error("码表中没有按键 $keyId")) }
            return
        }
        val custom = s.addressOverride ?: key.customCode ?: s.jsonCustomCode
        val cmd = key.command
        val pattern = NecProtocolEncoder.encode(custom, cmd)
        val hex = NecProtocolEncoder.hexBytes(custom, cmd)

        val simulated = !ir.hasIrEmitter
        val status: SendStatus = if (simulated) {
            // 模拟模式：仅打印日志与界面反馈，不真正发射
            Log.i(
                TAG,
                "SIMULATED key=$keyId custom=0x%02X command=0x%02X carrier=${s.carrierHz}Hz pulses=${pattern.size} pattern=%s"
                    .format(custom, cmd, pattern.joinToString(","))
            )
            SendStatus.Simulated
        } else {
            val ok = ir.transmit(s.carrierHz, pattern)
            Log.i(TAG, "SENT key=$keyId custom=0x%02X command=0x%02X ok=$ok".format(custom, cmd))
            if (ok) SendStatus.Success else SendStatus.Error("红外发射失败，请重试")
        }

        // 让连发过程对用户可见（多键时最后一键的结果覆盖显示）
        _state.update {
            it.copy(
                matchedLabel = sourceLabel ?: key.label,
                status = status,
                lastSend = LastSend(
                    keyId = key.id,
                    label = key.label,
                    customCode = custom,
                    commandCode = cmd,
                    hex = hex,
                    pattern = pattern,
                    simulated = simulated
                ),
                sendSeq = it.sendSeq + 1
            )
        }
    }

    // ---------------- 面板 / 对话框 ----------------

    fun dismissNoIrDialog() {
        prefs.edit().putBoolean(KEY_NO_IR_ACK, true).apply()
        _state.update { it.copy(showNoIrDialog = false) }
    }

    fun openDebug() = _state.update { it.copy(debugOpen = true) }
    fun closeDebug() = _state.update { it.copy(debugOpen = false) }
    fun openNumPad() = _state.update { it.copy(numPadOpen = true) }
    fun closeNumPad() = _state.update { it.copy(numPadOpen = false) }

    fun setAddressInput(v: String) = _state.update { it.copy(addressInput = v) }

    /** 应用自定义十六进制用户码覆盖（对 JSON 里所有键生效，用于批量试地址码） */
    fun applyAddressOverride() {
        val v = IrCodeRepository.parseCodeOrNull(_state.value.addressInput)
        if (v == null || v !in 0..0xFFFF) {
            _state.update { it.copy(status = SendStatus.Error("地址码格式不对，正确示例：0x3A")) }
            return
        }
        _state.update { it.copy(addressOverride = v, addressInput = "0x%02X".format(v)) }
    }

    /** 快速切换候选用户码 */
    fun setAddressOverride(code: Int) {
        _state.update { it.copy(addressOverride = code, addressInput = "0x%02X".format(code)) }
    }

    fun clearAddressOverride() {
        _state.update { it.copy(addressOverride = null, addressInput = "0x%02X".format(it.jsonCustomCode)) }
    }

    fun onMicPermissionDenied() {
        _state.update {
            it.copy(isListening = false, status = SendStatus.Error("需要麦克风权限才能语音控制"))
        }
    }

    override fun onCleared() {
        super.onCleared()
        sendJob?.cancel()
        voice.destroy()
    }

    companion object {
        private const val TAG = "IrZapper"
        private const val KEY_NO_IR_ACK = "no_ir_ack"
        /** 多键连发间隔：数字键序列 1→2 之间 300ms（同时满足 >=150ms 的连发保护要求） */
        const val INTER_KEY_DELAY_MS = 300L
        /** 离线识别失败时值得用在线模式重试的错误码：网络/服务端/语言不支持/离线包不可用 */
        private val RETRY_WITH_ONLINE = setOf(1, 2, 4, 12, 13)
    }
}
