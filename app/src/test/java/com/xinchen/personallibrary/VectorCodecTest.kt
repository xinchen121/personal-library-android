package com.xinchen.personallibrary

import com.xinchen.personallibrary.data.VectorCodec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class VectorCodecTest {
    @Test fun roundTripPreservesValues() {
        val vector = floatArrayOf(-1.25f, 0f, 3.5f)
        assertArrayEquals(vector, VectorCodec.decode(VectorCodec.encode(vector)), 0f)
    }

    @Test fun cosineRanksSameDirectionHighest() {
        assertEquals(1f, VectorCodec.cosineSimilarity(floatArrayOf(1f, 2f), floatArrayOf(2f, 4f)), 0.0001f)
        assertEquals(0f, VectorCodec.cosineSimilarity(floatArrayOf(1f, 0f), floatArrayOf(0f, 1f)), 0.0001f)
    }
}
