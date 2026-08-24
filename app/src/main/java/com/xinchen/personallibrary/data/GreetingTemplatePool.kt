package com.xinchen.personallibrary.data

import java.time.LocalDate
import java.time.LocalTime

object GreetingTemplatePool {
    private val formal = mapOf(
        "morning" to listOf("早安，{{name}}。今天想从哪里开始？", "早上好，{{name}}。我已经准备好了。"),
        "afternoon" to listOf("下午好，{{name}}。有什么需要一起梳理的吗？", "午后好，{{name}}。随时可以开始。"),
        "evening" to listOf("晚上好，{{name}}。今天有什么值得回顾？", "夜晚好，{{name}}。我在这里。"),
    )
    private val casual = mapOf(
        "morning" to listOf("早呀，{{name}}！今天想聊点什么？", "新的一天开始啦，{{name}}。"),
        "afternoon" to listOf("Hey，{{name}}，下午好呀！", "下午好，{{name}}，有什么新鲜事？"),
        "evening" to listOf("晚上好呀，{{name}}。今天过得怎么样？", "夜深啦，{{name}}，想聊聊今天吗？"),
    )

    fun render(name: String = "新晨", style: String = "casual", now: LocalTime = LocalTime.now(), date: LocalDate = LocalDate.now()): String {
        val period = when { now.hour < 12 -> "morning"; now.hour < 18 -> "afternoon"; else -> "evening" }
        val templates = (if (style == "formal") formal else casual).getValue(period)
        val index = (date.toEpochDay() + period.hashCode()).mod(templates.size)
        return templates[index].replace("{{name}}", name)
    }
}
