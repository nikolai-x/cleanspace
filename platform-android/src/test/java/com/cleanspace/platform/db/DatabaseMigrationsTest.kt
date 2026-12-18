package com.cleanspace.platform.db

import org.junit.Assert.assertEquals
import org.junit.Test

class DatabaseMigrationsTest {
    /** Fails the build when the version is raised without an upgrade step, instead of failing on the phone. */
    @Test
    fun everyVersionHasAnUpgradeStep() {
        assertEquals(
            (1 until DATABASE_VERSION).map { it to it + 1 },
            DATABASE_MIGRATIONS.map { it.startVersion to it.endVersion }
        )
    }
}
