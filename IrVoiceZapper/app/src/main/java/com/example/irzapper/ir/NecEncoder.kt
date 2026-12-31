package com.example.irzapper.ir

/**
 * NEC 红外编码器
 * 生成 ConsumerIrManager.transmit() 需要的"开关交替时长"序列（微秒），载波 38kHz。
 *
 * 支持三种格式：
 *  std  : 8位地址 + 地址反码 + 8位命令 + 命令反码（标准 NEC）
 *  ext  : 16位地址 + 8位命令 + 命令反码（扩展 NEC，不再校验地址）
 *  nec2 : 16位地址 + 16位命令（NEC2，命令无反码）
 *
 * 所有字节按 LSB（低位在前）发送，与 NEC 协议一致。
 */
object NecEncoder {

    const val CARRIER_HZ = 38000

    // NEC 协议时序（微秒）
    private const val HDR_MARK = 9000    // 引导码 高电平 9ms
    private const val HDR_SPACE = 4500   // 引导码 低电平 4.5ms
    private const val BIT_MARK = 560     // 每个位 前置脉冲 560us
    private const val ONE_SPACE = 1690   // 逻辑1 的间隔
    private const val ZERO_SPACE = 560   // 逻辑0 的间隔
    private const val END_MARK = 560     // 结尾脉冲

    enum class Mode { STD, EXT, NEC2 }

    /** 基础帧构造：words 为按发送顺序排列的字节 */
    private fun frame(words: List<Int>): IntArray {
        val bits = ArrayList<Boolean>(words.size * 8)
        for (w in words) for (i in 0 until 8) bits.add(((w shr i) and 1) == 1)
        val pattern = ArrayList<Int>(bits.size * 2 + 3)
        pattern.add(HDR_MARK)
        pattern.add(HDR_SPACE)
        for (b in bits) {
            pattern.add(BIT_MARK)
            pattern.add(if (b) ONE_SPACE else ZERO_SPACE)
        }
        pattern.add(END_MARK)
        return pattern.toIntArray()
    }

    private val modeCache = HashMap<String, Mode>()
    fun parseMode(s: String): Mode = modeCache.getOrPut(s.lowercase()) {
        when (s.lowercase()) {
            "std", "nec1" -> Mode.STD
            "ext", "extended" -> Mode.EXT
            "nec2" -> Mode.NEC2
            else -> Mode.STD
        }
    }

    /** 按 mode 生成一帧红外波形 */
    fun encode(mode: Mode, addr: Int, cmd: Int): IntArray = when (mode) {
        Mode.STD -> frame(
            listOf(
                addr and 0xFF,
                (addr.inv() and 0xFF),
                cmd and 0xFF,
                (cmd.inv() and 0xFF)
            )
        )
        Mode.EXT -> frame(
            listOf(
                addr and 0xFF,
                (addr shr 8) and 0xFF,
                cmd and 0xFF,
                (cmd.inv() and 0xFF)
            )
        )
        Mode.NEC2 -> frame(
            listOf(
                addr and 0xFF,
                (addr shr 8) and 0xFF,
                cmd and 0xFF,
                (cmd shr 8) and 0xFF
            )
        )
    }
}
