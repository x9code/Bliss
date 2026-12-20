package online.driveplayer

import androidx.compose.runtime.*
import io.ktor.http.HttpMethod
import io.ktor.http.encodeURLPathPart
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.*

class Library(private val app: DriveApp) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val vault = SessionVault(app)
    private val prefs = app.prefs
    private val api = app.api
    private val edits = Mutex()
    private var token = ""
    var user by mutableStateOf("")
        private set
    var catalog by mutableStateOf(Catalog())
        private set
    var loading by mutableStateOf(false)
    var connectionError by mutableStateOf(false)
    var favorites by mutableStateOf(setOf<String>())
    var recent by mutableStateOf(listOf<String>())
    var lists by mutableStateOf(listOf<Playlist>())
    var saved by mutableStateOf(setOf<String>())
    var transfers by mutableStateOf(mapOf<String, Float>())
    var timerEnd by mutableLongStateOf(0L)
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    private val jobs = mutableMapOf<String, Job>()
    private val prefix get() = if (user.isEmpty()) "guest." else "user.$user."
    private fun cached(name: String) = Json.parseToJsonElement(prefs.getString(prefix + name, null) ?: "[]").jsonArray
    private fun cache(name: String, data: JsonArray) = prefs.edit().putString(prefix + name, data.toString()).apply()
    private fun saveIds(name: String, ids: Iterable<String>) = cache(name, buildJsonArray { ids.forEach { add(it) } })
    private fun parseLists(data: JsonArray) = data.objects().map {
        Playlist(it.str("id"), it.str("name"), it["songs"]?.jsonArray?.ids().orEmpty())
    }
    private fun saveLists() = cache("lists", buildJsonArray {
        lists.forEach { list -> addJsonObject {
            put("id", list.id)
            put("name", list.name)
            putJsonArray("songs") { list.ids.forEach { id -> addJsonObject { put("id", id) } } }
        } }
    })

    init {
        scope.launch {
            token = withContext(Dispatchers.IO) { runCatching { vault.read() }.getOrDefault("") }
            if (token.isNotBlank()) user = prefs.getString("user", "").orEmpty()
            loadProfile()
            saved = withContext(Dispatchers.IO) {
                api.offline.listFiles().orEmpty().filter {
                    if (it.name.endsWith(".part")) { it.delete(); false } else it.length() > 0
                }.map { it.name }.toSet()
            }
            refresh(true)
        }
    }

    private fun loadProfile() {
        favorites = cached("stars").map { it.jsonPrimitive.content }.toSet()
        recent = cached("recent").map { it.jsonPrimitive.content }
        lists = parseLists(cached("lists"))
    }

    fun refresh(initial: Boolean = false) {
        if (loading) return
        loading = true
        connectionError = false
        scope.launch {
            if (initial) runCatching { api.catalog(true) }.onSuccess { catalog = it }
            try { catalog = api.catalog(false) }
            catch (e: Exception) { connectionError = true }
            finally { loading = false }
            sync()
        }
    }

    suspend fun signIn(name: String, password: String, register: Boolean) {
        val route = if (register) "register" else "login"
        val result = Json.parseToJsonElement(api.request("auth/$route", "", HttpMethod.Post,
            "username" to name.trim(), "password" to password)).jsonObject
        val session = result.str("token").also { require(it.isNotBlank()) }
        val profile = result.getValue("user").jsonObject.str("username")
        withContext(Dispatchers.IO) { vault.save(session, profile) }
        user = profile
        token = session
        loadProfile()
        sync()
    }

    fun signOut() {
        vault.clear()
        user = ""
        token = ""
        loadProfile()
    }

    private fun change(action: suspend (String) -> Unit) {
        val session = token
        scope.launch {
            edits.withLock {
                if (session != token) return@withLock
                try { action(session) }
                catch (e: Exception) {
                    if (token != session) return@withLock
                    if (e is ApiError && e.code in setOf(401, 403)) signOut()
                    messages.tryEmit((e as? ApiError)?.message ?: "Couldn't sync your library. Try again.")
                }
            }
        }
    }

    private fun sync() {
        if (token.isEmpty()) return
        change { session ->
            suspend fun fetch(path: String) = Json.parseToJsonElement(api.request(path, session)).jsonArray
            val (stars, playlists, history) = coroutineScope {
                listOf("favorites", "playlists", "recents").map { async { fetch(it) } }.awaitAll()
            }
            if (session != token) return@change
            favorites = stars.ids().toSet()
            lists = parseLists(playlists)
            recent = (history.ids() + recent).distinct().take(100)
            saveIds("stars", favorites)
            saveIds("recent", recent)
            saveLists()
        }
    }

    fun star(song: Song) = change { session ->
        val id = song.id
        val remove = id in favorites
        if (session.isNotEmpty()) api.request("favorites/$id", session, if (remove) HttpMethod.Delete else HttpMethod.Post)
        if (session == token) {
            favorites = if (remove) favorites - id else favorites + id
            saveIds("stars", favorites)
        }
    }

    fun create(name: String, song: Song?) = change { session ->
        val id = System.currentTimeMillis().toString()
        if (session.isNotEmpty()) api.request("playlists", session, HttpMethod.Post, "id" to id, "name" to name)
        if (session == token) {
            lists = listOf(Playlist(id, name, emptyList())) + lists
            saveLists()
            if (song != null) add(id, song)
        }
    }

    fun add(id: String, song: Song) = change { session ->
        val list = lists.firstOrNull { it.id == id } ?: return@change
        if (song.id in list.ids) return@change
        if (session.isNotEmpty()) api.request("playlists/${id.encodeURLPathPart()}/songs", session,
            HttpMethod.Post, "fileId" to song.id)
        if (session == token) {
            lists = lists.map { if (it.id == id) it.copy(ids = it.ids + song.id) else it }
            saveLists()
            messages.tryEmit("Added to ${list.name}")
        }
    }

    fun played(id: String) {
        recent = (listOf(id) + recent).distinct().take(100)
        saveIds("recent", recent)
        if (token.isNotEmpty()) change { api.request("playcounts/$id", it, HttpMethod.Post) }
    }

    fun offline(song: Song) {
        val id = song.id
        if (id in saved) {
            if (api.file(id).delete()) saved = saved - id
            return
        }
        jobs[id]?.let { it.cancel(); return }
        jobs[id] = scope.launch {
            transfers = transfers + (id to 0f)
            try {
                api.download(song) { amount ->
                    scope.launch { if (id in transfers) transfers = transfers + (id to amount) }
                }
                saved = saved + id
                messages.tryEmit("Saved for offline listening")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                messages.tryEmit("Download failed. Check your connection and storage.")
            } finally {
                transfers = transfers - id
                jobs.remove(id)
            }
        }
    }
}
