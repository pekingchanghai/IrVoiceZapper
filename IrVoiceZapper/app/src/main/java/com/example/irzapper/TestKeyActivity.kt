package com.example.irzapper

import android.app.Activity
import android.content.SharedPreferences
import android.os.Bundle
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import com.example.irzapper.ir.IrTransmitter
import com.example.irzapper.ir.NecEncoder
import com.example.irzapper.ir.KeyPreset

class TestKeyActivity : Activity() {

    private lateinit var prefs: SharedPreferences
    private lateinit var ir: IrTransmitter
    private lateinit var presets: List<KeyPreset>
    private lateinit var irInfo: TextView
    private var currentPreset: KeyPreset? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_test)
        prefs = getSharedPreferences("cfg", MODE_PRIVATE)
        ir = IrTransmitter(this)
        presets = IrTransmitter.loadPresets(this)
        currentPreset = presets.firstOrNull { it.id == prefs.getString("preset_id", null) }

        val ranges = ir.carrierRanges()?.joinToString { "${it.minFrequency}-${it.maxFrequency}Hz" } ?: "未知"
        irInfo.text = "红外发射器: ${if (ir.hasEmitter) "✓ 可用" else "✗ 不可用"}\n载波范围: $ranges\n当前码表: ${currentPreset?.label ?: "未选择"}"

        // 预设按钮列表
        val presetBox = findViewById<LinearLayout>(R.id.presetBox)
        for (p in presets) {
            val b = Button(this)
            val mark = if (p.id == currentPreset?.id) "【当前】" else ""
            b.text = "$mark${p.label}"
            b.setOnClickListener {
                currentPreset = p
                prefs.edit().putString("preset_id", p.id).apply()
                Toast.makeText(this, "已选择: ${p.label}\n请按数字键验证机顶盒是否跳台", Toast.LENGTH_LONG).show()
                irInfo.text = irInfo.text.split("\n").toMutableList().also { it[2] = "当前码表: ${p.label}" }.joinToString("\n")
                rebuildPresetLabels(presetBox)
            }
            presetBox.addView(b, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        // 数字键网格
        val grid = findViewById<GridLayout>(R.id.digitGrid)
        for (d in listOf('1','2','3','4','5','6','7','8','9','0')) {
            val b = Button(this)
            b.text = d.toString()
            b.setOnClickListener { sendDigit(d) }
            grid.addView(b, GridLayout.LayoutParams().apply {
                width = 0; height = ViewGroup.LayoutParams.WRAP_CONTENT
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
            })
        }

        // 自定义试码
        val modeSpinner = findViewById<Spinner>(R.id.modeSpinner)
        modeSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item,
            listOf("std(8位地址)", "ext(16位地址)", "nec2(16位+16位命令)"))
        modeSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: android.view.View?, pos: Int, id: Long) {
                selectedMode = NecEncoder.parseMode(listOf("std", "ext", "nec2")[pos])
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        findViewById<Button>(R.id.customSendBtn).setOnClickListener {
            val addrStr = findViewById<EditText>(R.id.addrInput).text.toString().trim()
            val addr = addrStr.removePrefix("0x").toLongOrNull(16)?.toInt()
            if (addr == null) { Toast.makeText(this, "地址格式不对", Toast.LENGTH_SHORT).show(); return@setOnClickListener }
            val cmd = presets.firstOrNull()?.cmdDigits?.get('1') ?: 30
            val ok = ir.transmit(selectedMode, addr, cmd)
            Toast.makeText(this, if (ok) "已发送 (mode=$selectedMode addr=0x${addr.toString(16).uppercase()} cmd=0x${cmd.toString(16)})" else "发射失败", Toast.LENGTH_SHORT).show()
        }
    }

    private var selectedMode: NecEncoder.Mode = NecEncoder.Mode.STD

    private fun rebuildPresetLabels(box: LinearLayout) {
        for (i in 0 until box.childCount) {
            val b = box.getChildAt(i) as? Button ?: continue
            val p = presets.getOrNull(i) ?: continue
            val mark = if (p.id == currentPreset?.id) "【当前】" else ""
            b.text = "$mark${p.label}"
        }
    }

    private fun sendDigit(d: Char) {
        val p = currentPreset
        if (p == null) { Toast.makeText(this, "先选择一个预设码表", Toast.LENGTH_SHORT).show(); return }
        val cmd = p.cmdDigits[d]
        if (cmd == null) { Toast.makeText(this, "码表缺少数字$d", Toast.LENGTH_SHORT).show(); return }
        val ok = ir.transmit(p.mode, p.addr, cmd)
        Toast.makeText(this, if (ok) "已发送: ${p.label} 数字$d" else "发射失败", Toast.LENGTH_SHORT).show()
    }
}
