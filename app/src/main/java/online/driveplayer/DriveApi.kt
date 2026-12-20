package online.driveplayer

import android.app.Application
import online.driveplayer.lyrics.*
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.*
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.KeyStore
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class DriveApp : Application() {
    val api by lazy { DriveApi(this) }
    val prefs by lazy { getSharedPreferences("player", MODE_PRIVATE) }
    val library by lazy { Library(this) }
}

class ApiError(val code: Int, message: String) : IOException(message)

class DriveApi(private val app: DriveApp) {
    private val http = HttpClient(OkHttp) {
        followRedirects = false
        engine { config { readTimeout(90, TimeUnit.SECONDS) } }
    }
    val streamClient = OkHttpClient.Builder().readTimeout(60, TimeUnit.SECONDS).build()
    private val cache get() = File(app.filesDir, "catalog.json")
    val offline get() = File(app.filesDir, "tracks").apply { mkdirs() }
    fun file(id: String) = File(offline, id)

    suspend fun request(path: String, token: String = "", verb: HttpMethod = HttpMethod.Get,
                        vararg values: Pair<String, String>): String {
        val response = http.request("$API/$path") {
            method = verb
            if (token.isNotEmpty()) bearerAuth(token)
            if (values.isNotEmpty()) {
                contentType(ContentType.Application.Json)
                setBody(buildJsonObject { values.forEach { put(it.first, it.second) } }.toString())
            }
        }
        if (!response.status.isSuccess()) {
            val code = response.status.value
            throw ApiError(code, when (code) {
                400, 401, 403 -> if (token.isEmpty()) "Check your username and password." else "Please sign in again."
                409 -> "That name is already taken."
                else -> "The music server returned an error ($code). Try again."
            })
        }
        return response.bodyAsText()
    }

    suspend fun catalog(cached: Boolean) = withContext(Dispatchers.IO) {
        val data = if (cached) cache.readText() else request("files/recursive")
        val result = parseCatalog(data)
        if (result.tracks.isEmpty()) throw IOException("Empty library")
        if (!cached) {
            val temp = File(app.filesDir, "catalog.tmp")
            temp.writeText(data)
            if (!temp.renameTo(cache)) temp.delete()
        }
        result
    }

    suspend fun lyrics(song: Song): List<LyricLine> = withContext(Dispatchers.IO) {
        val wordsFile = File(app.cacheDir, "words-" + song.id)
        val precise = try {
            val raw = if (wordsFile.exists()) wordsFile.readText() else withTimeoutOrNull(5500) {
                val response = http.get("https://lyricsplus.binimum.org/v2/lyrics/get") {
                    parameter("title", song.title)
                    parameter("artist", song.artist)
                    if (song.album.isNotEmpty()) parameter("album", song.album)
                    if (song.duration > 0) parameter("duration", song.duration / 1000)
                }
                if (response.status.isSuccess()) response.bodyAsText() else null
            }
            raw?.let { LyricsPlus.decode(it, song.duration) }?.also { decoded ->
                if (decoded.isNotEmpty() && !wordsFile.exists()) wordsFile.writeText(raw)
            }.orEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            wordsFile.delete()
            emptyList()
        }
        if (precise.isNotEmpty()) return@withContext precise
        lineLyrics(song).map { LyricLine(it.ms.coerceAtLeast(0), it.text) }.withInstrumentalGaps()
    }

    private suspend fun lineLyrics(song: Song): List<Lyric> = withContext(Dispatchers.IO) {
        val file = File(app.cacheDir, "lyrics-" + song.id)
        val data = if (file.exists()) file.readText() else {
            val response = http.get("https://lrclib.net/api/search") {
                parameter("track_name", song.title)
                parameter("artist_name", song.artist)
                userAgent("Bliss Android/1.4.2 (https://www.driveplayer.online/)")
            }
            if (!response.status.isSuccess()) throw IOException()
            response.bodyAsText()
        }
        lyricsMatch(song, Json.parseToJsonElement(data).jsonArray).also {
            if (it.isNotEmpty() && !file.exists()) file.writeText(data)
        }
    }

    suspend fun download(song: Song, progress: (Float) -> Unit) = withContext(Dispatchers.IO) {
        val part = file(song.id + ".part")
        try {
            streamClient.newCall(Request.Builder().url(song.url).build()).execute().use { response ->
                val body = response.body ?: throw IOException()
                if (!response.isSuccessful || body.contentType()?.type == "text") throw IOException()
                val length = body.contentLength()
                val input = body.byteStream()
                part.outputStream().use { out ->
                    var count = 0L
                    var last = -1
                    val bytes = ByteArray(65536)
                    while (true) {
                        ensureActive()
                        val n = input.read(bytes)
                        if (n < 0) break
                        out.write(bytes, 0, n)
                        count += n
                        if (length > 0 && (count * 100 / length).toInt() != last) {
                            last = (count * 100 / length).toInt()
                            progress(last / 100f)
                        }
                    }
                    if (count == 0L || (length > 0 && count != length) ||
                        (song.format != "DSF" && song.size > 0 && count != song.size)) throw IOException()
                }
            }
            if (!part.renameTo(file(song.id))) throw IOException()
        } finally {
            part.delete()
        }
    }
}

// The password only exists for the sign-in request. Keep the server session in app-private storage.
class SessionVault(private val app: DriveApp) {
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return store.getKey("session", null) as? SecretKey ?: KeyGenerator.getInstance("AES", "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder("session", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }
    fun save(token: String, user: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val data = Base64.encodeToString(cipher.iv + cipher.doFinal(token.toByteArray()), Base64.NO_WRAP)
        app.prefs.edit().putString("session", data).putString("user", user).apply()
    }
    fun read(): String {
        val data = Base64.decode(app.prefs.getString("session", null) ?: return "", Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, data, 0, 12))
        return String(cipher.doFinal(data, 12, data.size - 12))
    }
    fun clear() = app.prefs.edit().remove("session").remove("user").apply()
}
