package com.eric.irzapper.ir

/**
 * 标准 NEC 红外协议编码器。
 *
 * 帧结构（载波 38kHz，所有字节低位 bit 先发）：
 *   引导码 9ms 高 + 4.5ms 低
 *   8bit 用户码(customCode) + 8bit 用户反码
 *   8bit 命令码(commandCode) + 8bit 命令反码
 *   结束脉冲 0.56ms
 *
 * 输出的 IntArray 为 ConsumerIrManager.transmit() 所需的"高/低电平交替时长（微秒）"序列。
 *
 * 说明：若 customCode > 0xFF，自动按"扩展 NEC"发送（16bit 地址 = 低字节 + 高字节，无用户反码，
 * 之后仍是命令码 + 命令反码），方便某些用 16 位地址的机顶盒遥控器。
 */
object NecProtocolEncoder {

    /** NEC 载波频率 */
    const val CARRIER_HZ = 38000

    // NEC 时序参数（微秒）
    const val HDR_MARK = 9000
    const val HDR_SPACE = 4500
    const val BIT_MARK = 560
    const val ONE_SPACE = 1690
    const val ZERO_SPACE = 560
    const val END_MARK = 560

    /** 生成一帧 NEC 的脉冲数组 */
    fun encode(customCode: Int, commandCode: Int): IntArray {
        val words = bytesOf(customCode, commandCode)
        return toPattern(words)
    }

    /** 按发送顺序返回各字节：标准 NEC 为 [用户码, ~用户码, 命令码, ~命令码]；扩展 NEC 为 [地址低, 地址高, 命令码, ~命令码] */
    fun bytesOf(customCode: Int, commandCode: Int): List<Int> {
        val addr = customCode and 0xFFFF
        val cmd = commandCode and 0xFF
        return if (addr <= 0xFF) {
            listOf(addr, addr.inv() and 0xFF, cmd, cmd.inv() and 0xFF)
        } else {
            listOf(addr and 0xFF, (addr shr 8) and 0xFF, cmd, cmd.inv() and 0xFF)
        }
    }

    /** 把若干字节按 NEC 规则展开为脉冲数组 */
    fun toPattern(words: List<Int>): IntArray {
        val bits = ArrayList<Boolean>(words.size * 8)
        for (w in words) {
            for (i in 0 until 8) bits.add(((w shr i) and 1) == 1)
        }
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

    /** 四位十六进制字节串，如 "3A C5 66 99"（发送顺序） */
    fun hexBytes(customCode: Int, commandCode: Int): String =
        bytesOf(customCode, commandCode).joinToString(" ") { "%02X".format(it) }

    /** 脉冲数组摘要（用于界面与日志） */
    fun pulseSummary(pattern: IntArray, limit: Int = 12): String {
        val head = pattern.take(limit).joinToString(",")
        return if (pattern.size > limit) "$head,…（共 ${pattern.size} 项）" else "$head（共 ${pattern.size} 项）"
    }
}
