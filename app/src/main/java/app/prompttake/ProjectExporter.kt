package app.prompttake

import android.app.Activity
import android.content.ClipData
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ExportResult(
    val fileName: String,
    val displayPath: String,
    val shareUri: Uri,
    val includedAudioCount: Int,
    val totalSegmentCount: Int
)

object ProjectExporter {
    const val MIME_TYPE_ZIP = "application/zip"
    private const val TRANSCRIPT_FILE_NAME = "全文稿件.txt"
    private val DOWNLOAD_FALLBACK_DIR: String =
        "${Environment.DIRECTORY_DOWNLOADS}/${AudioStorage.SUBFOLDER}/"
    private val DOWNLOAD_FALLBACK_DIR_NO_SLASH: String =
        "${Environment.DIRECTORY_DOWNLOADS}/${AudioStorage.SUBFOLDER}"
    private val dateTimeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.US)

    fun exportProjectZip(
        context: Context,
        projectName: String,
        zipBaseName: String,
        segments: List<ScriptSegment>,
        recordings: Map<String, RecordingInfo>
    ): Result<ExportResult> {
        val sanitizedBase = ScriptParser.sanitizeZipName(zipBaseName)
        if (sanitizedBase.isEmpty()) {
            return Result.failure(IllegalArgumentException("压缩包名称无效"))
        }
        val fileName = "$sanitizedBase.zip"
        val transcriptText = buildTranscriptText(
            projectName = projectName.ifBlank { ScriptParser.defaultProjectName() },
            segments = segments,
            recordings = recordings
        )

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            exportZipMediaStore(
                context = context,
                fileName = fileName,
                transcriptText = transcriptText,
                segments = segments,
                recordings = recordings
            )
        } else {
            exportZipLegacy(
                context = context,
                fileName = fileName,
                transcriptText = transcriptText,
                segments = segments,
                recordings = recordings
            )
        }
    }

    fun launchShareIntent(context: Context, result: ExportResult): Result<Unit> {
        return try {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = MIME_TYPE_ZIP
                putExtra(Intent.EXTRA_STREAM, result.shareUri)
                putExtra(Intent.EXTRA_SUBJECT, result.fileName)
                clipData = ClipData.newRawUri(result.fileName, result.shareUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(sendIntent, "分享分镜压缩包")
            if (context !is Activity) {
                chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun buildTranscriptText(
        projectName: String,
        segments: List<ScriptSegment>,
        recordings: Map<String, RecordingInfo>
    ): String {
        val recordedCount = segments.count { recordings.containsKey(it.name) }
        val unrecordedCount = segments.size - recordedCount
        val now = LocalDateTime.now().format(dateTimeFormatter)

        return buildString {
            appendLine("项目名称：$projectName")
            appendLine("导出时间：$now")
            appendLine("分镜总数：${segments.size}（已录 $recordedCount 镜，未录 $unrecordedCount 镜）")
            appendLine()
            appendLine("========================================")
            appendLine()
            segments.forEachIndexed { index, segment ->
                val rec = recordings[segment.name]
                val statusTag = if (rec != null) {
                    "已录 ${ScriptParser.formatDuration(rec.durationMs)} · ${rec.fileName}"
                } else {
                    "【未录】"
                }
                appendLine(String.format(Locale.US, "[%02d] %s（%s）", index + 1, segment.name, statusTag))
                appendLine(segment.text.trim())
                if (index < segments.lastIndex) {
                    appendLine()
                    appendLine("----------------------------------------")
                    appendLine()
                }
            }
        }
    }

    private fun writeZipEntries(
        context: Context,
        outputStream: OutputStream,
        transcriptText: String,
        segments: List<ScriptSegment>,
        recordings: Map<String, RecordingInfo>
    ): Int {
        var includedAudioCount = 0
        ZipOutputStream(BufferedOutputStream(outputStream)).use { zipOut ->
            val txtBytes = transcriptText.toByteArray(StandardCharsets.UTF_8)
            zipOut.putNextEntry(ZipEntry(TRANSCRIPT_FILE_NAME))
            zipOut.write(txtBytes)
            zipOut.closeEntry()

            val usedEntryNames = HashSet<String>()
            usedEntryNames.add(TRANSCRIPT_FILE_NAME.lowercase(Locale.US))

            for (segment in segments) {
                val recording = recordings[segment.name] ?: continue
                val entryName = "${segment.name}.m4a"
                if (!usedEntryNames.add(entryName.lowercase(Locale.US))) continue

                openRecordingInputStream(context, recording.uri).use { input ->
                    zipOut.putNextEntry(ZipEntry(entryName))
                    input.copyTo(zipOut)
                    zipOut.closeEntry()
                }
                includedAudioCount++
            }
            zipOut.flush()
        }
        return includedAudioCount
    }

    private fun openRecordingInputStream(context: Context, uri: Uri): InputStream {
        if (uri.scheme.equals("file", ignoreCase = true)) {
            val path = uri.path ?: throw IOException("无法解析音频文件路径")
            return FileInputStream(File(path))
        }
        return context.contentResolver.openInputStream(uri)
            ?: throw IOException("无法读取音频文件：$uri")
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun exportZipMediaStore(
        context: Context,
        fileName: String,
        transcriptText: String,
        segments: List<ScriptSegment>,
        recordings: Map<String, RecordingInfo>
    ): Result<ExportResult> {
        // First try Music/Teleprompter/ via MediaStore.Files as requested.
        // On Android 11+ (API 30+), Scoped Storage may reject non-audio MIME types in Music/;
        // when that happens, fall back seamlessly to shared Download/Teleprompter/ via MediaStore.Downloads.
        val preferredCollection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val preferredAttempt = writeZipToMediaStoreCollection(
            context = context,
            collection = preferredCollection,
            relativeDir = AudioStorage.RELATIVE_DIR,
            relativeDirNoSlash = AudioStorage.RELATIVE_DIR_NO_SLASH,
            fileName = fileName,
            transcriptText = transcriptText,
            segments = segments,
            recordings = recordings
        )
        if (preferredAttempt.isSuccess) {
            return preferredAttempt
        }

        val fallbackCollection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        return writeZipToMediaStoreCollection(
            context = context,
            collection = fallbackCollection,
            relativeDir = DOWNLOAD_FALLBACK_DIR,
            relativeDirNoSlash = DOWNLOAD_FALLBACK_DIR_NO_SLASH,
            fileName = fileName,
            transcriptText = transcriptText,
            segments = segments,
            recordings = recordings
        )
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun writeZipToMediaStoreCollection(
        context: Context,
        collection: Uri,
        relativeDir: String,
        relativeDirNoSlash: String,
        fileName: String,
        transcriptText: String,
        segments: List<ScriptSegment>,
        recordings: Map<String, RecordingInfo>
    ): Result<ExportResult> {
        val resolver = context.contentResolver

        // Delete previous zip with same name if owned by our app
        try {
            val projection = arrayOf(MediaStore.MediaColumns._ID)
            val selection =
                "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND " +
                    "(${MediaStore.MediaColumns.RELATIVE_PATH} = ? OR ${MediaStore.MediaColumns.RELATIVE_PATH} = ?)"
            val args = arrayOf(fileName, relativeDir, relativeDirNoSlash)
            resolver.query(collection, projection, selection, args, null)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                while (cursor.moveToNext()) {
                    val existingUri = ContentUris.withAppendedId(collection, cursor.getLong(idCol))
                    try {
                        resolver.delete(existingUri, null, null)
                    } catch (_: SecurityException) {
                        // External file with same name; MediaStore will auto-deduplicate display name
                    }
                }
            }
        } catch (_: Exception) {
        }

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, MIME_TYPE_ZIP)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativeDir)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }

        val insertedUri = try {
            resolver.insert(collection, values)
        } catch (e: Exception) {
            return Result.failure(e)
        } ?: return Result.failure(IOException("无法在 $relativeDir 创建压缩包"))

        return try {
            val includedCount = resolver.openOutputStream(insertedUri, "w")?.use { out ->
                writeZipEntries(
                    context = context,
                    outputStream = out,
                    transcriptText = transcriptText,
                    segments = segments,
                    recordings = recordings
                )
            } ?: throw IOException("无法打开压缩包输出流")

            val doneValues = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            resolver.update(insertedUri, doneValues, null, null)

            Result.success(
                ExportResult(
                    fileName = fileName,
                    displayPath = "$relativeDir$fileName",
                    shareUri = insertedUri,
                    includedAudioCount = includedCount,
                    totalSegmentCount = segments.size
                )
            )
        } catch (e: Exception) {
            try {
                resolver.delete(insertedUri, null, null)
            } catch (_: Exception) {
            }
            Result.failure(e)
        }
    }

    private fun exportZipLegacy(
        context: Context,
        fileName: String,
        transcriptText: String,
        segments: List<ScriptSegment>,
        recordings: Map<String, RecordingInfo>
    ): Result<ExportResult> {
        val dir = AudioStorage.legacyMusicDir()
        if (!dir.exists() && !dir.mkdirs()) {
            return Result.failure(IOException("无法创建目录 ${dir.absolutePath}"))
        }
        val targetFile = File(dir, fileName)
        return try {
            val includedCount = FileOutputStream(targetFile).use { fos ->
                writeZipEntries(
                    context = context,
                    outputStream = fos,
                    transcriptText = transcriptText,
                    segments = segments,
                    recordings = recordings
                )
            }
            MediaScannerConnection.scanFile(
                context,
                arrayOf(targetFile.absolutePath),
                arrayOf(MIME_TYPE_ZIP),
                null
            )
            val shareUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                targetFile
            )
            Result.success(
                ExportResult(
                    fileName = fileName,
                    displayPath = "${AudioStorage.RELATIVE_DIR}$fileName",
                    shareUri = shareUri,
                    includedAudioCount = includedCount,
                    totalSegmentCount = segments.size
                )
            )
        } catch (e: Exception) {
            targetFile.delete()
            Result.failure(e)
        }
    }
}
