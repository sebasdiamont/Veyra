package com.sebasdiamont.veyra.core.data.downloads

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.CookieManager
import com.sebasdiamont.veyra.core.data.local.DownloadRecordEntity
import com.sebasdiamont.veyra.core.data.local.DownloadStatus
import com.sebasdiamont.veyra.core.data.repository.BrowserDownloadsRepository
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** Abstraction for writing downloaded bytes (MediaStore on API 29+, app files dir on API 26-28, or fake in tests). */
interface DownloadSink {
  val contentUri: String?
  val localPath: String?
  val outputStream: OutputStream

  fun finalizeSuccess()

  fun abortAndDelete()
}

interface DownloadSinkFactory {
  fun create(fileName: String, mimeType: String?): DownloadSink

  fun deleteStoredFile(contentUri: String?, localPath: String?): Boolean
}

class AndroidDownloadSinkFactory(
  context: Context,
) : DownloadSinkFactory {
  private val appContext = context.applicationContext

  override fun create(fileName: String, mimeType: String?): DownloadSink {
    val safeName = fileName.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "descarga_veyra.bin" }
    val resolvedMime = mimeType?.takeIf { it.isNotBlank() } ?: "application/octet-stream"
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val resolver = appContext.contentResolver
      val values =
        ContentValues().apply {
          put(MediaStore.Downloads.DISPLAY_NAME, safeName)
          put(MediaStore.Downloads.MIME_TYPE, resolvedMime)
          put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
          put(MediaStore.Downloads.IS_PENDING, 1)
        }
      val uri =
        resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
          ?: error("No se pudo crear el archivo de descarga en MediaStore.")
      val out =
        resolver.openOutputStream(uri)
          ?: run {
            resolver.delete(uri, null, null)
            error("No se pudo abrir el flujo de escritura para la descarga.")
          }
      object : DownloadSink {
        override val contentUri: String = uri.toString()
        override val localPath: String? = null
        override val outputStream: OutputStream = out

        override fun finalizeSuccess() {
          val done = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
          resolver.update(uri, done, null, null)
        }

        override fun abortAndDelete() {
          runCatching { out.close() }
          runCatching { resolver.delete(uri, null, null) }
        }
      }
    } else {
      val dir =
        appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
          ?: File(appContext.filesDir, "downloads")
      dir.mkdirs()
      val target = uniqueFile(dir, safeName)
      val out = FileOutputStream(target)
      object : DownloadSink {
        override val contentUri: String? = null
        override val localPath: String = target.absolutePath
        override val outputStream: OutputStream = out

        override fun finalizeSuccess() = Unit

        override fun abortAndDelete() {
          runCatching { out.close() }
          runCatching { target.delete() }
        }
      }
    }
  }

  override fun deleteStoredFile(contentUri: String?, localPath: String?): Boolean {
    var deleted = false
    if (!contentUri.isNullOrBlank()) {
      deleted =
        runCatching {
          appContext.contentResolver.delete(Uri.parse(contentUri), null, null) > 0
        }.getOrDefault(false)
    }
    if (!localPath.isNullOrBlank()) {
      val file = File(localPath)
      if (file.exists()) {
        deleted = file.delete() || deleted
      }
    }
    return deleted
  }

  private fun uniqueFile(dir: File, name: String): File {
    val candidate = File(dir, name)
    if (!candidate.exists()) return candidate
    val dot = name.lastIndexOf('.')
    val base = if (dot > 0) name.substring(0, dot) else name
    val ext = if (dot > 0) name.substring(dot) else ""
    var idx = 1
    while (idx < 10_000) {
      val next = File(dir, "$base ($idx)$ext")
      if (!next.exists()) return next
      idx++
    }
    return File(dir, "${System.currentTimeMillis()}_$name")
  }
}

data class RemoteDownloadStream(
  val inputStream: InputStream,
  val contentLengthBytes: Long = -1L,
  val onClose: (() -> Unit)? = null,
)

private data class DownloadRequestContext(
  val requestHeaders: Map<String, String>,
  val isPrivate: Boolean,
)

/**
 * Real streaming download manager backed by Room + MediaStore/scoped storage.
 * Measures actual bytes transferred and rolling throughput (never simulated progress or speed).
 */
class BrowserDownloadManager(
  private val repository: BrowserDownloadsRepository,
  private val sinkFactory: DownloadSinkFactory,
  private val scope: CoroutineScope,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
  private val clockMillis: () -> Long = System::currentTimeMillis,
  private val streamOpener: (suspend (sourceUrl: String, requestHeaders: Map<String, String>, isPrivate: Boolean) -> RemoteDownloadStream?)? = null,
) {
  val downloads: Flow<List<DownloadRecordEntity>> = repository.downloads

  private val activeJobs = ConcurrentHashMap<Long, Job>()
  private val requestContexts = ConcurrentHashMap<Long, DownloadRequestContext>()

  suspend fun findDuplicateByUrl(sourceUrl: String): DownloadRecordEntity? =
    repository.findDuplicateByUrl(sourceUrl)

  /** Starts a real download using [inputStream] from GeckoView `WebResponse` or authenticated HTTP fallback. */
  fun enqueue(
    sourceUrl: String,
    fileName: String,
    mimeType: String?,
    totalBytes: Long,
    inputStream: InputStream? = null,
    onStarted: (Long) -> Unit = {},
    requestHeaders: Map<String, String> = emptyMap(),
    isPrivate: Boolean = false,
  ) {
    scope.launch(ioDispatcher) {
      val now = clockMillis()
      val id =
        repository.upsert(
          DownloadRecordEntity(
            fileName = fileName,
            sourceUrl = sourceUrl,
            mimeType = mimeType,
            totalBytes = totalBytes,
            downloadedBytes = 0L,
            speedBytesPerSec = 0L,
            status = DownloadStatus.WAITING,
            createdAtMillis = now,
          )
        )
      requestContexts[id] = DownloadRequestContext(requestHeaders, isPrivate)
      onStarted(id)
      val job = launchDownloadJob(id, sourceUrl, fileName, mimeType, totalBytes, inputStream, requestHeaders, isPrivate)
      activeJobs[id] = job
    }
  }

  fun cancel(id: Long) {
    activeJobs.remove(id)?.cancel()
    scope.launch(ioDispatcher) {
      val existing = repository.getById(id) ?: return@launch
      if (existing.status == DownloadStatus.DOWNLOADING || existing.status == DownloadStatus.WAITING) {
        sinkFactory.deleteStoredFile(existing.contentUri, existing.localPath)
        repository.upsert(
          existing.copy(
            status = DownloadStatus.CANCELLED,
            speedBytesPerSec = 0L,
            contentUri = null,
            localPath = null,
          )
        )
      }
    }
  }

  fun retry(id: Long) {
    scope.launch(ioDispatcher) {
      val existing = repository.getById(id) ?: return@launch
      if (existing.status != DownloadStatus.ERROR && existing.status != DownloadStatus.CANCELLED) {
        return@launch
      }
      repository.upsert(
        existing.copy(
          status = DownloadStatus.WAITING,
          downloadedBytes = 0L,
          speedBytesPerSec = 0L,
          errorMessage = null,
        )
      )
      val reqCtx = requestContexts[id]
      val job =
        launchDownloadJob(
          id = existing.id,
          sourceUrl = existing.sourceUrl,
          fileName = existing.fileName,
          mimeType = existing.mimeType,
          totalBytes = existing.totalBytes,
          initialStream = null,
          requestHeaders = reqCtx?.requestHeaders ?: emptyMap(),
          isPrivate = reqCtx?.isPrivate ?: false,
        )
      activeJobs[id] = job
    }
  }

  fun delete(id: Long) {
    activeJobs.remove(id)?.cancel()
    requestContexts.remove(id)
    scope.launch(ioDispatcher) {
      val existing = repository.getById(id)
      if (existing != null) {
        sinkFactory.deleteStoredFile(existing.contentUri, existing.localPath)
      }
      repository.delete(id)
    }
  }

  fun clearHistory() {
    scope.launch(ioDispatcher) {
      repository.clearFinished()
    }
  }

  private fun launchDownloadJob(
    id: Long,
    sourceUrl: String,
    fileName: String,
    mimeType: String?,
    totalBytes: Long,
    initialStream: InputStream?,
    requestHeaders: Map<String, String> = emptyMap(),
    isPrivate: Boolean = false,
  ): Job =
    scope.launch(ioDispatcher) {
      var sink: DownloadSink? = null
      var connection: HttpURLConnection? = null
      var remoteStream: RemoteDownloadStream? = null
      var stream: InputStream? = initialStream
      var expectedTotal = totalBytes
      try {
        if (stream == null) {
          remoteStream = streamOpener?.invoke(sourceUrl, requestHeaders, isPrivate)
          if (remoteStream != null) {
            stream = remoteStream.inputStream
            if (expectedTotal <= 0L && remoteStream.contentLengthBytes > 0L) {
              expectedTotal = remoteStream.contentLengthBytes
            }
          } else {
            connection =
              (URL(sourceUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                requestMethod = "GET"
                requestHeaders.forEach { (key, value) ->
                  if (key.isNotBlank() && value.isNotBlank()) {
                    setRequestProperty(key, value)
                  }
                }
                if (!isPrivate && requestHeaders.keys.none { it.equals("Cookie", ignoreCase = true) }) {
                  val cookie = runCatching { CookieManager.getInstance()?.getCookie(sourceUrl) }.getOrNull()
                  if (!cookie.isNullOrBlank()) {
                    setRequestProperty("Cookie", cookie)
                  }
                }
              }
            val code = connection.responseCode
            if (code !in 200..299) {
              error("El servidor respondió con código HTTP $code.")
            }
            if (expectedTotal <= 0L) {
              expectedTotal = connection.contentLengthLong
            }
            stream = connection.inputStream
          }
        }

        val activeSink = sinkFactory.create(fileName, mimeType).also { sink = it }
        val baseRecord =
          repository.getById(id)
            ?: return@launch
        repository.upsert(
          baseRecord.copy(
            status = DownloadStatus.DOWNLOADING,
            totalBytes = expectedTotal,
            contentUri = activeSink.contentUri,
            localPath = activeSink.localPath,
            errorMessage = null,
          )
        )

        val buffer = ByteArray(16 * 1024)
        var downloaded = 0L
        val startTime = clockMillis()
        var lastPublishTime = startTime
        var lastPublishBytes = 0L

        stream.use { input ->
          activeSink.outputStream.use { output ->
            while (true) {
              val read = input.read(buffer)
              if (read == -1) break
              output.write(buffer, 0, read)
              downloaded += read
              val now = clockMillis()
              val elapsed = now - lastPublishTime
              if (elapsed >= 250L) {
                val deltaBytes = downloaded - lastPublishBytes
                val speed = (deltaBytes * 1000L) / elapsed.coerceAtLeast(1L)
                lastPublishTime = now
                lastPublishBytes = downloaded
                val latest = repository.getById(id)
                if (latest != null && latest.status == DownloadStatus.DOWNLOADING) {
                  repository.upsert(
                    latest.copy(
                      downloadedBytes = downloaded,
                      totalBytes = expectedTotal,
                      speedBytesPerSec = speed.coerceAtLeast(0L),
                    )
                  )
                }
              }
            }
            output.flush()
          }
        }

        activeSink.finalizeSuccess()
        val doneRecord = repository.getById(id)
        if (doneRecord != null) {
          val totalElapsed = (clockMillis() - startTime).coerceAtLeast(1L)
          repository.upsert(
            doneRecord.copy(
              downloadedBytes = downloaded,
              totalBytes = if (expectedTotal > 0L) expectedTotal else downloaded,
              speedBytesPerSec = (downloaded * 1000L) / totalElapsed,
              status = DownloadStatus.COMPLETED,
              completedAtMillis = clockMillis(),
              errorMessage = null,
            )
          )
        }
      } catch (e: CancellationException) {
        sink?.abortAndDelete()
        val existing = repository.getById(id)
        if (existing != null && existing.status != DownloadStatus.CANCELLED) {
          repository.upsert(
            existing.copy(
              status = DownloadStatus.CANCELLED,
              speedBytesPerSec = 0L,
              contentUri = null,
              localPath = null,
            )
          )
        }
        throw e
      } catch (e: Exception) {
        sink?.abortAndDelete()
        val existing = repository.getById(id)
        if (existing != null) {
          repository.upsert(
            existing.copy(
              status = DownloadStatus.ERROR,
              speedBytesPerSec = 0L,
              contentUri = null,
              localPath = null,
              errorMessage = e.message?.takeIf { it.isNotBlank() } ?: "Error durante la descarga.",
            )
          )
        }
      } finally {
        activeJobs.remove(id)
        runCatching { stream?.close() }
        runCatching { remoteStream?.onClose?.invoke() }
        runCatching { connection?.disconnect() }
      }
    }
}
