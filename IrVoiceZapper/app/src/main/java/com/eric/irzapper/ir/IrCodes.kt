package com.eric.irzapper.ir

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** 单个按键定义：id（如 POWER）、显示名、命令码、可选独立用户码（覆盖顶层） */
data class IrKey(
    val id: String,
    val label: String,
    val command: Int,
    val customCode: Int? = null
)

/** 整套码库（对应 assets/ir_codes_hisense_ip911n.json） */
data class IrCodeSet(
    val device: String,
    val carrierHz: Int,
    val customCode: Int,
    val candidates: List<Int>,
    val keys: List<IrKey>
) {
    fun key(id: String): IrKey? = keys.firstOrNull { it.id == id }
}

/**
 * 码库加载器：所有红外键值来自 assets/ir_codes_hisense_ip911n.json，
 * 改 JSON 即可换码，无需改代码。
 */
object IrCodeRepository {

    const val ASSET_NAME = "ir_codes_hisense_ip911n.json"

    fun load(context: Context): IrCodeSet {
        val json = context.assets.open(ASSET_NAME).bufferedReader().use { it.readText() }
        return parse(json)
    }

    fun parse(json: String): IrCodeSet {
        val root = JSONObject(json)
        val device = root.optString("device", "海信 IP911N")
        val carrierHz = root.optInt("carrierHz", NecProtocolEncoder.CARRIER_HZ)
        val customCode = parseCode(root.optString("customCode", "0x00"))
        val candidates = ArrayList<Int>()
        val candArr = root.optJSONArray("customCodeCandidates") ?: JSONArray()
        for (i in 0 until candArr.length()) candidates.add(parseCode(candArr.getString(i)))

        val keys = ArrayList<IrKey>()
        val arr = root.getJSONArray("keys")
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val perKeyCustom = if (o.has("customCode")) parseCode(o.getString("customCode")) else null
            keys.add(
                IrKey(
                    id = o.getString("id"),
                    label = o.optString("label", o.getString("id")),
                    command = parseCode(o.getString("command")),
                    customCode = perKeyCustom
                )
            )
        }
        return IrCodeSet(device, carrierHz, customCode, candidates, keys)
    }

    /** 解析 "0x3A" / "3A" 之类的十六进制串（无前缀时也按十六进制），非法返回 0 */
    fun parseCode(text: String): Int = parseCodeOrNull(text) ?: 0

    fun parseCodeOrNull(text: String): Int? {
        val s = text.trim()
        if (s.isEmpty()) return null
        return try {
            if (s.startsWith("0x", ignoreCase = true)) s.substring(2).toLong(16).toInt()
            else s.toLong(16).toInt()
        } catch (e: NumberFormatException) {
            null
        }
    }
}
