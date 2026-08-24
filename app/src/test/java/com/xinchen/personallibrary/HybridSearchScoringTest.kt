package com.xinchen.personallibrary

import com.xinchen.personallibrary.data.HybridSearchScoring
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HybridSearchScoringTest {
    @Test fun exactKeywordMatchOutranksWeakSemanticMatch() {
        val score = HybridSearchScoring.combine("长期画像", "用途：更新长期画像并保留证据", .42f)
        assertEquals(1f, score, .0001f)
    }

    @Test fun relatedCharacterGramsBoostDirectRetrieval() {
        val score = HybridSearchScoring.combine("知识检索工具", "本地知识库支持检索与工具说明", .40f)
        assertTrue(score > .65f)
    }

    @Test fun unrelatedTextKeepsSemanticScore() {
        val score = HybridSearchScoring.combine("长期画像", "同步微信读书书架", .37f)
        assertEquals(.37f, score, .0001f)
    }
}
