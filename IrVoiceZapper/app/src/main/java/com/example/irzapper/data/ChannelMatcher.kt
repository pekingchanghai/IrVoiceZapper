package com.example.irzapper.data

/**
 * 频道名匹配引擎
 * 把口语识别文本（如 "中央五"、"央视5加"、"换到北京新闻"、"CCTV 5+"）
 * 解析为频道号。完全本机运行，纯字符串算法。
 */
object ChannelMatcher {

    // 中文数字 -> 阿拉伯数字
    private val CN_NUM = mapOf(
        '一' to 1, '二' to 2, '三' to 3, '四' to 4, '五' to 5,
        '六' to 6, '七' to 7, '八' to 8, '九' to 9, '零' to 0
    )
    private val CN_TEN = mapOf(
        "十" to 10, "十一" to 11, "十二" to 12, "十三" to 13, "十四" to 14,
        "十五" to 15, "十六" to 16, "十七" to 17, "十八" to 18, "十九" to 19
    )

    // 口语常用指令词，识别后先剔除
    private val FILLER = listOf(
        "我要看", "帮我换", "帮我切", "帮我调", "换台到", "换台", "切换到", "切换",
        "调到", "转到", "跳到", "换到", "切到", "播放", "看一下", "我想看", "看看",
        "打开", "频道", "台", "麻烦", "请", "给我", "把"
    )

    /** 生成一个频道的全部别名（含口语叫法） */
    fun aliasesFor(c: Channel): List<String> {
        val set = LinkedHashSet<String>()
        set.add(c.baseName.uppercase())
        set.add(c.name.uppercase())

        val base = c.baseName
        // CCTV-x / CCTVx / 中央x / 央视x / 央x
        val m = Regex("^CCTV[-·]?([0-9]+\\+?)$").find(base.uppercase())
        if (m != null) {
            val num = m.groupValues[1]
            set.add("CCTV$num")
            set.add("CCTV-$num")
            val n = num.trimEnd('+').toIntOrNull()
            if (n != null) {
                val cn = toChinese(n)
                if (num.endsWith("+")) {
                    // CCTV-5+：带"加"，不要生成去掉+的别名以免与 CCTV-5 冲突
                    set.add("中央${cn}加")
                    set.add("央视${cn}加")
                    set.add("央${cn}加")
                    set.add("五加")
                    set.add("CCTV${n}加")
                } else {
                    set.add("中央$cn")
                    set.add("央视$cn")
                    set.add("央$cn")
                }
            }
        }
        // BRTV-x -> 北京x / BTVx
        if (base.uppercase().startsWith("BRTV")) {
            val cat = base.replace(Regex("^(BRTV|北京)"), "").trim().uppercase()
            if (cat.isNotEmpty()) {
                set.add("北京$cat")
                set.add("BTV$cat")
                set.add("北京台$cat")
            }
        }
        // 北京卫视特殊别名
        if (base.contains("北京卫视")) {
            set.add("北京卫视")
            set.add("卫视")
        }
        return set.filter { it.isNotBlank() }
    }

    private fun toChinese(n: Int): String = when {
        n <= 9 -> CN_NUM.entries.firstOrNull { it.value == n }?.key?.toString() ?: n.toString()
        n == 10 -> "十"
        n < 20 -> "十" + (CN_NUM.entries.firstOrNull { it.value == n - 10 }?.key ?: "")
        else -> n.toString()
    }

    /** 规范化识别文本 */
    fun normalize(input: String): String {
        var s = input.uppercase().replace("\\s+".toRegex(), "")
        // 剔除指令前缀/后缀
        for (f in FILLER) s = s.replace(f, "")
        // 中央/央视 -> CCTV
        s = s.replace("中央", "CCTV").replace("央视", "CCTV")
        // 中文数字转阿拉伯：优先处理十位组合
        for ((k, v) in CN_TEN) s = s.replace(k, v.toString())
        for ((k, v) in CN_NUM) s = s.replace(k, ('0' + v))
        // "5加"/"5PLUS" -> "5+"；"PLUS" -> "+"
        s = s.replace("PLUS", "+")
        s = s.replace(Regex("([0-9])加"), "$1+")
        // 央x -> CCTVx（"央"前缀残留）
        s = s.replace("央", "CCTV")
        return s
    }

    /**
     * 匹配频道，返回按置信度排序的候选（最多 limit 个）。
     * @param input 识别出的原始文本
     */
    fun match(
        input: String,
        channels: List<Channel>,
        aliasIndex: Map<String, Int>,
        limit: Int = 3
    ): List<Channel> {
        if (input.isBlank()) return emptyList()
        val norm = normalize(input)
        if (norm.isEmpty()) return emptyList()

        // 纯数字：直接按频道号
        val numOnly = Regex("^([0-9]{1,3})$").find(norm)
        if (numOnly != null) {
            val no = numOnly.groupValues[1].toInt()
            return channels.filter { it.no == no }
        }

        // 精确别名命中优先（如 "北京新闻" -> BRTV新闻）
        aliasIndex[norm]?.let { no ->
            channels.firstOrNull { it.no == no }?.let { return listOf(it) }
        }

        data class Scored(val ch: Channel, val score: Double)

        val scored = ArrayList<Scored>()
        for (c in channels) {
            var best = 0.0
            for (a in aliasesFor(c)) {
                when {
                    a == norm -> best = maxOf(best, 100.0)
                    norm.contains(a) && a.length >= 2 -> best = maxOf(best, 80.0 + a.length)
                    a.contains(norm) && norm.length >= 2 -> best = maxOf(best, 60.0 + norm.length)
                    else -> {
                        val ratio = similarity(norm, a)
                        if (ratio >= 0.5) best = maxOf(best, ratio * 50)
                    }
                }
            }
            if (best > 0) scored.add(Scored(c, best))
        }
        return scored.sortedByDescending { it.score }.take(limit).map { it.ch }
    }

    /** 字符串相似度（1=完全相同） */
    fun similarity(a: String, b: String): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val dist = levenshtein(a, b)
        return 1.0 - dist.toDouble() / maxOf(a.length, b.length)
    }

    private fun levenshtein(a: String, b: String): Int {
        val m = a.length; val n = b.length
        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in 0..m) dp[i][0] = i
        for (j in 0..n) dp[0][j] = j
        for (i in 1..m) for (j in 1..n) {
            dp[i][j] = minOf(
                dp[i - 1][j] + 1,
                dp[i][j - 1] + 1,
                dp[i - 1][j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1
            )
        }
        return dp[m][n]
    }

    /** 构建别名索引：alias -> 频道号 */
    fun buildAliasIndex(channels: List<Channel>): Map<String, Int> {
        val idx = HashMap<String, Int>()
        for (c in channels) for (a in aliasesFor(c)) idx.putIfAbsent(a, c.no)
        return idx
    }
}
