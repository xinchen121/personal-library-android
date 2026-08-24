package com.xinchen.personallibrary

import com.xinchen.personallibrary.data.*
import org.junit.Assert.assertEquals
import org.junit.Test

class ChatRouterTest {
    @Test fun routesPureGreetingToTemplate() = assertEquals(ChatRoute.TEMPLATE, ChatRouter.decide("你好！").route)
    @Test fun doesNotHideMemoryQuestionBehindGreeting() = assertEquals(ChatRoute.AGENT, ChatRouter.decide("你好，你记得我上次说的吗？").route)
    @Test fun routesCapabilityQuestionToTool() = assertEquals(ChatRoute.TOOL, ChatRouter.decide("你有哪些工具").route)
    @Test fun routesLibraryCountToTool() = assertEquals(ChatRoute.TOOL, ChatRouter.decide("我有多少本书的笔记").route)
    @Test fun routesNamedBookNotesToTool() = assertEquals(ChatRoute.TOOL, ChatRouter.decide("《悉达多》有哪些笔记").route)
    @Test fun obviousGeneralKnowledgeSkipsPersonalRag() = assertEquals(ChatRoute.GENERAL_MODEL, ChatRouter.decide("牛顿第二定律是什么").route)
    @Test fun ambiguousQuestionUsesDynamicAgent() = assertEquals(ChatRoute.AGENT, ChatRouter.decide("帮忙比较两种可能性").route)
    @Test fun personalDefinitionDoesNotBecomeGeneralKnowledge() = assertEquals(ChatRoute.TOOL, ChatRouter.decide("我的长期画像是什么").route)
    @Test fun exactUniqueHitCanAnswerDirectly() {
        val hit = LayeredSemanticHit("EVIDENCE", "1", "我想学习摄影", "", "", "OPINION", "CONFIRMED", .96f)
        assertEquals(ChatRoute.DIRECT_SEARCH, ChatRouter.afterRetrieval("我说过想学摄影吗", listOf(hit)).route)
    }
    @Test fun synthesisQuestionUsesRag() {
        val hit = LayeredSemanticHit("EVIDENCE", "1", "证据", "", "", "OPINION", "CONFIRMED", .96f)
        assertEquals(ChatRoute.RAG, ChatRouter.afterRetrieval("为什么我最近有变化", listOf(hit)).route)
    }
}
