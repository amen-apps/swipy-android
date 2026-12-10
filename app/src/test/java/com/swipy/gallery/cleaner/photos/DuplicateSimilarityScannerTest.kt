package com.swipy.gallery.cleaner.photos

import com.swipy.gallery.cleaner.photos.domain.filters.DuplicateSimilarityScanner
import com.swipy.gallery.cleaner.photos.ui.components.formatStorageSize
import org.junit.Assert.assertEquals
import org.junit.Test

class DuplicateSimilarityScannerTest {

    @Test
    fun hammingDistance_identicalHashes_isZero() {
        assertEquals(0, DuplicateSimilarityScanner.hammingDistance(0x123456789ABCDEF0L, 0x123456789ABCDEF0L))
    }

    @Test
    fun hammingDistance_differingBits_isAccurate() {
        assertEquals(2, DuplicateSimilarityScanner.hammingDistance(0b1010L, 0b1100L))
    }

    @Test
    fun formatStorageSize_formatsMbAndGbCleanly() {
        assertEquals("0 MB", formatStorageSize(0L))
        assertEquals("5.0 MB", formatStorageSize(5L * 1024 * 1024))
        assertEquals("1.50 GB", formatStorageSize((1.5 * 1024 * 1024 * 1024).toLong()))
    }
}
