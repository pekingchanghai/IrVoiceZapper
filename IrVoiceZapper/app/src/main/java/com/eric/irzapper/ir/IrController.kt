package com.eric.irzapper.ir

import android.content.Context
import android.hardware.ConsumerIrManager
import android.util.Log

/**
 * 红外发射器封装：检测红外硬件、查询支持的载波频率、发送脉冲序列。
 * 无红外硬件时不抛异常，由上层进入"模拟模式"。
 */
class IrController(context: Context) {

    private val ir: ConsumerIrManager? =
        context.applicationContext.getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager

    /** 设备是否带红外发射器 */
    val hasIrEmitter: Boolean = ir?.hasIrEmitter() == true

    /** 支持的载波频率范围 */
    val carrierRanges: List<IntRange> = runCatching {
        ir?.carrierFrequencies?.map { it.minFrequency..it.maxFrequency } ?: emptyList()
    }.getOrDefault(emptyList())

    /** 载波范围的文字描述（调试面板用） */
    val carrierSummary: String
        get() = if (carrierRanges.isEmpty()) "无数据" else carrierRanges.joinToString(" / ") { "${it.first}–${it.last} Hz" }

    /**
     * 以指定载波频率发送脉冲数组。返回是否成功。
     * 无红外硬件或系统抛异常时返回 false（不崩溃）。
     */
    fun transmit(carrierHz: Int, pattern: IntArray): Boolean {
        val mgr = ir ?: return false
        if (!hasIrEmitter) return false
        return try {
            mgr.transmit(carrierHz, pattern)
            true
        } catch (e: Exception) {
            Log.e(TAG, "transmit failed: ${e.message}", e)
            false
        }
    }

    companion object {
        private const val TAG = "IrController"
    }
}
