package com.example.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.sebasdiamont.veyra.core.data.local.BookmarkEntity
import com.sebasdiamont.veyra.core.data.local.HistoryEntryEntity
import com.sebasdiamont.veyra.core.data.local.SyncState
import com.sebasdiamont.veyra.core.data.local.VeyraDatabase
import com.sebasdiamont.veyra.core.data.repository.RoomLocalBrowserRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VeyraDatabaseMigrationTest {

  @Test
  fun `migration 1 to 2 preserves all bookmarks and history as unowned local records`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dbName = "veyra_migration_1_2_test.db"
    context.deleteDatabase(dbName)
    val dbFile = context.getDatabasePath(dbName)
    dbFile.parentFile?.mkdirs()

    // Create a genuine Room v1 schema SQLite database and populate sample rows.
    SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { sqlite ->
      sqlite.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `bookmarks` (
          `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
          `title` TEXT NOT NULL,
          `url` TEXT NOT NULL,
          `folder` TEXT NOT NULL,
          `createdAtMillis` INTEGER NOT NULL,
          `updatedAtMillis` INTEGER NOT NULL
        )
        """.trimIndent()
      )
      sqlite.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `history_entries` (
          `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
          `title` TEXT NOT NULL,
          `url` TEXT NOT NULL,
          `visitedAtMillis` INTEGER NOT NULL
        )
        """.trimIndent()
      )
      sqlite.execSQL(
        """
        INSERT INTO bookmarks (title, url, folder, createdAtMillis, updatedAtMillis)
        VALUES
          ('Mozilla', 'https://mozilla.org', 'General', 1000, 1500),
          ('Kotlin', 'https://kotlinlang.org', 'Dev', 2000, 2500)
        """.trimIndent()
      )
      sqlite.execSQL(
        """
        INSERT INTO history_entries (title, url, visitedAtMillis)
        VALUES
          ('DuckDuckGo', 'https://duckduckgo.com', 3000),
          ('GitHub', 'https://github.com', 4000)
        """.trimIndent()
      )
      sqlite.version = 1
    }

    val migratedDb =
      Room.databaseBuilder(context, VeyraDatabase::class.java, dbName)
        .addMigrations(
          VeyraDatabase.MIGRATION_1_2,
          VeyraDatabase.MIGRATION_2_3,
          VeyraDatabase.MIGRATION_3_4,
        )
        .allowMainThreadQueries()
        .build()

    try {
      val repo = RoomLocalBrowserRepository(migratedDb.bookmarkDao(), migratedDb.historyDao())
      val bookmarks = repo.observeBookmarksForOwner(null).first()
      val history = repo.observeHistoryForOwner(null).first()

      assertEquals(2, bookmarks.size)
      assertEquals(2, history.size)

      val byUrl = bookmarks.associateBy { it.url }
      val mozilla = byUrl.getValue("https://mozilla.org")
      val kotlin = byUrl.getValue("https://kotlinlang.org")
      assertEquals("Mozilla", mozilla.title)
      assertEquals(1500L, mozilla.updatedAtMillis)
      assertNull(mozilla.ownerUid)
      assertEquals(SyncState.PENDING_UPSERT, mozilla.syncState)
      assertFalse(mozilla.isDeleted)
      assertTrue(mozilla.syncId.isNotBlank())
      assertTrue(kotlin.syncId.isNotBlank())
      assertNotEquals(mozilla.syncId, kotlin.syncId)

      val historyByUrl = history.associateBy { it.url }
      val ddg = historyByUrl.getValue("https://duckduckgo.com")
      val gh = historyByUrl.getValue("https://github.com")
      assertEquals(3000L, ddg.visitedAtMillis)
      assertEquals(3000L, ddg.updatedAtMillis)
      assertNull(ddg.ownerUid)
      assertEquals(SyncState.PENDING_UPSERT, ddg.syncState)
      assertFalse(ddg.isDeleted)
      assertNotEquals(ddg.syncId, gh.syncId)
    } finally {
      migratedDb.close()
      context.deleteDatabase(dbName)
    }
  }

  @Test
  fun `owner isolation keeps accounts separate and requires explicit claim for unowned rows`() =
    runTest {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val db =
        Room.inMemoryDatabaseBuilder(context, VeyraDatabase::class.java)
          .allowMainThreadQueries()
          .build()

      try {
        val repo = RoomLocalBrowserRepository(db.bookmarkDao(), db.historyDao())

        // 1. Local data created while signed out (ownerUid == null)
        repo.saveBookmark(
          BookmarkEntity(
            title = "Local Only",
            url = "https://local.example",
            createdAtMillis = 100L,
            updatedAtMillis = 100L,
          )
        )
        repo.recordVisit(
          HistoryEntryEntity(
            title = "Local Visit",
            url = "https://visit.example",
            visitedAtMillis = 150L,
          )
        )

        // 2. Account A synced data
        repo.saveBookmark(
          BookmarkEntity(
            ownerUid = "uid_alpha",
            title = "Alpha Doc",
            url = "https://alpha.example",
            createdAtMillis = 200L,
            updatedAtMillis = 200L,
            syncState = SyncState.SYNCED,
          )
        )

        // Account B logs in: must NOT inherit Account A data or auto-claim unowned rows
        assertEquals(0, repo.observeBookmarkCountForOwner("uid_beta").first())
        assertEquals(1, repo.observeBookmarkCountForOwner("uid_alpha").first())
        assertEquals(1, repo.unownedBookmarkCount.first())
        assertEquals(1, repo.unownedHistoryCount.first())

        // Explicit confirmation claims ONLY unowned rows for Account B, never Account A rows
        val claimed = repo.claimUnownedDataForAccount("uid_beta")
        assertEquals(2, claimed)
        assertEquals(1, repo.observeBookmarkCountForOwner("uid_beta").first())
        assertEquals(1, repo.observeHistoryCountForOwner("uid_beta").first())
        assertEquals(1, repo.observeBookmarkCountForOwner("uid_alpha").first())
        assertEquals(0, repo.unownedBookmarkCount.first())
      } finally {
        db.close()
      }
    }

  @Test
  fun `migration 2 to 3 adds sync_checkpoints without losing bookmarks or history`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dbName = "veyra_migration_2_3_test.db"
    context.deleteDatabase(dbName)
    val dbFile = context.getDatabasePath(dbName)
    dbFile.parentFile?.mkdirs()

    SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { sqlite ->
      sqlite.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `bookmarks` (
          `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
          `syncId` TEXT NOT NULL,
          `ownerUid` TEXT,
          `title` TEXT NOT NULL,
          `url` TEXT NOT NULL,
          `folder` TEXT NOT NULL,
          `createdAtMillis` INTEGER NOT NULL,
          `updatedAtMillis` INTEGER NOT NULL,
          `syncState` TEXT NOT NULL,
          `isDeleted` INTEGER NOT NULL,
          `deletedAtMillis` INTEGER
        )
        """.trimIndent()
      )
      sqlite.execSQL(
        "CREATE UNIQUE INDEX IF NOT EXISTS index_bookmarks_ownerUid_syncId ON bookmarks(ownerUid, syncId)"
      )
      sqlite.execSQL(
        "CREATE INDEX IF NOT EXISTS index_bookmarks_ownerUid_isDeleted_updatedAtMillis ON bookmarks(ownerUid, isDeleted, updatedAtMillis)"
      )
      sqlite.execSQL("CREATE INDEX IF NOT EXISTS index_bookmarks_syncState ON bookmarks(syncState)")

      sqlite.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `history_entries` (
          `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
          `syncId` TEXT NOT NULL,
          `ownerUid` TEXT,
          `title` TEXT NOT NULL,
          `url` TEXT NOT NULL,
          `visitedAtMillis` INTEGER NOT NULL,
          `updatedAtMillis` INTEGER NOT NULL,
          `syncState` TEXT NOT NULL,
          `isDeleted` INTEGER NOT NULL,
          `deletedAtMillis` INTEGER
        )
        """.trimIndent()
      )
      sqlite.execSQL(
        "CREATE UNIQUE INDEX IF NOT EXISTS index_history_entries_ownerUid_syncId ON history_entries(ownerUid, syncId)"
      )
      sqlite.execSQL(
        "CREATE INDEX IF NOT EXISTS index_history_entries_ownerUid_isDeleted_visitedAtMillis ON history_entries(ownerUid, isDeleted, visitedAtMillis)"
      )
      sqlite.execSQL(
        "CREATE INDEX IF NOT EXISTS index_history_entries_syncState ON history_entries(syncState)"
      )

      sqlite.execSQL(
        """
        INSERT INTO bookmarks (syncId, ownerUid, title, url, folder, createdAtMillis, updatedAtMillis, syncState, isDeleted, deletedAtMillis)
        VALUES ('sync-b1', 'uid_alpha', 'Veyra Docs', 'https://veyra.dev', 'Tech', 100, 200, 'SYNCED', 0, NULL)
        """.trimIndent()
      )
      sqlite.execSQL(
        """
        INSERT INTO history_entries (syncId, ownerUid, title, url, visitedAtMillis, updatedAtMillis, syncState, isDeleted, deletedAtMillis)
        VALUES ('sync-h1', 'uid_alpha', 'Example', 'https://example.org', 300, 300, 'PENDING_UPSERT', 0, NULL)
        """.trimIndent()
      )
      sqlite.version = 2
    }

    val migratedDb =
      Room.databaseBuilder(context, VeyraDatabase::class.java, dbName)
        .addMigrations(
          VeyraDatabase.MIGRATION_1_2,
          VeyraDatabase.MIGRATION_2_3,
          VeyraDatabase.MIGRATION_3_4,
        )
        .allowMainThreadQueries()
        .build()

    try {
      val repo = RoomLocalBrowserRepository(migratedDb.bookmarkDao(), migratedDb.historyDao())
      val bookmarks = repo.observeBookmarksForOwner("uid_alpha").first()
      val history = repo.observeHistoryForOwner("uid_alpha").first()
      assertEquals(1, bookmarks.size)
      assertEquals("sync-b1", bookmarks.first().syncId)
      assertEquals(1, history.size)
      assertEquals("sync-h1", history.first().syncId)
      assertNull(
        migratedDb.syncCheckpointDao().getCheckpoint("uid_alpha", "bookmarks")
      )
    } finally {
      migratedDb.close()
      context.deleteDatabase(dbName)
    }
  }

  @Test
  fun `migration 3 to 4 preserves data and creates expansion tables and columns`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dbName = "veyra_migration_3_4_test.db"
    context.deleteDatabase(dbName)
    val dbFile = context.getDatabasePath(dbName)
    dbFile.parentFile?.mkdirs()

    SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { sqlite ->
      sqlite.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `bookmarks` (
          `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
          `syncId` TEXT NOT NULL,
          `ownerUid` TEXT,
          `title` TEXT NOT NULL,
          `url` TEXT NOT NULL,
          `folder` TEXT NOT NULL,
          `createdAtMillis` INTEGER NOT NULL,
          `updatedAtMillis` INTEGER NOT NULL,
          `syncState` TEXT NOT NULL,
          `isDeleted` INTEGER NOT NULL,
          `deletedAtMillis` INTEGER
        )
        """.trimIndent()
      )
      sqlite.execSQL(
        "CREATE UNIQUE INDEX IF NOT EXISTS index_bookmarks_ownerUid_syncId ON bookmarks(ownerUid, syncId)"
      )
      sqlite.execSQL(
        "CREATE INDEX IF NOT EXISTS index_bookmarks_ownerUid_isDeleted_updatedAtMillis ON bookmarks(ownerUid, isDeleted, updatedAtMillis)"
      )
      sqlite.execSQL("CREATE INDEX IF NOT EXISTS index_bookmarks_syncState ON bookmarks(syncState)")

      sqlite.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `history_entries` (
          `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
          `syncId` TEXT NOT NULL,
          `ownerUid` TEXT,
          `title` TEXT NOT NULL,
          `url` TEXT NOT NULL,
          `visitedAtMillis` INTEGER NOT NULL,
          `updatedAtMillis` INTEGER NOT NULL,
          `syncState` TEXT NOT NULL,
          `isDeleted` INTEGER NOT NULL,
          `deletedAtMillis` INTEGER
        )
        """.trimIndent()
      )
      sqlite.execSQL(
        "CREATE UNIQUE INDEX IF NOT EXISTS index_history_entries_ownerUid_syncId ON history_entries(ownerUid, syncId)"
      )
      sqlite.execSQL(
        "CREATE INDEX IF NOT EXISTS index_history_entries_ownerUid_isDeleted_visitedAtMillis ON history_entries(ownerUid, isDeleted, visitedAtMillis)"
      )
      sqlite.execSQL(
        "CREATE INDEX IF NOT EXISTS index_history_entries_syncState ON history_entries(syncState)"
      )
      sqlite.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `sync_checkpoints` (
          `ownerUid` TEXT NOT NULL,
          `collectionName` TEXT NOT NULL,
          `lastServerSeconds` INTEGER NOT NULL,
          `lastServerNanos` INTEGER NOT NULL,
          `updatedAtMillis` INTEGER NOT NULL,
          PRIMARY KEY(`ownerUid`, `collectionName`)
        )
        """.trimIndent()
      )
      sqlite.execSQL(
        """
        INSERT INTO bookmarks (syncId, ownerUid, title, url, folder, createdAtMillis, updatedAtMillis, syncState, isDeleted, deletedAtMillis)
        VALUES ('sync-v3-b1', 'uid_alpha', 'Veyra', 'https://veyra.dev', 'General', 100, 200, 'SYNCED', 0, NULL)
        """.trimIndent()
      )
      sqlite.execSQL(
        """
        INSERT INTO sync_checkpoints (ownerUid, collectionName, lastServerSeconds, lastServerNanos, updatedAtMillis)
        VALUES ('uid_alpha', 'bookmarks', 50, 10, 500)
        """.trimIndent()
      )
      sqlite.version = 3
    }

    val migratedDb =
      Room.databaseBuilder(context, VeyraDatabase::class.java, dbName)
        .addMigrations(
          VeyraDatabase.MIGRATION_1_2,
          VeyraDatabase.MIGRATION_2_3,
          VeyraDatabase.MIGRATION_3_4,
        )
        .allowMainThreadQueries()
        .build()

    try {
      val repo = RoomLocalBrowserRepository(migratedDb.bookmarkDao(), migratedDb.historyDao())
      val bookmarks = repo.observeBookmarksForOwner("uid_alpha").first()
      assertEquals(1, bookmarks.size)
      assertEquals("sync-v3-b1", bookmarks.first().syncId)
      assertFalse(bookmarks.first().isFavorite)
      assertEquals(0, bookmarks.first().useCount)
      assertEquals(50L, migratedDb.syncCheckpointDao().getCheckpoint("uid_alpha", "bookmarks")?.lastServerSeconds)
      assertEquals(0, migratedDb.bookmarkFolderDao().observeForOwner("uid_alpha").first().size)
      assertEquals(0, migratedDb.readingListDao().observeForOwner("uid_alpha").first().size)
      assertEquals(0, migratedDb.downloadDao().observeAll().first().size)
      assertEquals(0, migratedDb.savedTabDao().getAllTabs().size)
      assertEquals(0, migratedDb.sitePermissionDao().observeAll().first().size)
    } finally {
      migratedDb.close()
      context.deleteDatabase(dbName)
    }
  }
}
