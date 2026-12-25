package dev.videodiary.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaceTagTest {
    @Test
    fun townIsTheTag() {
        assertEquals("Alanya", Tags.placeTag("Alanya, Türkiye"))
        assertNull(Tags.placeTag(null))
        assertNull(Tags.placeTag(""))
    }
}
