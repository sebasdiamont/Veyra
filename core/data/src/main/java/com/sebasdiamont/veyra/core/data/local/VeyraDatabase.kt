package com.sebasdiamont.veyra.core.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
  entities = [BookmarkEntity::class, HistoryEntryEntity::class, SyncCheckpointEntity::class],
  version = 3,
  exportSchema = false,
)
@TypeConverters(VeyraRoomConverters::class)
abstract class VeyraDatabase : RoomDatabase() {
  abstract fun bookmarkDao(): BookmarkDao

  abstract fun historyDao(): HistoryDao

  abstract fun syncCheckpointDao(): SyncCheckpointDao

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

    /**
     * Non-destructive migration preserving all v1 bookmarks and history entries as local unowned
     * (`ownerUid IS NULL`) records with unique `syncId` UUIDs and `PENDING_UPSERT` sync state.
     */
    val MIGRATION_1_2: Migration =
      object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
          // 1. Migrate bookmarks table
          db.execSQL("ALTER TABLE bookmarks ADD COLUMN syncId TEXT NOT NULL DEFAULT ''")
          db.execSQL("ALTER TABLE bookmarks ADD COLUMN ownerUid TEXT DEFAULT NULL")
          db.execSQL(
            "ALTER TABLE bookmarks ADD COLUMN syncState TEXT NOT NULL DEFAULT 'PENDING_UPSERT'"
          )
          db.execSQL("ALTER TABLE bookmarks ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE bookmarks ADD COLUMN deletedAtMillis INTEGER DEFAULT NULL")
          db.execSQL(
            "UPDATE bookmarks SET syncId = $SQLITE_UUID_V4_EXPR WHERE syncId = ''"
          )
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

          // 2. Migrate history_entries table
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

    /**
     * Non-destructive migration adding the per-owner incremental sync checkpoint table.
     */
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
              .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
              .build()
              .also { instance = it }
        }
    }
  }
}
