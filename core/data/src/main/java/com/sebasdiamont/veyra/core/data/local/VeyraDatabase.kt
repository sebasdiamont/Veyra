package com.sebasdiamont.veyra.core.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
  entities = [
    BookmarkEntity::class,
    HistoryEntryEntity::class,
    SyncCheckpointEntity::class,
    BookmarkFolderEntity::class,
    ReadingListItemEntity::class,
    DownloadRecordEntity::class,
    SavedTabEntity::class,
    TabGroupEntity::class,
    SitePermissionRecordEntity::class,
  ],
  version = 4,
  exportSchema = false,
)
@TypeConverters(VeyraRoomConverters::class)
abstract class VeyraDatabase : RoomDatabase() {
  abstract fun bookmarkDao(): BookmarkDao

  abstract fun historyDao(): HistoryDao

  abstract fun syncCheckpointDao(): SyncCheckpointDao

  abstract fun bookmarkFolderDao(): BookmarkFolderDao

  abstract fun readingListDao(): ReadingListDao

  abstract fun downloadDao(): DownloadDao

  abstract fun savedTabDao(): SavedTabDao

  abstract fun sitePermissionDao(): SitePermissionDao

  companion object {
    const val DATABASE_NAME: String = "veyra_local.db"

    private const val SQLITE_UUID_V4_EXPR =
      "lower(" +
        "hex(randomblob(4)) || '-' || " +
        "hex(randomblob(2)) || '-4' || " +
        "substr(hex(randomblob(2)), 2) || '-' || " +
        "substr('89ab', abs(random() % 4) + 1, 1) || " +
        "substr(hex(randomblob(2)), 2) || '-' || " +
        "hex(randomblob(6))" +
        ")"

    val MIGRATION_1_2: Migration =
      object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE bookmarks ADD COLUMN syncId TEXT NOT NULL DEFAULT ''")
          db.execSQL("ALTER TABLE bookmarks ADD COLUMN ownerUid TEXT DEFAULT NULL")
          db.execSQL(
            "ALTER TABLE bookmarks ADD COLUMN syncState TEXT NOT NULL DEFAULT 'PENDING_UPSERT'"
          )
          db.execSQL("ALTER TABLE bookmarks ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE bookmarks ADD COLUMN deletedAtMillis INTEGER DEFAULT NULL")
          db.execSQL("UPDATE bookmarks SET syncId = $SQLITE_UUID_V4_EXPR WHERE syncId = ''")
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS index_bookmarks_ownerUid_syncId " +
              "ON bookmarks(ownerUid, syncId)"
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_bookmarks_ownerUid_isDeleted_updatedAtMillis " +
              "ON bookmarks(ownerUid, isDeleted, updatedAtMillis)"
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_bookmarks_syncState ON bookmarks(syncState)"
          )

          db.execSQL("ALTER TABLE history_entries ADD COLUMN syncId TEXT NOT NULL DEFAULT ''")
          db.execSQL("ALTER TABLE history_entries ADD COLUMN ownerUid TEXT DEFAULT NULL")
          db.execSQL("ALTER TABLE history_entries ADD COLUMN updatedAtMillis INTEGER NOT NULL DEFAULT 0")
          db.execSQL(
            "ALTER TABLE history_entries ADD COLUMN syncState TEXT NOT NULL DEFAULT 'PENDING_UPSERT'"
          )
          db.execSQL("ALTER TABLE history_entries ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE history_entries ADD COLUMN deletedAtMillis INTEGER DEFAULT NULL")
          db.execSQL(
            "UPDATE history_entries SET updatedAtMillis = visitedAtMillis, syncId = $SQLITE_UUID_V4_EXPR " +
              "WHERE syncId = ''"
          )
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS index_history_entries_ownerUid_syncId " +
              "ON history_entries(ownerUid, syncId)"
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_history_entries_ownerUid_isDeleted_visitedAtMillis " +
              "ON history_entries(ownerUid, isDeleted, visitedAtMillis)"
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_history_entries_syncState " +
              "ON history_entries(syncState)"
          )
        }
      }

    val MIGRATION_2_3: Migration =
      object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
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
        }
      }

    /**
     * Non-destructive migration adding local-only bookmark attributes and browser expansion tables
     * (folders, reading list, downloads, saved tabs, tab groups, and site permissions).
     */
    val MIGRATION_3_4: Migration =
      object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE bookmarks ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE bookmarks ADD COLUMN useCount INTEGER NOT NULL DEFAULT 0")

          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `bookmark_folders` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `ownerUid` TEXT,
              `name` TEXT NOT NULL,
              `parentFolderName` TEXT,
              `createdAtMillis` INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS index_bookmark_folders_ownerUid_name " +
              "ON bookmark_folders(ownerUid, name)"
          )

          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `reading_list` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `ownerUid` TEXT,
              `title` TEXT NOT NULL,
              `url` TEXT NOT NULL,
              `isRead` INTEGER NOT NULL,
              `savedAtMillis` INTEGER NOT NULL,
              `readAtMillis` INTEGER
            )
            """.trimIndent()
          )
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS index_reading_list_ownerUid_url " +
              "ON reading_list(ownerUid, url)"
          )

          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `downloads` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `fileName` TEXT NOT NULL,
              `sourceUrl` TEXT NOT NULL,
              `mimeType` TEXT,
              `contentUri` TEXT,
              `localPath` TEXT,
              `totalBytes` INTEGER NOT NULL,
              `downloadedBytes` INTEGER NOT NULL,
              `speedBytesPerSec` INTEGER NOT NULL,
              `status` TEXT NOT NULL,
              `errorMessage` TEXT,
              `createdAtMillis` INTEGER NOT NULL,
              `completedAtMillis` INTEGER
            )
            """.trimIndent()
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_downloads_createdAtMillis ON downloads(createdAtMillis)"
          )

          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `saved_tabs` (
              `tabId` TEXT NOT NULL,
              `url` TEXT NOT NULL,
              `title` TEXT NOT NULL,
              `groupId` TEXT,
              `sortOrder` INTEGER NOT NULL,
              `isDesktopMode` INTEGER NOT NULL,
              `isActive` INTEGER NOT NULL,
              `sessionState` TEXT,
              `updatedAtMillis` INTEGER NOT NULL,
              PRIMARY KEY(`tabId`)
            )
            """.trimIndent()
          )

          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `tab_groups` (
              `groupId` TEXT NOT NULL,
              `name` TEXT NOT NULL,
              `colorKey` TEXT NOT NULL,
              `sortOrder` INTEGER NOT NULL,
              `createdAtMillis` INTEGER NOT NULL,
              PRIMARY KEY(`groupId`)
            )
            """.trimIndent()
          )

          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `site_permissions` (
              `origin` TEXT NOT NULL,
              `permissionKey` TEXT NOT NULL,
              `decision` TEXT NOT NULL,
              `updatedAtMillis` INTEGER NOT NULL,
              PRIMARY KEY(`origin`, `permissionKey`)
            )
            """.trimIndent()
          )
        }
      }

    @Volatile private var instance: VeyraDatabase? = null

    fun getInstance(context: Context): VeyraDatabase {
      return instance
        ?: synchronized(this) {
          instance
            ?: Room.databaseBuilder(
                context.applicationContext,
                VeyraDatabase::class.java,
                DATABASE_NAME,
              )
              .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
              .build()
              .also { instance = it }
        }
    }
  }
}
