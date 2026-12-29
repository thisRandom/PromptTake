package app.prompttake

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ScriptSegment(
    val id: String,
    val name: String,
    val text: String
) {
    val firstSentence: String
        get() = ScriptParser.extractFirstSentence(text)
}

data class RecordingInfo(
    val name: String,
    val fileName: String,
    val uri: Uri,
    val durationMs: Long,
    val sizeBytes: Long
)

data class TeleprompterSettings(
    val fontSizeSp: Float = 36f,
    val scrollSpeedDpPerSec: Float = 45f
)

enum class BannerTone {
    INFO,
    SUCCESS,
    ERROR,
    LOADING
}

data class BannerMessage(
    val id: Long,
    val text: String,
    val tone: BannerTone = BannerTone.INFO
)

object ScriptParser {
    private val blankLineRegex = Regex("\\n[ \\t]*\\n+")
    private val forbiddenCharsRegex = Regex("[\\\\/:*?\"<>|\\r\\n\\t]+")
    private val whitespaceRegex = Regex("\\s+")
    private val multiUnderscoreRegex = Regex("_+")
    private val sentenceTerminators = charArrayOf('。', '！', '？', '.', '!', '?', '；', ';')
    private val compactDateFormatter: DateTimeFormatter = DateTimeFormatter.BASIC_ISO_DATE

    fun defaultSegmentName(index: Int): String =
        String.format(Locale.US, "S%02d", index + 1)

    fun nextAvailableSegmentName(segments: List<ScriptSegment>): String {
        val used = segments.map { it.name.lowercase(Locale.US) }.toSet()
        var idx = segments.size
        while (true) {
            val candidate = defaultSegmentName(idx)
            if (candidate.lowercase(Locale.US) !in used) {
                return candidate
            }
            idx++
        }
    }

    fun todayCompactDate(): String = LocalDate.now().format(compactDateFormatter)

    fun defaultProjectName(): String = "未命名项目"

    fun defaultZipBaseName(projectName: String): String {
        val base = sanitizeZipName(projectName).ifEmpty { "PromptTake" }
        return "$base-${todayCompactDate()}"
    }

    fun splitByBlankLines(rawText: String): List<ScriptSegment> {
        val normalized = rawText
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .trim()
        if (normalized.isEmpty()) return emptyList()

        val stamp = System.currentTimeMillis()
        return normalized
            .split(blankLineRegex)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapIndexed { index, block ->
                ScriptSegment(
                    id = "seg_${index + 1}_$stamp",
                    name = defaultSegmentName(index),
                    text = block
                )
            }
    }

    fun extractFirstSentence(text: String): String {
        val firstLine = text
            .lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() }
            ?: return ""

        val endIdx = firstLine.indexOfAny(sentenceTerminators)
        return if (endIdx >= 0) {
            firstLine.substring(0, endIdx + 1).trim()
        } else {
            firstLine
        }
    }

    fun sanitizeProjectName(input: String): String {
        val cleaned = input
            .replace("\r\n", " ")
            .replace('\r', ' ')
            .replace('\n', ' ')
            .replace('\t', ' ')
            .trim()
        return if (cleaned.length > 40) {
            cleaned.substring(0, 40).trim()
        } else {
            cleaned
        }
    }

    fun sanitizeSegmentName(input: String): String {
        var cleaned = input.trim()
        if (cleaned.endsWith(".m4a", ignoreCase = true)) {
            cleaned = cleaned.dropLast(4).trim()
        }
        cleaned = cleaned
            .replace(forbiddenCharsRegex, "_")
            .replace(whitespaceRegex, "_")
            .replace(multiUnderscoreRegex, "_")
            .trim('_', '.')
        if (cleaned.length > 48) {
            cleaned = cleaned.substring(0, 48).trim('_', '.')
        }
        return cleaned
    }

    fun sanitizeZipName(input: String): String {
        var cleaned = input.trim()
        if (cleaned.endsWith(".zip", ignoreCase = true)) {
            cleaned = cleaned.dropLast(4).trim()
        }
        cleaned = cleaned
            .replace(forbiddenCharsRegex, "_")
            .replace(whitespaceRegex, "_")
            .replace(multiUnderscoreRegex, "_")
            .trim('_', '.', ' ')
        if (cleaned.length > 64) {
            cleaned = cleaned.substring(0, 64).trim('_', '.', ' ')
        }
        return cleaned
    }

    fun formatDuration(durationMs: Long): String {
        val safeMs = durationMs.coerceAtLeast(0L)
        val totalSeconds = safeMs / 1000L
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

class AppStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadHasActiveProject(): Boolean {
        return if (prefs.contains(KEY_HAS_ACTIVE_PROJECT)) {
            prefs.getBoolean(KEY_HAS_ACTIVE_PROJECT, false)
        } else {
            loadSegments().isNotEmpty()
        }
    }

    fun saveHasActiveProject(active: Boolean) {
        prefs.edit().putBoolean(KEY_HAS_ACTIVE_PROJECT, active).apply()
    }

    fun loadProjectName(): String {
        return prefs.getString(KEY_PROJECT_NAME, "") ?: ""
    }

    fun saveProjectName(name: String) {
        prefs.edit().putString(KEY_PROJECT_NAME, name).apply()
    }

    fun loadRawScript(): String = prefs.getString(KEY_RAW_SCRIPT, "") ?: ""

    fun saveRawScript(raw: String) {
        prefs.edit().putString(KEY_RAW_SCRIPT, raw).apply()
    }

    fun loadSegments(): List<ScriptSegment> {
        val json = prefs.getString(KEY_SEGMENTS_JSON, null) ?: return emptyList()
        return try {
            val array = JSONArray(json)
            val result = ArrayList<ScriptSegment>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val id = obj.optString("id", "seg_$i")
                val name = obj.optString("name", ScriptParser.defaultSegmentName(i))
                val text = obj.optString("text", "")
                if (text.isNotBlank()) {
                    result.add(ScriptSegment(id = id, name = name, text = text))
                }
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveSegments(segments: List<ScriptSegment>) {
        val array = JSONArray()
        for (segment in segments) {
            val obj = JSONObject()
            obj.put("id", segment.id)
            obj.put("name", segment.name)
            obj.put("text", segment.text)
            array.put(obj)
        }
        prefs.edit().putString(KEY_SEGMENTS_JSON, array.toString()).apply()
    }

    fun clearProject() {
        prefs.edit()
            .putBoolean(KEY_HAS_ACTIVE_PROJECT, false)
            .remove(KEY_PROJECT_NAME)
            .remove(KEY_RAW_SCRIPT)
            .remove(KEY_SEGMENTS_JSON)
            .apply()
    }

    fun loadSettings(): TeleprompterSettings {
        val fontSize = prefs.getFloat(KEY_FONT_SIZE, 36f).coerceIn(24f, 64f)
        val speed = prefs.getFloat(KEY_SCROLL_SPEED, 45f).coerceIn(15f, 150f)
        return TeleprompterSettings(
            fontSizeSp = fontSize,
            scrollSpeedDpPerSec = speed
        )
    }

    fun saveSettings(settings: TeleprompterSettings) {
        prefs.edit()
            .putFloat(KEY_FONT_SIZE, settings.fontSizeSp.coerceIn(24f, 64f))
            .putFloat(KEY_SCROLL_SPEED, settings.scrollSpeedDpPerSec.coerceIn(15f, 150f))
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "prompttake_prefs"
        private const val KEY_HAS_ACTIVE_PROJECT = "has_active_project"
        private const val KEY_PROJECT_NAME = "project_name"
        private const val KEY_RAW_SCRIPT = "raw_script"
        private const val KEY_SEGMENTS_JSON = "segments_json"
        private const val KEY_FONT_SIZE = "font_size_sp"
        private const val KEY_SCROLL_SPEED = "scroll_speed_dp"
    }
}
