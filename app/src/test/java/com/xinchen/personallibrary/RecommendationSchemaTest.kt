package com.xinchen.personallibrary

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommendationSchemaTest {
    @Test fun roomSchemaContainsRecommendationFoundation() {
        val schema = File("schemas/com.xinchen.personallibrary.infrastructure.local.AppDatabase/10.json")
        assertTrue("Room 10 schema must be exported", schema.isFile)
        val content = schema.readText()
        listOf(
            "recommendation_batches",
            "book_recommendations",
            "book_relations",
            "recommendation_evidence",
            "recommendation_feedback",
        ).forEach { table -> assertTrue("Missing recommendation table: $table", content.contains("\"tableName\": \"$table\"")) }
    }
}
