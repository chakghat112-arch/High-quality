package com.example.data.download

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.data.local.DownloadedTrackEntity
import com.example.data.local.OpenWaveDao
import com.example.data.model.DownloadStatus
import com.example.data.model.DownloadTaskState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap

class AudioDownloadManager(
    private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val dao: OpenWaveDao
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val _downloads = MutableStateFlow<Map<String, DownloadTaskState>>(emptyMap())
    val downloads: StateFlow<Map<String, DownloadTaskState>> = _downloads.asStateFlow()

    private val audioDir: File by lazy {
        val dir = File(context.filesDir, "offline_audio")
        if (!dir.exists()) dir.mkdirs()
        dir
    }

    fun startDownload(
        trackId: String,
        title: String,
        artistOrShow: String,
        sourceType: String,
        sourceId: String,
        remoteUrl: String,
        artworkUrl: String?,
        formatLabel: String,
        expectedSizeBytes: Long,
        durationSeconds: Long
    ) {
        if (activeJobs.containsKey(trackId)) return

        val job = scope.launch {
            _downloads.update { current ->
                current + (
                    trackId to DownloadTaskState(
                        trackId = trackId,
                        title = title,
                        artistOrShow = artistOrShow,
                        formatLabel = formatLabel,
                        bytesDownloaded = 0L,
                        totalBytes = expectedSizeBytes,
                        status = DownloadStatus.DOWNLOADING
                    )
                )
            }

            val ext = guessExtension(remoteUrl, formatLabel)
            val safeFileName = "${trackId.replace(Regex("[^a-zA-Z0-9._-]"), "_")}.$ext"
            val partFile = File(audioDir, "$safeFileName.part")
            val targetFile = File(audioDir, safeFileName)

            try {
                val request = Request.Builder()
                    .url(remoteUrl)
                    .header("User-Agent", "OpenWave/1.0 (Android Audio Reader)")
                    .build()

                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IllegalStateException("Server returned HTTP ${response.code}")
                    }
                    val body = response.body ?: throw IllegalStateException("Empty download body")
                    val contentLength = body.contentLength().takeIf { it > 0L } ?: expectedSizeBytes

                    body.byteStream().use { input ->
                        FileOutputStream(partFile).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            var bytesRead: Int
                            var totalRead = 0L
                            var lastEmitTime = 0L

                            while (input.read(buffer).also { bytesRead = it } != -1) {
                                output.write(buffer, 0, bytesRead)
                                totalRead += bytesRead

                                val now = System.currentTimeMillis()
                                if (now - lastEmitTime >= 150L) {
                                    lastEmitTime = now
                                    _downloads.update { current ->
                                        val existing = current[trackId] ?: return@update current
                                        current + (
                                            trackId to existing.copy(
                                                bytesDownloaded = totalRead,
                                                totalBytes = contentLength.coerceAtLeast(totalRead)
                                            )
                                        )
                                    }
                                }
                            }
                            output.flush()
                        }
                    }

                    if (targetFile.exists()) targetFile.delete()
                    if (!partFile.renameTo(targetFile)) {
                        partFile.copyTo(targetFile, overwrite = true)
                        partFile.delete()
                    }

                    val finalSize = targetFile.length()
                    val entity = DownloadedTrackEntity(
                        id = trackId,
                        title = title,
                        artistOrShow = artistOrShow,
                        sourceType = sourceType,
                        sourceId = sourceId,
                        remoteUrl = remoteUrl,
                        localPath = targetFile.absolutePath,
                        artworkUrl = artworkUrl,
                        formatLabel = formatLabel,
                        fileSizeBytes = finalSize,
                        durationSeconds = durationSeconds,
                        lastPositionMs = 0L,
                        downloadedAt = System.currentTimeMillis()
                    )
                    dao.upsertTrack(entity)

                    _downloads.update { current -> current - trackId }
                }
            } catch (e: CancellationException) {
                partFile.delete()
                _downloads.update { current -> current - trackId }
            } catch (e: Exception) {
                partFile.delete()
                _downloads.update { current ->
                    current + (
                        trackId to DownloadTaskState(
                            trackId = trackId,
                            title = title,
                            artistOrShow = artistOrShow,
                            formatLabel = formatLabel,
                            bytesDownloaded = 0L,
                            totalBytes = expectedSizeBytes,
                            status = DownloadStatus.FAILED,
                            errorMessage = e.message ?: "Download failed"
                        )
                    )
                }
            } finally {
                activeJobs.remove(trackId)
            }
        }
        activeJobs[trackId] = job
    }

    fun cancelOrDismissDownload(trackId: String) {
        activeJobs[trackId]?.cancel()
        activeJobs.remove(trackId)
        _downloads.update { current -> current - trackId }
    }

    suspend fun deleteDownloadedTrack(track: DownloadedTrackEntity) = withContext(Dispatchers.IO) {
        val file = File(track.localPath)
        if (file.exists()) {
            file.delete()
        }
        dao.deleteTrackById(track.id)
    }

    suspend fun exportToDeviceMusic(track: DownloadedTrackEntity): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val sourceFile = File(track.localPath)
            if (!sourceFile.exists()) {
                throw IllegalStateException("Offline file not found on device")
            }
            val ext = sourceFile.extension.ifBlank { "mp3" }
            val mimeType = when (ext.lowercase()) {
                "flac" -> "audio/flac"
                "m4a" -> "audio/mp4"
                "ogg", "opus" -> "audio/ogg"
                "wav" -> "audio/wav"
                else -> "audio/mpeg"
            }
            val cleanName = track.title.replace(Regex("[^a-zA-Z0-9 ._-]"), "_").take(64).trim()
            val displayName = "${cleanName.ifBlank { "OpenWave_Audio" }}.$ext"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
                    put(MediaStore.Audio.Media.TITLE, track.title)
                    put(MediaStore.Audio.Media.ARTIST, track.artistOrShow)
                    put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
                    put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/OpenWave")
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("Unable to create Music library entry")

                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(out)
                    }
                } ?: throw IllegalStateException("Failed to write to Music folder")

                values.clear()
                values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                "Saved to Music/OpenWave/$displayName"
            } else {
                val musicDir = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC)
                    ?: context.filesDir
                val exportDir = File(musicDir, "OpenWave").apply { if (!exists()) mkdirs() }
                val destFile = File(exportDir, displayName)
                sourceFile.copyTo(destFile, overwrite = true)
                "Exported to ${destFile.absolutePath}"
            }
        }
    }

    private fun guessExtension(url: String, formatLabel: String): String {
        val urlPath = url.substringBefore('?').lowercase()
        return when {
            urlPath.endsWith(".flac") || formatLabel.contains("FLAC", ignoreCase = true) -> "flac"
            urlPath.endsWith(".m4a") || formatLabel.contains("M4A", ignoreCase = true) -> "m4a"
            urlPath.endsWith(".ogg") || formatLabel.contains("OGG", ignoreCase = true) -> "ogg"
            urlPath.endsWith(".opus") -> "opus"
            urlPath.endsWith(".wav") || formatLabel.contains("WAV", ignoreCase = true) -> "wav"
            else -> "mp3"
        }
    }
}
