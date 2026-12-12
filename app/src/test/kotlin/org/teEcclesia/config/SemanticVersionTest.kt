package org.teEcclesia.config

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SemanticVersionTest {

    @Test
    fun `parse handles standard three part versions and suffixes`() {
        assertEquals(SemanticVersion(1, 4, 31), SemanticVersion.parse("1.4.31"))
        assertEquals(SemanticVersion(1, 4, 31), SemanticVersion.parse("1.4.31-debug"))
        assertEquals(SemanticVersion(1, 5, 0), SemanticVersion.parse("1.5"))
        assertEquals(SemanticVersion(2, 0, 0), SemanticVersion.parse(" 2 "))
    }

    @Test
    fun `parse returns null for invalid inputs`() {
        assertNull(SemanticVersion.parse(null))
        assertNull(SemanticVersion.parse(""))
        assertNull(SemanticVersion.parse("   "))
        assertNull(SemanticVersion.parse("abc"))
        assertNull(SemanticVersion.parse("1.2.3.4"))
        assertNull(SemanticVersion.parse("1.-2.3"))
    }

    @Test
    fun `compareTo compares major then minor then patch`() {
        assertEquals(0, SemanticVersion(1, 4, 31).compareTo(SemanticVersion(1, 4, 31)))
        assertTrue(SemanticVersion(2, 0, 0) > SemanticVersion(1, 9, 99))
        assertTrue(SemanticVersion(1, 5, 0) > SemanticVersion(1, 4, 31))
        assertTrue(SemanticVersion(1, 4, 32) > SemanticVersion(1, 4, 31))
        assertTrue(SemanticVersion(1, 4, 30) < SemanticVersion(1, 4, 31))
        assertTrue(SemanticVersion(1, 3, 99) < SemanticVersion(1, 4, 0))
        assertTrue(SemanticVersion(0, 9, 9) < SemanticVersion(1, 0, 0))
    }
}
