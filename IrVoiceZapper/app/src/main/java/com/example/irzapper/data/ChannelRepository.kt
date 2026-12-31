package com.example.irzapper.data

import android.content.Context

data class Channel(val no: Int, val name: String) {
    /** 去掉清晰度后缀的干净名称 */
    val baseName: String by lazy {
        name.replace(Regex("(4K|8K|超清SDR|超清HDR|超清|高清|标清)$"), "").trim()
    }
}

/** 频道表加载（assets/channels.json，可被 filesDir 下的同名文件覆盖） */
class ChannelRepository(context: Context) {

    private val appCtx = context.applicationContext

    val channels: List<Channel> by lazy { load() }

    private fun load(): List<Channel> {
        val text: String = try {
            // 优先读取用户自定义频道表（filesDir/channels.json，可覆盖内置）
            val f = java.io.File(appCtx.filesDir, "channels.json")
            if (f.exists()) f.readText() else appCtx.assets.open("channels.json").bufferedReader().use { it.readText() }
        } catch (e: Exception) { return emptyList() }

        val out = ArrayList<Channel>()
        runCatching {
            val root = org.json.JSONArray(text)
            for (i in 0 until root.length()) {
                val o = root.getJSONObject(i)
                out.add(Channel(o.getInt("no"), o.getString("name")))
            }
        }
        return out.sortedBy { it.no }
    }

    fun byNumber(no: Int): Channel? = channels.firstOrNull { it.no == no }
}
