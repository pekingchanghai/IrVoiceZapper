package com.eric.irzapper

import com.eric.irzapper.command.CommandMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CommandMatcherTest {

    private fun ids(text: String): List<String>? = CommandMatcher.parse(text)?.keyIds

    @Test
    fun `power synonyms`() {
        for (t in listOf("关机", "开机", "电源", "打开电视", "关电视", "闭屏")) {
            assertEquals("输入：$t", listOf("POWER"), ids(t))
        }
    }

    @Test
    fun `volume synonyms`() {
        for (t in listOf("大声点", "声音大点", "音量加", "调高音量", "声音大一点", "大点声")) {
            assertEquals("输入：$t", listOf("VOL_UP"), ids(t))
        }
        for (t in listOf("小声点", "声音小点", "音量减", "调低音量", "音量小")) {
            assertEquals("输入：$t", listOf("VOL_DOWN"), ids(t))
        }
        assertEquals(listOf("MUTE"), ids("静音"))
    }

    @Test
    fun `repeated phrase collapses to one command`() {
        assertEquals(listOf("VOL_UP"), ids("声音大一点大一点"))
        assertEquals(listOf("VOL_UP"), ids("大声点大声点"))
    }

    @Test
    fun `channel switching arabic and chinese numerals`() {
        assertEquals(listOf("NUM_1", "NUM_2"), ids("切到12台"))
        assertEquals(listOf("NUM_1", "NUM_2"), ids("换到十二台"))
        assertEquals(listOf("NUM_5"), ids("切到五台"))
        assertEquals(listOf("NUM_1", "NUM_0"), ids("调到10台"))
        assertEquals(listOf("NUM_8", "NUM_5"), ids("频道85"))
        assertEquals(listOf("NUM_2"), ids("2台"))
        assertEquals(listOf("NUM_3"), ids("3"))
    }

    @Test
    fun `channel up and down`() {
        for (t in listOf("下一台", "下一个台", "换台", "频道加", "频道+")) {
            assertEquals("输入：$t", listOf("CH_UP"), ids(t))
        }
        for (t in listOf("上一台", "上一个台", "频道减", "频道-")) {
            assertEquals("输入：$t", listOf("CH_DOWN"), ids(t))
        }
    }

    @Test
    fun `navigation and system keys`() {
        assertEquals(listOf("UP"), ids("上"))
        assertEquals(listOf("DOWN"), ids("下"))
        assertEquals(listOf("LEFT"), ids("左"))
        assertEquals(listOf("RIGHT"), ids("右"))
        assertEquals(listOf("OK"), ids("确定"))
        assertEquals(listOf("OK"), ids("好的"))
        assertEquals(listOf("OK"), ids("确认"))
        assertEquals(listOf("BACK"), ids("返回"))
        assertEquals(listOf("BACK"), ids("回退"))
        assertEquals(listOf("HOME"), ids("主页"))
        assertEquals(listOf("HOME"), ids("首页"))
        assertEquals(listOf("MENU"), ids("菜单"))
    }

    @Test
    fun `unrelated text returns null`() {
        assertNull(CommandMatcher.parse("今天天气怎么样"))
        assertNull(CommandMatcher.parse(""))
        assertNull(CommandMatcher.parse("   "))
    }

    @Test
    fun `chinese numerals`() {
        assertEquals(12, CommandMatcher.chineseToInt("十二"))
        assertEquals(20, CommandMatcher.chineseToInt("二十"))
        assertEquals(10, CommandMatcher.chineseToInt("十"))
        assertEquals(105, CommandMatcher.chineseToInt("一百零五"))
        assertEquals(2, CommandMatcher.chineseToInt("两"))
        assertEquals(37, CommandMatcher.chineseToInt("37"))
    }
}
