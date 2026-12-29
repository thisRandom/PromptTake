package app.prompttake

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.AudioAttributes
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import java.io.File
import java.io.FileInputStream
import java.io.IOException

object AudioStorage {
    const val SUBFOLDER = "Teleprompter"
    const val MIME_TYPE_M4A = "audio/mp4"
    val RELATIVE_DIR: String = "${Environment.DIRECTORY_MUSIC}/$SUBFOLDER/"
    internal val RELATIVE_DIR_NO_SLASH: String = "${Environment.DIRECTORY_MUSIC}/$SUBFOLDER"

    fun listRecordings(context: Context): Map<String, RecordingInfo> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            listRecordingsMediaStore(context)
        } else {
            listRecordingsLegacy()
        }
    }

    fun saveRecording(
        context: Context,
        segmentName: String,
        tempFile: File,
        fallbackDurationMs: Long
    ): Result<RecordingInfo> {
        if (!tempFile.exists() || tempFile.length() <= 0L) {
            return Result.failure(IOException("录音临时文件为空"))
        }
        val measuredDuration = readDurationMs(tempFile).let {
            if (it > 0L) it else fallbackDurationMs.coerceAtLeast(0L)
        }
        val fileName = "$segmentName.m4a"
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveRecordingMediaStore(context, segmentName, fileName, tempFile, measuredDuration)
        } else {
            saveRecordingLegacy(context, segmentName, fileName, tempFile, measuredDuration)
        }
    }

    fun renameRecording(
        context: Context,
        oldName: String,
        newName: String
    ): Result<Unit> {
        if (oldName == newName) return Result.success(Unit)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            renameRecordingMediaStore(context, "$oldName.m4a", "$newName.m4a")
        } else {
            renameRecordingLegacy(context, "$oldName.m4a", "$newName.m4a")
        }
    }

    fun deleteRecording(context: Context, segmentName: String): Result<Unit> {
        val fileName = "$segmentName.m4a"
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            deleteRecordingMediaStore(context, fileName)
        } else {
            deleteRecordingLegacy(context, fileName)
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun listRecordingsMediaStore(context: Context): Map<String, RecordingInfo> {
        val result = LinkedHashMap<String, RecordingInfo>()
        val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.SIZE
        )
        val selection =
            "(${MediaStore.Audio.Media.RELATIVE_PATH} = ? OR ${MediaStore.Audio.Media.RELATIVE_PATH} = ?) " +
                "AND ${MediaStore.Audio.Media.IS_PENDING} = 0"
        val selectionArgs = arrayOf(RELATIVE_DIR, RELATIVE_DIR_NO_SLASH)
        val sortOrder = "${MediaStore.Audio.Media.DATE_MODIFIED} DESC"

        try {
            context.contentResolver.query(
                collection,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)

                while (cursor.moveToNext()) {
                    val displayName = cursor.getString(nameCol) ?: continue
                    if (!displayName.endsWith(".m4a", ignoreCase = true)) continue
                    val segName = displayName.dropLast(4)
                    if (segName.isEmpty() || result.containsKey(segName)) continue

                    val size = cursor.getLong(sizeCol)
                    if (size <= 0L) continue

                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(collection, id)
                    val storeDuration = cursor.getLong(durCol)
                    val durationMs = if (storeDuration > 0L) {
                        storeDuration
                    } else {
                        readDurationMs(context, uri)
                    }

                    result[segName] = RecordingInfo(
                        name = segName,
                        fileName = displayName,
                        uri = uri,
                        durationMs = durationMs,
                        sizeBytes = size
                    )
                }
            }
        } catch (_: Exception) {
            // Return whatever was successfully scanned
        }
        return result
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun findMediaStoreUris(context: Context, fileName: String): List<Uri> {
        val uris = mutableListOf<Uri>()
        val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val projection = arrayOf(MediaStore.Audio.Media._ID)
        val selection =
            "${MediaStore.Audio.Media.DISPLAY_NAME} = ? AND " +
                "(${MediaStore.Audio.Media.RELATIVE_PATH} = ? OR ${MediaStore.Audio.Media.RELATIVE_PATH} = ?)"
        val selectionArgs = arrayOf(fileName, RELATIVE_DIR, RELATIVE_DIR_NO_SLASH)

        context.contentResolver.query(
            collection,
            projection,
            selection,
            selectionArgs,
            null
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            while (cursor.moveToNext()) {
                uris.add(ContentUris.withAppendedId(collection, cursor.getLong(idCol)))
            }
        }
        return uris
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun saveRecordingMediaStore(
        context: Context,
        segmentName: String,
        fileName: String,
        tempFile: File,
        durationMs: Long
    ): Result<RecordingInfo> {
        val resolver = context.contentResolver
        val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

        // Remove previous recording of the same segment so overwrite keeps the exact name
        val existingUris = try {
            findMediaStoreUris(context, fileName)
        } catch (e: Exception) {
            return Result.failure(e)
        }

        for (existing in existingUris) {
            try {
                resolver.delete(existing, null, null)
            } catch (e: SecurityException) {
                return Result.failure(
                    IOException("无法覆盖已存在的外部文件 $RELATIVE_DIR$fileName，请先在文件管理中删除或改名。", e)
                )
            }
        }

        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Audio.Media.MIME_TYPE, MIME_TYPE_M4A)
            put(MediaStore.Audio.Media.RELATIVE_PATH, RELATIVE_DIR)
            put(MediaStore.Audio.Media.IS_PENDING, 1)
            if (durationMs > 0L) {
                put(MediaStore.Audio.Media.DURATION, durationMs)
            }
        }

        val uri = resolver.insert(collection, values)
            ?: return Result.failure(IOException("无法在 $RELATIVE_DIR 创建音频文件"))

        return try {
            resolver.openOutputStream(uri, "w")?.use { output ->
                FileInputStream(tempFile).use { input ->
                    input.copyTo(output)
                }
                output.flush()
            } ?: throw IOException("无法打开音频输出流")

            val doneValues = ContentValues().apply {
                put(MediaStore.Audio.Media.IS_PENDING, 0)
                if (durationMs > 0L) {
                    put(MediaStore.Audio.Media.DURATION, durationMs)
                }
            }
            resolver.update(uri, doneValues, null, null)

            Result.success(
                RecordingInfo(
                    name = segmentName,
                    fileName = fileName,
                    uri = uri,
                    durationMs = durationMs,
                    sizeBytes = tempFile.length()
                )
            )
        } catch (e: Exception) {
            try {
                resolver.delete(uri, null, null)
            } catch (_: Exception) {
            }
            Result.failure(e)
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun renameRecordingMediaStore(
        context: Context,
        oldFileName: String,
        newFileName: String
    ): Result<Unit> {
        val resolver = context.contentResolver
        return try {
            val oldUris = findMediaStoreUris(context, oldFileName)
            if (oldUris.isEmpty()) return Result.success(Unit)

            val conflictUris = findMediaStoreUris(context, newFileName)
            for (conflict in conflictUris) {
                resolver.delete(conflict, null, null)
            }

            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, newFileName)
            }
            val updated = resolver.update(oldUris.first(), values, null, null)
            if (updated > 0) {
                Result.success(Unit)
            } else {
                Result.failure(IOException("重命名音频文件失败"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun deleteRecordingMediaStore(context: Context, fileName: String): Result<Unit> {
        return try {
            val uris = findMediaStoreUris(context, fileName)
            for (uri in uris) {
                context.contentResolver.delete(uri, null, null)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    @Suppress("DEPRECATION")
    internal fun legacyMusicDir(): File {
        val musicRoot = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
        return File(musicRoot, SUBFOLDER)
    }

    private fun listRecordingsLegacy(): Map<String, RecordingInfo> {
        val dir = legacyMusicDir()
        if (!dir.exists() || !dir.isDirectory) return emptyMap()
        val files = dir.listFiles() ?: return emptyMap()
        val result = LinkedHashMap<String, RecordingInfo>()
        for (file in files) {
            if (!file.isFile || file.length() <= 0L) continue
            if (!file.name.endsWith(".m4a", ignoreCase = true)) continue
            val segName = file.name.dropLast(4)
            if (segName.isEmpty()) continue
            result[segName] = RecordingInfo(
                name = segName,
                fileName = file.name,
                uri = Uri.fromFile(file),
                durationMs = readDurationMs(file),
                sizeBytes = file.length()
            )
        }
        return result
    }

    private fun saveRecordingLegacy(
        context: Context,
        segmentName: String,
        fileName: String,
        tempFile: File,
        durationMs: Long
    ): Result<RecordingInfo> {
        return try {
            val dir = legacyMusicDir()
            if (!dir.exists() && !dir.mkdirs()) {
                return Result.failure(IOException("无法创建目录 ${dir.absolutePath}"))
            }
            val target = File(dir, fileName)
            tempFile.copyTo(target, overwrite = true)
            MediaScannerConnection.scanFile(
                context,
                arrayOf(target.absolutePath),
                arrayOf(MIME_TYPE_M4A),
                null
            )
            Result.success(
                RecordingInfo(
                    name = segmentName,
                    fileName = fileName,
                    uri = Uri.fromFile(target),
                    durationMs = durationMs,
                    sizeBytes = target.length()
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun renameRecordingLegacy(
        context: Context,
        oldFileName: String,
        newFileName: String
    ): Result<Unit> {
        return try {
            val dir = legacyMusicDir()
            val oldFile = File(dir, oldFileName)
            if (!oldFile.exists()) return Result.success(Unit)
            val newFile = File(dir, newFileName)
            if (newFile.exists()) {
                newFile.delete()
            }
            if (!oldFile.renameTo(newFile)) {
                return Result.failure(IOException("重命名音频文件失败"))
            }
            MediaScannerConnection.scanFile(
                context,
                arrayOf(oldFile.absolutePath, newFile.absolutePath),
                arrayOf(MIME_TYPE_M4A, MIME_TYPE_M4A),
                null
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun deleteRecordingLegacy(context: Context, fileName: String): Result<Unit> {
        return try {
            val file = File(legacyMusicDir(), fileName)
            if (file.exists()) {
                file.delete()
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(file.absolutePath),
                    arrayOf(MIME_TYPE_M4A),
                    null
                )
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun readDurationMs(file: File): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun readDurationMs(context: Context, uri: Uri): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }
}

class AudioRecorder {
    data class CompletedTake(
        val tempFile: File,
        val elapsedMs: Long
    )

    private var recorder: MediaRecorder? = null
    private var tempFile: File? = null
    private var startElapsedRealtimeMs: Long = 0L

    var isRecording: Boolean = false
        private set

    fun start(context: Context): Result<Unit> {
        cancel()
        val outputFile = File(context.cacheDir, "rec_${System.currentTimeMillis()}.m4a")
        val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }

        return try {
            mediaRecorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(SAMPLE_RATE_HZ)
                setAudioChannels(CHANNELS_MONO)
                setAudioEncodingBitRate(BITRATE_BPS)
                setOutputFile(outputFile.absolutePath)
                prepare()
                start()
            }
            recorder = mediaRecorder
            tempFile = outputFile
            startElapsedRealtimeMs = SystemClock.elapsedRealtime()
            isRecording = true
            Result.success(Unit)
        } catch (e: Exception) {
            try {
                mediaRecorder.reset()
                mediaRecorder.release()
            } catch (_: Exception) {
            }
            outputFile.delete()
            isRecording = false
            Result.failure(e)
        }
    }

    fun stop(): Result<CompletedTake> {
        val currentRecorder = recorder
        val currentFile = tempFile
        val elapsed = if (isRecording) {
            (SystemClock.elapsedRealtime() - startElapsedRealtimeMs).coerceAtLeast(0L)
        } else {
            0L
        }

        recorder = null
        tempFile = null
        isRecording = false

        if (currentRecorder == null || currentFile == null) {
            return Result.failure(IllegalStateException("当前未在录音"))
        }

        return try {
            currentRecorder.stop()
            currentRecorder.reset()
            currentRecorder.release()
            if (!currentFile.exists() || currentFile.length() <= 0L) {
                currentFile.delete()
                Result.failure(IOException("录音数据为空，未保存"))
            } else {
                Result.success(CompletedTake(tempFile = currentFile, elapsedMs = elapsed))
            }
        } catch (e: RuntimeException) {
            // Common when stop() is called immediately after start()
            try {
                currentRecorder.reset()
                currentRecorder.release()
            } catch (_: Exception) {
            }
            currentFile.delete()
            Result.failure(IOException("录音时间太短，未保存", e))
        }
    }

    fun cancel() {
        val currentRecorder = recorder
        val currentFile = tempFile
        recorder = null
        tempFile = null
        isRecording = false

        if (currentRecorder != null) {
            try {
                currentRecorder.stop()
            } catch (_: Exception) {
            }
            try {
                currentRecorder.reset()
            } catch (_: Exception) {
            }
            try {
                currentRecorder.release()
            } catch (_: Exception) {
            }
        }
        currentFile?.delete()
    }

    fun elapsedMs(): Long {
        return if (isRecording) {
            (SystemClock.elapsedRealtime() - startElapsedRealtimeMs).coerceAtLeast(0L)
        } else {
            0L
        }
    }

    fun maxAmplitude(): Int {
        val current = recorder ?: return 0
        if (!isRecording) return 0
        return try {
            current.maxAmplitude.coerceAtLeast(0)
        } catch (_: Exception) {
            0
        }
    }

    companion object {
        private const val SAMPLE_RATE_HZ = 44100
        private const val CHANNELS_MONO = 1
        private const val BITRATE_BPS = 128_000
    }
}

class AudioPlayer {
    private var mediaPlayer: MediaPlayer? = null

    var playingSegmentName: String? = null
        private set

    fun play(
        context: Context,
        recording: RecordingInfo,
        onFinished: () -> Unit
    ): Result<Unit> {
        stop()
        val player = MediaPlayer()
        return try {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            player.setDataSource(context, recording.uri)
            player.setOnCompletionListener {
                stop()
                onFinished()
            }
            player.setOnErrorListener { _, _, _ ->
                stop()
                onFinished()
                true
            }
            player.prepare()
            player.start()
            mediaPlayer = player
            playingSegmentName = recording.name
            Result.success(Unit)
        } catch (e: Exception) {
            try {
                player.reset()
                player.release()
            } catch (_: Exception) {
            }
            stop()
            Result.failure(e)
        }
    }

    fun stop() {
        val player = mediaPlayer
        mediaPlayer = null
        playingSegmentName = null
        if (player != null) {
            try {
                if (player.isPlaying) {
                    player.stop()
                }
            } catch (_: Exception) {
            }
            try {
                player.reset()
            } catch (_: Exception) {
            }
            try {
                player.release()
            } catch (_: Exception) {
            }
        }
    }

    fun isPlaying(): Boolean {
        return try {
            mediaPlayer?.isPlaying == true
        } catch (_: IllegalStateException) {
            false
        }
    }

    fun currentPositionMs(): Int {
        return try {
            mediaPlayer?.currentPosition ?: 0
        } catch (_: IllegalStateException) {
            0
        }
    }

    fun durationMs(): Int {
        return try {
            mediaPlayer?.duration ?: 0
        } catch (_: IllegalStateException) {
            0
        }
    }
}
