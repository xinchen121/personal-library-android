package com.xinchen.personallibrary.feature.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChatToolModelSelectionTest {
    @Test fun recognizes_xiaomi_natural_language_name() = assertEquals(
        "xiaomi",
        ChatToolModelSelection.find("请切换到小米模型")?.id,
    )

    @Test fun recognizes_openai_by_gpt_name() = assertEquals(
        "openai",
        ChatToolModelSelection.find("换成 GPT")?.id,
    )

    @Test fun does_not_guess_unknown_model() = assertNull(ChatToolModelSelection.find("换成一个不存在的模型"))
}
