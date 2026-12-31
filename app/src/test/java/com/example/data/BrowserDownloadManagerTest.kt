package com.example.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.sebasdiamont.veyra.core.data.downloads.BrowserDownloadManager
import com.sebasdiamont.veyra.core.data.downloads.DownloadSink
import com.sebasdiamont.veyra.core.data.downloads.DownloadSinkFactory
import com.sebasdiamont.veyra.core.data.local.DownloadStatus
import com.sebasdiamont.veyra.core.data.local.VeyraDatabase
import com.sebasdiamont.veyra.core.data.repository.BrowserDownloadsRepository
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BrowserDownloadManagerTest {

  @Test
  fun `download writes real bytes, tracks completion, detects duplicates, and deletes file`() =
    runTest {
      val dispatcher = StandardTestDispatcher(testScheduler)
      val context = ApplicationProvider.getApplicationContext<Context>()
      val db =
        Room.inMemoryDatabaseBuilder(context, VeyraDatabase::class.java)
          .allowMainThreadQueries()
          .setQueryExecutor(dispatcher.asExecutor())
          .setTransactionExecutor(dispatcher.asExecutor())
          .build()
      val tempDir = File(context.cacheDir, "dl_test_${System.nanoTime()}").apply { mkdirs() }
      val createdFiles = mutableListOf<File>()
      val sinkFactory =
        object : DownloadSinkFactory {
          override fun create(fileName: String, mimeType: String?): DownloadSink {
            val file = File(tempDir, fileName)
            createdFiles.add(file)
            val out = FileOutputStream(file)
            return object : DownloadSink {
              override val contentUri: String? = null
              override val localPath: String = file.absolutePath
              override val outputStream: OutputStream = out

              override fun finalizeSuccess() = Unit

              override fun abortAndDelete() {
                runCatching { out.close() }
                file.delete()
              }
            }
          }

          override fun deleteStoredFile(contentUri: String?, localPath: String?): Boolean =
            localPath?.let { File(it).delete() } ?: false
        }

      try {
        val repo = BrowserDownloadsRepository(db.downloadDao())
        val manager =
          BrowserDownloadManager(
            repository = repo,
            sinkFactory = sinkFactory,
            scope = this,
            ioDispatcher = dispatcher,
          )
        val payload = ByteArray(4096) { (it % 127).toByte() }
        var startedId = -1L
        manager.enqueue(
          sourceUrl = "https://files.veyra.dev/sample.bin",
          fileName = "sample.bin",
          mimeType = "application/octet-stream",
          totalBytes = payload.size.toLong(),
          inputStream = ByteArrayInputStream(payload),
          onStarted = { startedId = it },
        )
        advanceUntilIdle()

        assertTrue(startedId > 0L)
        val all = repo.downloads.first()
        assertEquals(1, all.size)
        val record = all.first()
        assertEquals(DownloadStatus.COMPLETED, record.status)
        assertEquals(payload.size.toLong(), record.downloadedBytes)
        assertEquals(payload.size.toLong(), record.totalBytes)
        assertTrue(File(record.localPath!!).exists())
        assertEquals(payload.size.toLong(), File(record.localPath!!).length())

        // Duplicate detection finds completed download
        assertNotNull(manager.findDuplicateByUrl("https://files.veyra.dev/sample.bin"))

        // Delete removes both DB record and physical file
        manager.delete(record.id)
        advanceUntilIdle()
        assertTrue(repo.downloads.first().isEmpty())
        assertFalse(File(record.localPath!!).exists())
      } finally {
        db.close()
        tempDir.deleteRecursively()
      }
    }
}
