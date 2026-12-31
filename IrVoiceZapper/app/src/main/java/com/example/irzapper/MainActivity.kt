package com.example.irzapper

import android.Manifest
import android.app.Activity
import android.content.SharedPreferences
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.example.irzapper.data.Channel
import com.example.irzapper.data.ChannelMatcher
import com.example.irzapper.data.ChannelRepository
import com.example.irzapper.ir.IrTransmitter
import com.example.irzapper.ir.KeyPreset
import com.example.irzapper.voice.VoiceEngine
import org.vosk.android.RecognitionListener

class MainActivity : Activity() {

    private lateinit var prefs: SharedPreferences
    private lateinit var ir: IrTransmitter
    private lateinit var voice: VoiceEngine
    private lateinit var repo: ChannelRepository
    private var aliasIndex: Map<String, Int> = emptyMap()
    private var presets: List<KeyPreset> = emptyList()
    private var currentPreset: KeyPreset? = null
    private val handler = Handler(Looper.getMainLooper())
    private var micActive = false
    private var modelState: String? = null

    private lateinit var statusText: TextView
    private lateinit var micBtn: Button
    private lateinit var partialText: TextView
    private lateinit var resultText: TextView
    private lateinit var candidateBox: LinearLayout
    private lateinit var manualInput: EditText
    private lateinit var padZeroCheck: CheckBox

    private val listener = object : RecognitionListener {
        override fun onPartialResult(hypothesis: String?) {
            val t = hypothesis?.let { voice.extractText(it) } ?: ""
            runOnUiThread { partialText.text = "识别中: $t" }
        }

        override fun onResult(hypothesis: String?) {
            val t = hypothesis?.let { voice.extractText(it) } ?: ""
            runOnUiThread {
                partialText.text = ""
                handleRecognized(t)
            }
        }

        override fun onFinalResult(hypothesis: String?) = onResult(hypothesis)
        override fun onError(e: Exception?) {
            runOnUiThread { partialText.text = "识别错误: ${e?.message}" }
        }
        override fun onTimeout() {}
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = getSharedPreferences("cfg", MODE_PRIVATE)

        ir = IrTransmitter(this)
        voice = VoiceEngine(this)
        repo = ChannelRepository(this)
        aliasIndex = ChannelMatcher.buildAliasIndex(repo.channels)
        presets = IrTransmitter.loadPresets(this)
        currentPreset = presets.firstOrNull { it.id == prefs.getString("preset_id", null) }
            ?: presets.firstOrNull()

        statusText = findViewById(R.id.statusText)
        micBtn = findViewById(R.id.micBtn)
        partialText = findViewById(R.id.partialText)
        resultText = findViewById(R.id.resultText)
        candidateBox = findViewById(R.id.candidateBox)
        manualInput = findViewById(R.id.manualInput)
        padZeroCheck = findViewById(R.id.padZeroCheck)

        padZeroCheck.isChecked = prefs.getBoolean("pad_zero", false)
        padZeroCheck.setOnCheckedChangeListener { _, c ->
            prefs.edit().putBoolean("pad_zero", c).apply()
        }

        // 红外状态
        refreshStatus()

        findViewById<Button>(R.id.testBtn).setOnClickListener {
            startActivity(android.content.Intent(this, TestKeyActivity::class.java))
        }
        findViewById<Button>(R.id.listBtn).setOnClickListener {
            startActivityForResult(android.content.Intent(this, ChannelsActivity::class.java), 10)
        }

        micBtn.setOnClickListener { toggleMic() }

        findViewById<Button>(R.id.manualBtn).setOnClickListener {
            val s = manualInput.text.toString().trim()
            if (s.isEmpty()) return@setOnClickListener
            val n = s.toIntOrNull()
            if (n != null) sendChannel(n)
            else {
                val cands = ChannelMatcher.match(s, repo.channels, aliasIndex, 1)
                if (cands.isNotEmpty()) sendChannel(cands[0].no)
                else Toast.makeText(this, "无法识别该频道", Toast.LENGTH_SHORT).show()
            }
        }

        // 权限 + 模型
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            ensureModel()
        } else {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
        }
    }

    override fun onResume() {
        super.onResume()
        // 从测试页返回后刷新码表选择
        presets = IrTransmitter.loadPresets(this)
        currentPreset = presets.firstOrNull { it.id == prefs.getString("preset_id", null) }
            ?: presets.firstOrNull()
        refreshStatus()
    }

    private fun refreshStatus() {
        val irState = if (ir.hasEmitter) "红外发射器: ✓ 可用" else "红外发射器: ✗ 不可用"
        val presetLabel = currentPreset?.label ?: "未选择码表（请到码表测试页验证选择）"
        val modelLine = modelState?.let { "\n语音模型: $it" } ?: ""
        statusText.text = "$irState\n当前码表: $presetLabel\n频道数: ${repo.channels.size}$modelLine"
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 10 && resultCode == RESULT_OK) {
            data?.getIntExtra("channel_no", -1)?.takeIf { it > 0 }?.let { sendChannel(it) }
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1 && grantResults.firstOrNull() == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            ensureModel()
        } else {
            modelState = "需要麦克风权限"
            refreshStatus()
        }
    }

    private fun ensureModel() {
        if (voice.modelReady()) {
            modelState = "✓ 已就绪"
            refreshStatus()
        } else {
            modelState = "下载中 0%"
            refreshStatus()
            voice.downloadModel(
                onProgress = { got, total ->
                    val pct = if (total > 0) (got * 100 / total) else 0
                    runOnUiThread {
                        modelState = "下载中 $pct%"
                        refreshStatus()
                    }
                },
                onDone = { err ->
                    runOnUiThread {
                        modelState = if (err == null) "✓ 已就绪" else "下载失败($err)"
                        refreshStatus()
                    }
                }
            )
        }
    }

    private fun toggleMic() {
        if (micActive) {
            voice.stopListening()
            micActive = false
            micBtn.text = "🎤 按下开始语音换台"
            partialText.text = ""
            return
        }
        val ok = voice.startListening(listener)
        if (ok) {
            micActive = true
            micBtn.text = "⏹ 正在监听，说出如「换到中央五」，点按停止"
        } else {
            Toast.makeText(this, "语音引擎未就绪（模型未下载或加载失败）", Toast.LENGTH_LONG).show()
        }
    }

    private fun handleRecognized(text: String) {
        if (text.isBlank()) return
        val cands = ChannelMatcher.match(text, repo.channels, aliasIndex, 3)
        if (cands.isEmpty()) {
            resultText.text = "未匹配到频道: $text"
            return
        }
        resultText.text = "识别: $text → ${cands[0].name}(${cands[0].no})"
        if (cands.size == 1) {
            sendChannel(cands[0].no)
        } else {
            showCandidates(cands)
        }
    }

    private fun showCandidates(cands: List<Channel>) {
        candidateBox.removeAllViews()
        val already = HashSet<Int>()
        for (c in cands) {
            if (!already.add(c.no)) continue
            val b = Button(this)
            b.text = "${c.name}（${c.no}）"
            b.setOnClickListener { candidateBox.removeAllViews(); sendChannel(c.no) }
            candidateBox.addView(b, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        // 5 秒后自动发送第一个候选
        handler.postDelayed({
            if (candidateBox.childCount > 0) {
                val first = cands.first()
                candidateBox.removeAllViews()
                sendChannel(first.no)
            }
        }, 5000)
    }

    /** 发送频道号：按数字键逐个发射 */
    private fun sendChannel(no: Int) {
        val preset = currentPreset
        if (preset == null) {
            Toast.makeText(this, "请先在「码表测试」页验证并选择有效码表", Toast.LENGTH_LONG).show()
            return
        }
        if (!ir.hasEmitter) {
            Toast.makeText(this, "本机无红外发射器", Toast.LENGTH_LONG).show()
            return
        }
        val pad = padZeroCheck.isChecked
        val digits = if (pad) String.format("%03d", no) else no.toString()
        digits.forEachIndexed { i, d ->
            handler.postDelayed({
                val cmd = preset.cmdDigits[d] ?: return@postDelayed
                ir.transmit(preset.mode, preset.addr, cmd)
            }, i * 250L)
        }
        Toast.makeText(this, "发送频道 $no（$digits）", Toast.LENGTH_SHORT).show()
    }

    override fun onDestroy() {
        super.onDestroy()
        voice.stopListening()
    }
}
