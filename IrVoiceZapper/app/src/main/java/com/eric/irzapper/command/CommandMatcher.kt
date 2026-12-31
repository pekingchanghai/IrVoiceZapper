package com.eric.irzapper.command

/** 解析结果：给用户看的指令名 + 需要依次发送的按键 id 列表 */
data class ParsedCommand(
    val label: String,
    val keyIds: List<String>
)

/**
 * 本地规则指令匹配器（纯字符串/正则，毫秒级，零网络依赖）。
 *
 * 支持同义词与口语化表达：
 *   电源：关机 / 开机 / 电源 / 打开电视 / 关电视 / 闭屏
 *   音量：大声点 / 声音大点 / 音量加 / 调高音量 ；小声点 / 音量减 / 静音
 *   频道：换台 / 下一台 / 上一个台 / 频道加 / 切到五台 / 换到12台（中文数字与阿拉伯数字都支持，可转多键连发）
 *   导航：上 / 下 / 左 / 右 / 确定 / 好的 / 返回 / 回退 / 主页 / 首页 / 菜单
 */
object CommandMatcher {

    private val PUNCT = Regex("[\\s，。、！？!?,.；;：:\"'“”‘’()（）]+")

    // 频道号数字字符集（阿拉伯 + 中文）
    private const val NUM_CHARS = "0-9零一二两三四五六七八九十百"

    private val CHANNEL_PATTERNS = listOf(
        // 切到12台 / 换到五台 / 调到第3频道 / 切换到二十套
        Regex("(?:切到|换到|调到|转到|跳到|切换到|切至|换至|第)第?([$NUM_CHARS]+)(?:台|频道|套|号)?"),
        // 频道12 / 台5
        Regex("(?:频道|台)([$NUM_CHARS]+)"),
        // 12台 / 第十二台 / 五台
        Regex("^第?([$NUM_CHARS]+)台$"),
        // 裸数字 "12"
        Regex("^([0-9]{1,3})$")
    )

    /**
     * 解析识别文本为指令。匹配不到返回 null。
     */
    fun parse(rawInput: String): ParsedCommand? {
        val t = normalize(rawInput)
        if (t.isEmpty()) return null

        // 1) 频道号直切（优先，避免"换到5台"被"换台"类规则抢走）
        extractChannelNumber(t)?.let { n ->
            val digits = n.toString()
            return ParsedCommand(
                label = "频道 $digits",
                keyIds = digits.map { d -> "NUM_$d" }
            )
        }

        // 2) 多字口令（按优先级从上到下，长口令在前）
        when {
            containsAny(t, "下一台", "下个台", "下一个台", "下一个频道", "下个频道", "换下一台", "换台", "频道加", "频道+", "加个台", "往后换") ->
                return ParsedCommand("频道 +", listOf("CH_UP"))

            containsAny(t, "上一台", "上个台", "上一个台", "上一个频道", "上个频道", "换上一台", "频道减", "频道-", "减个台", "往前换") ->
                return ParsedCommand("频道 -", listOf("CH_DOWN"))

            containsAny(t, "静音", "关闭声音", "关声音", "无声") ->
                return ParsedCommand("静音", listOf("MUTE"))

            containsAny(
                t, "音量加", "音量大", "调高音量", "调大音量", "提高音量", "增大音量", "增加音量", "加大音量",
                "大声", "声音大", "声音调大", "声音调高", "大点声", "大一点声"
            ) -> return ParsedCommand("音量 +", listOf("VOL_UP"))

            containsAny(
                t, "音量减", "音量小", "调低音量", "调小音量", "降低音量", "减小音量", "减少音量", "变小音量",
                "小声", "声音小", "声音调小", "声音调低", "小点声", "小一点声"
            ) -> return ParsedCommand("音量 -", listOf("VOL_DOWN"))

            containsAny(t, "关机", "开机", "电源", "打开电视", "开电视", "关电视", "关闭电视", "关掉电视", "闭屏", "关屏", "关闭屏幕") ->
                return ParsedCommand("电源", listOf("POWER"))

            containsAny(t, "菜单") -> return ParsedCommand("菜单", listOf("MENU"))

            containsAny(t, "主页", "首页", "主界面", "主屏幕", "主屏", "回主屏", "桌面") ->
                return ParsedCommand("主页", listOf("HOME"))

            containsAny(t, "返回", "回退", "退一步", "返回上一", "退回") ->
                return ParsedCommand("返回", listOf("BACK"))

            containsAny(t, "确定", "确认", "好的", "ok", "enter", "yes") ->
                return ParsedCommand("确定", listOf("OK"))

            containsAny(t, "直播", "看电视") -> return ParsedCommand("直播", listOf("LIVE"))
        }

        // 3) 单字/短词方向键（要求整句精确匹配，避免子串误伤）
        return when (t) {
            "上", "向上", "上键", "向上键", "往上", "上移" -> ParsedCommand("上", listOf("UP"))
            "下", "向下", "下键", "向下键", "往下", "下移" -> ParsedCommand("下", listOf("DOWN"))
            "左", "向左", "左键", "向左键", "往左", "左移" -> ParsedCommand("左", listOf("LEFT"))
            "右", "向右", "右键", "向右键", "往右", "右移" -> ParsedCommand("右", listOf("RIGHT"))
            "好", "是" -> ParsedCommand("确定", listOf("OK"))
            else -> null
        }
    }

    /** 规范化：全角转半角、转小写、去标点空白 */
    fun normalize(input: String): String {
        val sb = StringBuilder()
        for (ch in input.trim()) {
            val c = when (ch) {
                in '０'..'９' -> '0' + (ch - '０')
                in 'Ａ'..'Ｚ' -> 'a' + (ch - 'Ａ')
                in 'ａ'..'ｚ' -> 'a' + (ch - 'ａ')
                else -> ch
            }
            sb.append(c.lowercaseChar())
        }
        return sb.toString().replace(PUNCT, "")
    }

    private fun containsAny(t: String, vararg keywords: String): Boolean =
        keywords.any { t.contains(it) }

    /** 从规范化文本中提取频道号（0..999），提取不到返回 null */
    private fun extractChannelNumber(t: String): Int? {
        for (p in CHANNEL_PATTERNS) {
            val m = p.find(t) ?: continue
            val s = m.groupValues.getOrNull(1).orEmpty()
            val n = chineseToInt(s) ?: continue
            if (n in 0..999) return n
        }
        return null
    }

    /** 阿拉伯数字或中文数字（一百以内够用，支持到九百九十九）→ Int */
    fun chineseToInt(s: String): Int? {
        if (s.isEmpty()) return null
        s.toIntOrNull()?.let { return it }
        val digits = mapOf(
            '零' to 0, '一' to 1, '二' to 2, '两' to 2, '三' to 3, '四' to 4,
            '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9
        )
        var total = 0
        var current = 0
        var seen = false
        for (c in s) {
            when {
                c in digits -> {
                    current = digits.getValue(c)
                    seen = true
                }
                c == '十' -> {
                    if (current == 0) current = 1
                    total += current * 10
                    current = 0
                    seen = true
                }
                c == '百' -> {
                    if (current == 0) current = 1
                    total += current * 100
                    current = 0
                    seen = true
                }
                else -> return null
            }
        }
        if (!seen) return null
        return total + current
    }
}
