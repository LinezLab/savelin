package com.pinfold.app.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DriveRetentionTest {
    private fun files(count: Int): List<DriveFile> =
        (1..count).map { DriveFile("id$it", "sonil-$it.zip.enc", modifiedTime = it * 1000L) }

    @Test
    fun keepsTheNewestSeven() {
        val plan = DriveRest.retentionPlan(files(10))
        assertEquals(3, plan.size)
        assertEquals(setOf("id1", "id2", "id3"), plan.map { it.id }.toSet())
    }

    @Test
    fun nothingIsDeletedBelowTheLimit() {
        assertTrue(DriveRest.retentionPlan(files(7)).isEmpty())
        assertTrue(DriveRest.retentionPlan(emptyList()).isEmpty())
    }

    @Test
    fun orderingDoesNotDependOnInputOrder() {
        val shuffled = files(9).shuffled()
        assertEquals(setOf("id1", "id2"), DriveRest.retentionPlan(shuffled).map { it.id }.toSet())
    }
}
