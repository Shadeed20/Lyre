package io.ymusic.ui.lyrics

import kmpcommon.WorkerThread
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okio.ByteString.Companion.encodeUtf8
import okio.FileSystem
import okio.Path
import projectcommon.json.boolOrNull
import projectcommon.json.longOrNull
import projectcommon.json.string
import projectcommon.json.stringOrNull

/** Lyrics already found, one small JSON file per song under [dir], so they show offline too. */
@WorkerThread
class LyricsStore(private val fileSystem: FileSystem, private val dir: Path) {

    fun read(key: String): Lyrics? {
        val file = fileOf(key)
        if (!fileSystem.exists(file)) return null
        val json = Json.parseToJsonElement(fileSystem.read(file) { readUtf8() }).jsonObject
        val synced = json.boolOrNull("synced") == true
        val text = json.string("text")
        return Lyrics(
            lines = (if (synced) Lrc.parse(text) else null) ?: Lrc.plain(text),
            synced = synced,
            source = LyricsSource.entries.firstOrNull { it.name == json.stringOrNull("source") } ?: LyricsSource.LrcLib,
            credit = json.stringOrNull("credit"),
            offsetMs = json.longOrNull("offsetMs") ?: 0L,
        )
    }

    fun write(key: String, lyrics: Lyrics) {
        val json = buildJsonObject {
            put("synced", lyrics.synced)
            put("source", lyrics.source.name)
            lyrics.credit?.let { put("credit", it) }
            put("offsetMs", lyrics.offsetMs)
            put("text", if (lyrics.synced) Lrc.format(lyrics.lines) else lyrics.lines.joinToString("\n") { it.text })
        }
        fileSystem.createDirectories(dir)
        // Moved into place whole: a write cut short must not leave half a file behind.
        val scratch = dir / "${nameOf(key)}.tmp"
        fileSystem.write(scratch) { writeUtf8(json.toString()) }
        fileSystem.atomicMove(scratch, fileOf(key))
    }

    private fun fileOf(key: String): Path = dir / "${nameOf(key)}.json"

    private fun nameOf(key: String): String = key.encodeUtf8().sha256().hex().take(32)
}
