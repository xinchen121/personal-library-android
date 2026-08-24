package com.xinchen.personallibrary

import com.xinchen.personallibrary.data.*
import org.junit.Assert.assertThrows
import org.junit.Test

class AnswerIntegrityValidatorTest {
    @Test fun rejectsCitationlessGroundedClaim() {
        val answer = GroundedAnswer("结论", listOf(AnswerPoint("判断", emptyList())), emptyList(), "MEDIUM")
        assertThrows(IllegalArgumentException::class.java) { AnswerIntegrityValidator.validate(answer, setOf("EVIDENCE:1"), true) }
    }

    @Test fun acceptsSupportedClaim() {
        val answer = GroundedAnswer("结论", listOf(AnswerPoint("判断", listOf(AnswerCitation("EVIDENCE:1", "支持")))), emptyList(), "LOW")
        AnswerIntegrityValidator.validate(answer, setOf("EVIDENCE:1"), true)
    }
}
