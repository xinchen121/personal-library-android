package com.xinchen.personallibrary

import com.xinchen.personallibrary.data.ToolRegistry
import com.xinchen.personallibrary.data.ToolRisk
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentSafetyTest {
    @Test fun dynamicPlannerReceivesOnlyReadOnlyTools() {
        assertTrue(ToolRegistry.dynamicDefinitions.isNotEmpty())
        assertTrue(ToolRegistry.dynamicDefinitions.all { it.risk == ToolRisk.READ_ONLY })
    }

    @Test fun dynamicPlannerCannotSelectWritesOrUnsupportedPseudoTools() {
        val ids = ToolRegistry.dynamicDefinitions.mapTo(hashSetOf()) { it.id }
        assertFalse("sync_weread" in ids)
        assertFalse("generate_timeline" in ids)
        assertFalse("semantic_search" in ids)
        assertFalse("resolve_citation" in ids)
    }
}
