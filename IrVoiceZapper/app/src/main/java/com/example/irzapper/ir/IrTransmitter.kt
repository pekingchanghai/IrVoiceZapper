package com.example.irzapper.ir

import android.content.Context
import android.hardware.ConsumerIrManager
import android.util.Log
import org.json.JSONObject

/** 一个按键的红外编码定义 */
data class KeyEntry(val name: String, val mode: NecEncoder.Mode, val addr: Int, val cmd: Int)

/** 一个码表预设：id、说明、数字键命令集合 */
data class KeyPreset(
    val id: String,
    val label: String,
    val mode: NecEncoder.Mode,
    val addr: Int,
    val cmdDigits: Map<Char, Int> // '0'..'9' -> 命令值
)

/**
 * 红外发射器封装 + 码表预设管理
 */
class IrTransmitter(context: Context) {

    private val ir = context.getSystemService(Context.CONSUMER_IR_SERVICE) as ConsumerIrManager

    val hasEmitter: Boolean get() = ir.hasIrEmitter()

    fun carrierRanges(): Array<ConsumerIrManager.CarrierFrequencyRange>? =
        try { ir.carrierFrequencies } catch (e: Exception) { null }

    /** 发射一帧 NEC 波形，返回是否成功 */
    fun transmit(mode: NecEncoder.Mode, addr: Int, cmd: Int): Boolean {
        if (!hasEmitter) return false
        val pattern = NecEncoder.encode(mode, addr, cmd)
        return try {
            ir.transmit(NecEncoder.CARRIER_HZ, pattern)
            true
        } catch (e: Exception) {
            Log.e("IrTransmitter", "transmit failed", e)
            false
        }
    }

    fun transmit(key: KeyEntry): Boolean = transmit(key.mode, key.addr, key.cmd)

    // ---------- 码表预设 ----------

    companion object {
        /** 从 assets/keymaps.json 读取预设列表 */
        fun loadPresets(context: Context): List<KeyPreset> {
            val out = ArrayList<KeyPreset>()
            val json = context.assets.open("keymaps.json").bufferedReader().use { it.readText() }
            val root = JSONObject(json)
            val arr = root.getJSONArray("presets")
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val mode = NecEncoder.parseMode(o.getString("mode"))
                val addr = o.getInt("addr")
                val cmds = HashMap<Char, Int>()
                val co = o.getJSONObject("cmdDigits")
                for (k in co.keys()) cmds[k[0]] = co.getInt(k)
                out.add(KeyPreset(o.getString("id"), o.getString("label"), mode, addr, cmds))
            }
            return out
        }
    }
}
