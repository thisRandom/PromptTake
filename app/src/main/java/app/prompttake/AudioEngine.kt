package app.prompttake

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import java.io.File
import java.io.IOException

/**
 * 录音存储层：全部保存在 App 内部私有目录 `filesDir/recordings/<项目目录>/` 下。
 * 不经过 MediaStore、无需存储权限，不会触发 (1) 去重或外部同名文件冲突。
 */
object AudioStorage {
    private const val ROOT_DIR_NAME = "recordings"
    private const val DEFAULT_FOLDER_NAME = "default"
    const val EXPORT_SUBFOLDER = "PromptTake"

    private fun projectDir(context: Context, projectFolderName: String): File {
        val clean = projectFolderName.trim().trim('/', '\\')
        val folder = if (clean.isEmpty()) DEFAULT_FOLDER_NAME else clean
        return File(File(context.filesDir, ROOT_DIR_NAME), folder)
    }

    fun listRecordings(
        context: Context,
        projectFolderName: String = ""
    ): Map<String, RecordingInfo> {
        val dir = projectDir(context, projectFolderName)
        if (!dir.exists() || !dir.isDirectory) return emptyMap()
        val files = dir.listFiles()?.sortedByDescending { it.lastModified() } ?: return emptyMap()
        val result = LinkedHashMap<String, RecordingInfo>()
        for (file in files) {
            if (!file.isFile || file.length() <= 0L) continue
            if (!file.name.endsWith(".m4a", ignoreCase = true)) continue
            val segName = file.name.dropLast(4)
            if (segName.isEmpty() || result.containsKey(segName)) continue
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

    fun saveRecording(
        context: Context,
        projectFolderName: String = "",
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
        return try {
            val dir = projectDir(context, projectFolderName)
            if (!dir.exists() && !dir.mkdirs()) {
                return Result.failure(IOException("无法创建项目录音目录"))
            }
            val target = File(dir, fileName)
            val staging = File(dir, ".$segmentName.tmp")
            try {
                tempFile.copyTo(staging, overwrite = true)
                if (!staging.renameTo(target)) {
                    tempFile.copyTo(target, overwrite = true)
                    staging.delete()
                }
            } catch (e: Exception) {
                staging.delete()
                throw e
            }
            Result.success(
                RecordingInfo(
                    name = segmentName,
                    fileName = fileName,
                    uri = Uri.fromFile(target),
                    durationMs = measuredDuration,
                    sizeBytes = target.length()
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun renameRecording(
        context: Context,
        projectFolderName: String = "",
        oldName: String,
        newName: String
    ): Result<Unit> {
        if (oldName == newName) return Result.success(Unit)
        return try {
            val dir = projectDir(context, projectFolderName)
            val oldFile = File(dir, "$oldName.m4a")
            if (!oldFile.exists()) return Result.success(Unit)
            val newFile = File(dir, "$newName.m4a")
            if (newFile.exists()) {
                newFile.delete()
            }
            if (!oldFile.renameTo(newFile)) {
                return Result.failure(IOException("重命名音频文件失败"))
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun deleteRecording(
        context: Context,
        projectFolderName: String = "",
        segmentName: String
    ): Result<Unit> {
        return try {
            val file = File(projectDir(context, projectFolderName), "$segmentName.m4a")
            if (file.exists()) {
                file.delete()
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * 删除项目关联的全部录音文件：
     * - 独立子目录项目：直接递归删除整个项目文件夹。
     * - 兼容空 folderName 项目：仅删除 segmentNames 对应的 .m4a 文件。
     */
    fun deleteProjectRecordings(
        context: Context,
        projectFolderName: String,
        segmentNames: List<String>
    ): Result<Int> {
        return try {
            val dir = projectDir(context, projectFolderName)
            if (!dir.exists() || !dir.isDirectory) return Result.success(0)
            if (projectFolderName.isNotBlank()) {
                val count = dir.listFiles()?.count { it.isFile } ?: 0
                dir.deleteRecursively()
                Result.success(count)
            } else {
                val targetSet = segmentNames.map { it.lowercase() }.toSet()
                var deleted = 0
                dir.listFiles()?.forEach { file ->
                    if (file.isFile && file.name.endsWith(".m4a", ignoreCase = true)) {
                        val segName = file.name.dropLast(4).lowercase()
                        if (segName in targetSet && file.delete()) {
                            deleted++
                        }
                    }
                }
                Result.success(deleted)
            }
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
