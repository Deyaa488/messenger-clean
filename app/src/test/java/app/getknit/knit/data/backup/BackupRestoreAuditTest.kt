package app.getknit.knit.data.backup

import app.getknit.knit.data.KnitDatabase
import app.getknit.knit.data.crypto.DatabaseKey
import app.getknit.knit.data.crypto.IdentityKeyStore
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class BackupRestoreAuditTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun createTargets(root: File): RestoreApplier.Targets {
        val dbDir = File(root, "databases").apply { mkdirs() }
        val filesDir = File(root, "files").apply { mkdirs() }
        val dsDir = File(filesDir, "datastore").apply { mkdirs() }
        return RestoreApplier.Targets(
            database = File(dbDir, KnitDatabase.DB_NAME),
            identity = File(filesDir, IdentityKeyStore.FILE_NAME),
            databaseKey = File(filesDir, DatabaseKey.KEY_FILE),
            settings = File(dsDir, "settings.preferences_pb"),
        )
    }

    @Test
    fun applyReplacesAllFilesAndRemovesStaleSqliteSidecars() {
        val root = tmp.newFolder("app-data")
        val staging = tmp.newFolder("restore-staging")
        val targets = createTargets(root)

        // Pre-existing live files and stale WAL/SHM/journal sidecars
        targets.database.writeBytes("old-db".toByteArray())
        val wal = File(targets.database.path + "-wal").apply { writeBytes("stale-wal".toByteArray()) }
        val shm = File(targets.database.path + "-shm").apply { writeBytes("stale-shm".toByteArray()) }
        val journal = File(targets.database.path + "-journal").apply { writeBytes("stale-journal".toByteArray()) }
        val settingsTmp = File(targets.settings.path + ".tmp").apply { writeBytes("stale-tmp".toByteArray()) }
        targets.identity.writeBytes("old-id".toByteArray())
        targets.databaseKey.writeBytes("old-key".toByteArray())
        targets.settings.writeBytes("old-settings".toByteArray())

        // Staged restore artifacts
        File(staging, BackupFormat.ENTRY_DATABASE).writeBytes("restored-db".toByteArray())
        File(staging, IdentityKeyStore.FILE_NAME).writeBytes("restored-id".toByteArray())
        File(staging, DatabaseKey.KEY_FILE).writeBytes("restored-key".toByteArray())
        File(staging, targets.settings.name).writeBytes("restored-settings".toByteArray())
        File(staging, RestoreApplier.MANIFEST).writeText(KnitDatabase.SCHEMA_VERSION.toString())
        File(staging, RestoreApplier.READY).writeText("ok")

        val applied = RestoreApplier.apply(staging, targets, KnitDatabase.SCHEMA_VERSION)

        assertTrue("Staged restore should apply cleanly", applied)
        assertArrayEquals("restored-db".toByteArray(), targets.database.readBytes())
        assertArrayEquals("restored-id".toByteArray(), targets.identity.readBytes())
        assertArrayEquals("restored-key".toByteArray(), targets.databaseKey.readBytes())
        assertArrayEquals("restored-settings".toByteArray(), targets.settings.readBytes())
        assertFalse("Stale WAL must be deleted before DB swap", wal.exists())
        assertFalse("Stale SHM must be deleted before DB swap", shm.exists())
        assertFalse("Stale journal must be deleted before DB swap", journal.exists())
        assertFalse("Stale settings .tmp must be deleted", settingsTmp.exists())
        assertFalse("Staging directory must be cleaned up after apply", staging.exists())
    }

    @Test
    fun applyRejectsNewerSchemaVersionAndDiscardsStaging() {
        val root = tmp.newFolder("app-data-downgrade")
        val staging = tmp.newFolder("restore-staging-downgrade")
        val targets = createTargets(root)
        targets.database.writeBytes("live-db".toByteArray())

        File(staging, BackupFormat.ENTRY_DATABASE).writeBytes("future-db".toByteArray())
        File(staging, RestoreApplier.MANIFEST).writeText((KnitDatabase.SCHEMA_VERSION + 1).toString())
        File(staging, RestoreApplier.READY).writeText("ok")

        val applied = RestoreApplier.apply(staging, targets, KnitDatabase.SCHEMA_VERSION)

        assertFalse("Newer schema restore must be rejected", applied)
        assertArrayEquals("live-db".toByteArray(), targets.database.readBytes())
        assertFalse("Rejected staging directory must be discarded", staging.exists())
    }

    @Test
    fun applyReturnsFalseWhenReadyMarkerIsAbsent() {
        val root = tmp.newFolder("app-data-noready")
        val staging = tmp.newFolder("restore-staging-noready")
        val targets = createTargets(root)
        targets.database.writeBytes("live-db".toByteArray())

        File(staging, BackupFormat.ENTRY_DATABASE).writeBytes("partial-db".toByteArray())
        File(staging, RestoreApplier.MANIFEST).writeText(KnitDatabase.SCHEMA_VERSION.toString())

        val applied = RestoreApplier.apply(staging, targets, KnitDatabase.SCHEMA_VERSION)

        assertFalse("Unready staging directory must not apply", applied)
        assertArrayEquals("live-db".toByteArray(), targets.database.readBytes())
    }

    @Test
    fun backupTablesCarryAllConversationDataWithoutOverlap() {
        val carried = BackupTables.CARRIED.toSet()
        val transient = BackupTables.TRANSIENT.toSet()

        assertTrue(carried.contains("messages"))
        assertTrue(carried.contains("peers"))
        assertTrue(carried.contains("peer_profiles"))
        assertTrue(carried.contains("groups"))
        assertTrue(carried.contains("blobs"))
        assertTrue(carried.contains("reactions"))
        assertTrue(carried.contains("message_receipts"))
        assertTrue("Carried and transient tables must not overlap", carried.intersect(transient).isEmpty())
        assertEquals(BackupTables.CARRIED.size, carried.size)
    }
}
