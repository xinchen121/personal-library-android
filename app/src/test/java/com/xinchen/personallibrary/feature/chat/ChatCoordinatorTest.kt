package com.xinchen.personallibrary.feature.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatCoordinatorTest {
    private val coordinator = ChatCoordinator()

    @Test fun greeting_is_rendered_as_template_command() {
        val command = coordinator.prepare(ChatRequest("你好", "新晨", personalizationReady = true, hasBookContext = false))
        assertTrue(command is ChatCommand.Template)
    }

    @Test fun general_question_preserves_router_reason() {
        val command = coordinator.prepare(ChatRequest("牛顿第二定律是什么", "新晨", personalizationReady = true, hasBookContext = false))
        assertTrue(command is ChatCommand.GeneralModel)
    }

    @Test fun timeline_dependent_request_is_blocked_before_execution() {
        val command = coordinator.prepare(ChatRequest("根据我的时间轴推荐下一本书", "新晨", personalizationReady = false, hasBookContext = false))
        assertEquals(ChatCommand.PersonalizationRequired::class, command::class)
    }
}
