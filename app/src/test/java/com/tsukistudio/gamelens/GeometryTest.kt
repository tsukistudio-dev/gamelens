package com.tsukistudio.gamelens
import org.junit.Assert.*
import org.junit.Test

class GeometryTest {
    @Test fun meaningful() {
        assertTrue(Geometry.isMeaningful("Hello", 100, 30))
        assertFalse(Geometry.isMeaningful("12", 100, 30))
        assertFalse(Geometry.isMeaningful("a", 100, 30))
        assertFalse(Geometry.isMeaningful("Hello", 3, 30))
    }
    @Test fun fit() {
        val s = Geometry.fitTextSize(8f, 40f, 100) { (it * 3).toInt() }
        assertTrue(s in 32f..34f)
        assertEquals(8f, Geometry.fitTextSize(8f, 40f, 5) { (it * 3).toInt() }, 0.01f)
    }
    @Test fun clamp() {
        assertArrayEquals(intArrayOf(0, 0, 100, 50), Geometry.clamp(-5, -1, 200, 60, 100, 50))
    }
    @Test fun key() {
        assertEquals(Geometry.cacheKey("en", "ar", "a  b\n c"), Geometry.cacheKey("en", "ar", " a b c "))
    }
}
