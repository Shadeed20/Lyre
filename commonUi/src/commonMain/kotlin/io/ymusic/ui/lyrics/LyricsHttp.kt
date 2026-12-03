package io.ymusic.ui.lyrics

import kmpcommon.io.buffer
import kmphttp.HttpStatusException
import kmphttp.KmpHttpClient
import kmphttp.Request
import kmphttp.asyncSource
import kmphttp.json.JsonReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import okio.use

internal suspend fun KmpHttpClient.fetchObject(request: Request): JsonObject = fetchJson(request) { it.readObject() }

internal suspend fun KmpHttpClient.fetchArray(request: Request): JsonArray = fetchJson(request) { it.readArray() }

// Closing an okhttp response may drain the socket, a blocking read: stay on IO until it is closed.
private suspend fun <T> KmpHttpClient.fetchJson(request: Request, read: suspend (JsonReader) -> T): T =
    withContext(Dispatchers.IO) {
        execute(request).use { response ->
            if (!response.isSuccessful) throw HttpStatusException(response.code)
            read(JsonReader(response.body.asyncSource().buffer()))
        }
    }
