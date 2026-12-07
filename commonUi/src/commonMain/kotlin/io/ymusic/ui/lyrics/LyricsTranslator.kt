package io.ymusic.ui.lyrics

import kmpcommon.log.Logger
import kmphttp.KmpHttpClient
import kmphttp.MediaTypeX.toMediaType
import kmphttp.RequestBodyX.toRequestBody
import kmphttp.RequestBuilder
import kmphttp.toHttpUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okio.ByteString.Companion.encodeUtf8
import okio.FileSystem
import okio.Path
import projectcommon.error.runSuspendCatching

/**
 * A translation and a Latin-letter reading for each of a song's lines, by index into [Lyrics.lines]; null where a
 * line has none (a break, a line already in the target language, a line already in Latin letters).
 */
data class LyricsExtras(
    val sourceLanguage: String?,
    val translations: List<String?>,
    val romanized: List<String?>,
)

/**
 * Translates and romanizes lyrics with Google Translate's free web endpoint (no key), keeping each result in
 * one small JSON file under [dir] so a song is asked once. The endpoint is unofficial: when it fails, the caller
 * shows the lyrics alone.
 */
class LyricsTranslator(
    private val client: KmpHttpClient,
    private val fileSystem: FileSystem,
    private val dir: Path,
    logger: Logger? = null,
) {
    private val log = logger?.fork("lyrics-translate")

    /** [target] is a language tag such as "en" or "zh-CN". Throws when Google could not be asked. */
    suspend fun extras(key: String, lyrics: Lyrics, target: String, romanize: Boolean): LyricsExtras {
        val name = cacheName(key, lyrics, target)
        val cached = runSuspendCatching { withContext(Dispatchers.IO) { read(name, lyrics.lines.size) } }
            .onFailure { log?.log(Logger.Level.WARN, "stored translation unreadable", it) }
            .getOrNull()
        val extras = cached ?: fetch(lyrics, target).also { fresh ->
            runSuspendCatching { withContext(Dispatchers.IO) { write(name, fresh) } }
                .onFailure { log?.log(Logger.Level.WARN, "translation not stored", it) }
        }
        return if (romanize) extras else extras.copy(romanized = List(extras.romanized.size) { null })
    }

    private suspend fun fetch(lyrics: Lyrics, target: String): LyricsExtras {
        val lines = lyrics.lines.map { it.text.trim() }
        val wanted = lines.indices.filter { lines[it].isNotEmpty() }
        val translations = arrayOfNulls<String>(lines.size)
        val romanized = arrayOfNulls<String>(lines.size)
        val languages = mutableListOf<String>()
        for (chunk in chunks(wanted, lines)) {
            translate(chunk.map { lines[it] }, target).forEachIndexed { i, (text, language) ->
                translations[chunk[i]] = text
                language?.let { languages += it }
            }
        }
        val source = languages.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
        val sameLanguage = source != null && primary(source) == primary(target)
        // Lines in another script get a reading; Latin lines need none.
        val foreign = wanted.filter { hasNonLatinLetters(lines[it]) }
        for (chunk in chunks(foreign, lines)) {
            romanize(chunk.map { lines[it] }, source)?.forEachIndexed { i, reading -> romanized[chunk[i]] = reading }
        }
        return LyricsExtras(
            sourceLanguage = source,
            translations = lines.indices.map { i ->
                translations[i]?.takeUnless { sameLanguage || it.isBlank() || it.equals(lines[i], ignoreCase = true) }
            },
            romanized = lines.indices.map { i ->
                romanized[i]?.takeUnless { it.isBlank() || it.equals(lines[i], ignoreCase = true) }
            },
        )
    }

    /** One request per chunk, each line its own `q`, so the answers line up one to one. */
    private suspend fun translate(lines: List<String>, target: String): List<Pair<String?, String?>> {
        val body = lines.joinToString("&") { "q=" + formEncode(it) }
        val request = RequestBuilder()
            .url("$Endpoint/translate_a/t?client=gtx&sl=auto&tl=${formEncode(target)}&dt=t".toHttpUrl())
            .header("User-Agent", UserAgent)
            .post(body.toRequestBody(FormType.toMediaType()))
            .build()
        val answer = client.fetchArray(request)
        return lines.indices.map { i ->
            when (val item = answer.getOrNull(i)) {
                is JsonArray -> item.getOrNull(0).text() to item.getOrNull(1).text()
                is JsonPrimitive -> item.contentOrNull to null
                else -> null to null
            }
        }
    }

    /**
     * Readings come back as one text for the whole request, and some languages (Japanese) lose the line
     * breaks there, so the lines are joined around a bullet that survives. A count that does not match is dropped.
     */
    private suspend fun romanize(lines: List<String>, source: String?): List<String>? {
        val joined = lines.joinToString(Separator)
        val sl = source?.let(::formEncode) ?: "auto"
        val request = RequestBuilder()
            .url("$Endpoint/translate_a/single?client=gtx&sl=$sl&tl=en&dt=rm".toHttpUrl())
            .header("User-Agent", UserAgent)
            .post(("q=" + formEncode(joined)).toRequestBody(FormType.toMediaType()))
            .build()
        val answer = runSuspendCatching { client.fetchArray(request) }
            .onFailure { log?.log(Logger.Level.WARN, "romanization failed", it) }
            .getOrNull() ?: return null
        val reading = (answer.getOrNull(0) as? JsonArray)
            ?.mapNotNull { (it as? JsonArray)?.getOrNull(3).text() }
            ?.joinToString("") ?: return null
        val parts = reading.split('•').map { it.trim() }
        return parts.takeIf { it.size == lines.size }
    }

    private fun read(name: String, lineCount: Int): LyricsExtras? {
        val file = dir / "$name.json"
        if (!fileSystem.exists(file)) return null
        val json = Json.parseToJsonElement(fileSystem.read(file) { readUtf8() }).jsonObject
        val translations = json["translations"]?.jsonArray?.map { it.text() } ?: return null
        val romanized = json["romanized"]?.jsonArray?.map { it.text() } ?: return null
        if (translations.size != lineCount || romanized.size != lineCount) return null
        return LyricsExtras(json["source"].text(), translations, romanized)
    }

    private fun write(name: String, extras: LyricsExtras) {
        val json = buildJsonObject {
            extras.sourceLanguage?.let { put("source", it) }
            put("translations", buildJsonArray { extras.translations.forEach { add(it?.let(::JsonPrimitive) ?: JsonNull) } })
            put("romanized", buildJsonArray { extras.romanized.forEach { add(it?.let(::JsonPrimitive) ?: JsonNull) } })
        }
        fileSystem.createDirectories(dir)
        val scratch = dir / "$name.tmp"
        fileSystem.write(scratch) { writeUtf8(json.toString()) }
        fileSystem.atomicMove(scratch, dir / "$name.json")
    }

    /** Changes with the song, the target and the lyrics themselves, so a newly picked version is asked again. */
    private fun cacheName(key: String, lyrics: Lyrics, target: String): String {
        val text = lyrics.lines.joinToString("\n") { it.text }
        return "$key\n$target\n$text".encodeUtf8().sha256().hex().take(32)
    }

    private companion object {
        const val Endpoint = "https://translate.googleapis.com"
        const val UserAgent = "Mozilla/5.0"
        const val FormType = "application/x-www-form-urlencoded;charset=utf-8"
        const val Separator = "\n•\n"
    }
}

private fun JsonElement?.text(): String? = (this as? JsonPrimitive)?.takeUnless { it is JsonNull }?.contentOrNull

/** Line indices in groups that fit one request. */
private fun chunks(indices: List<Int>, lines: List<String>): List<List<Int>> {
    val result = mutableListOf<List<Int>>()
    var current = mutableListOf<Int>()
    var chars = 0
    for (i in indices) {
        val size = lines[i].length + 3
        if (current.isNotEmpty() && (chars + size > ChunkChars || current.size >= ChunkLines)) {
            result += current
            current = mutableListOf()
            chars = 0
        }
        current += i
        chars += size
    }
    if (current.isNotEmpty()) result += current
    return result
}

/** Under the endpoint's limit of about 5000 characters a request. */
private const val ChunkChars = 3000
private const val ChunkLines = 80

private fun primary(tag: String): String = tag.substringBefore('-').substringBefore('_').lowercase()

/** A letter outside Latin (and IPA): Bangla, Japanese, Cyrillic, Arabic and the like. */
internal fun hasNonLatinLetters(text: String): Boolean = text.any { it.isLetter() && it.code > 0x02AF }

/** Every byte but RFC 3986 unreserved, for a form body or a query value. */
private fun formEncode(value: String): String = buildString {
    for (byte in value.encodeToByteArray()) {
        val code = byte.toInt() and 0xFF
        val char = code.toChar()
        if (char in 'A'..'Z' || char in 'a'..'z' || char in '0'..'9' || char in "-._~") {
            append(char)
        } else {
            append('%')
            append(Hex[code shr 4])
            append(Hex[code and 0x0F])
        }
    }
}

private const val Hex = "0123456789ABCDEF"
