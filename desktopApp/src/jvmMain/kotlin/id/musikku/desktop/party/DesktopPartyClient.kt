package id.musikku.desktop.party

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.header
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.Closeable
import java.io.IOException
import java.net.InetAddress
import java.net.URI
import java.net.UnknownHostException
import java.security.MessageDigest
import okhttp3.Dns
import java.util.concurrent.TimeUnit
import kotlin.random.Random

enum class PartyConnection {
    OFFLINE,
    CONNECTING,
    LIVE,
}

data class DesktopPartyState(
    val code: String? = null,
    val you: PartyMember? = null,
    val members: List<PartyMember> = emptyList(),
    val maxMembers: Int = 5,
    val hostOnlyControl: Boolean = false,
    val playback: PartyPlayback = PartyPlayback(),
    val queue: PartyQueue = PartyQueue(),
    val connection: PartyConnection = PartyConnection.OFFLINE,
    val clockSynced: Boolean = false,
    val roundTripMs: Long = 0L,
    val error: String? = null,
) {
    val inParty: Boolean get() = code != null
    val isFull: Boolean get() = members.size >= maxMembers
    val controlsLocked: Boolean get() = inParty && hostOnlyControl && you?.isHost != true
}

class PartyException(
    val code: String,
    message: String,
    val statusCode: Int? = null,
) : Exception(message)

/**
 * Windows/JVM client for the same anonymous party protocol used by MusikKu
 * Android. It deliberately does not depend on Android, Google login, or the
 * player's stream resolver. Each device resolves its own audio source.
 */
class DesktopPartyClient(
    private val store: DesktopPartyStore = DesktopPartyStore(),
    defaultServerUrl: String = DEFAULT_SERVER_URL,
    private val http: HttpClient = newHttpClient(),
    private val clock: ServerClock = ServerClock(),
) : Closeable {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val preferences = store.load()
    private val defaultServer = PartyServerUrl.normalize(defaultServerUrl)
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val _state = MutableStateFlow(DesktopPartyState())
    val state: StateFlow<DesktopPartyState> = _state.asStateFlow()

    @Volatile
    private var membershipToken: String? = null

    @Volatile
    private var activeServer: String? = null

    @Volatile
    private var socket: DefaultClientWebSocketSession? = null

    private var socketJob: Job? = null
    private val outgoingMutex = kotlinx.coroutines.sync.Mutex()
    private val pendingFrames = ArrayDeque<JsonObject>()

    val nickname: String get() = currentPreferences.nickname
    val customServerUrl: String get() = currentPreferences.customServerUrl
    val deviceId: String get() = currentPreferences.deviceId

    fun setNickname(value: String) {
        val next = currentPreferences.copy(nickname = value.trim().take(DesktopPartyStore.MAX_NICKNAME_LENGTH))
        store.save(next)
        // Keep the in-memory snapshot in sync with the persisted preference.
        currentPreferences = next
    }

    private var currentPreferences: DesktopPartyPreferences = preferences

    fun setCustomServerUrl(value: String): String {
        val normalized = if (value.isBlank()) "" else PartyServerUrl.normalize(value)
        val next = currentPreferences.copy(customServerUrl = normalized)
        store.save(next)
        currentPreferences = next
        return normalized
    }

    fun effectiveServerUrl(): String =
        currentPreferences.customServerUrl.ifBlank { defaultServer }

    suspend fun createParty(
        maxMembers: Int = 5,
        autoplayEnabled: Boolean = false,
    ): String {
        require(maxMembers in 2..5) { "Jumlah anggota party harus berada di antara 2 dan 5." }
        ensureIdle()
        val base = effectiveServerUrl()
        val identity = identity()
        val body = PartyJsonCodec.joinBody(
            userId = identity.first,
            deviceId = currentPreferences.deviceId,
            displayName = identity.second,
            maxMembers = maxMembers,
            autoplayEnabled = autoplayEnabled,
        )
        val payload = requestJson(
            method = HttpMethod.Post,
            url = "${base}/api/parties",
            body = body,
        )
        val membership = runCatching { PartyJsonCodec.membership(payload) }
            .getOrElse { throw PartyException("invalid_response", "Respons server party tidak valid.") }
        adoptMembership(base, membership)
        return membership.code
    }

    suspend fun joinParty(rawCode: String, serverUrlOverride: String? = null): String {
        ensureIdle()
        val code = normalizePartyCode(rawCode)
        // A scanned invite may target a custom server. Use that validated base for
        // this membership only; never silently overwrite the user's saved setting.
        val base = serverUrlOverride?.let(PartyServerUrl::normalize) ?: effectiveServerUrl()
        val identity = identity()
        val payload = requestJson(
            method = HttpMethod.Post,
            url = "${base}/api/parties/$code/join",
            body = PartyJsonCodec.joinBody(
                userId = identity.first,
                deviceId = currentPreferences.deviceId,
                displayName = identity.second,
            ),
        )
        val membership = runCatching { PartyJsonCodec.membership(payload) }
            .getOrElse { throw PartyException("invalid_response", "Respons server party tidak valid.") }
        adoptMembership(base, membership)
        return membership.code
    }

    suspend fun previewParty(rawCode: String): PartyPreview {
        val code = normalizePartyCode(rawCode)
        val payload = requestJson(
            method = HttpMethod.Get,
            url = "${effectiveServerUrl()}/api/parties/$code/preview",
        )
        return PartyJsonCodec.preview(payload)
    }

    suspend fun leaveParty() {
        val code = _state.value.code
        val heldToken = membershipToken
        val base = activeServer
        membershipToken = null
        activeServer = null
        pendingFrames.clear()
        val previousSocket = socket
        socket = null
        socketJob?.cancel()
        socketJob = null
        clock.reset()
        _state.value = DesktopPartyState()
        runCatching { previousSocket?.close() }

        if (!code.isNullOrBlank() && !heldToken.isNullOrBlank() && !base.isNullOrBlank()) {
            runCatching {
                requestJson(
                    method = HttpMethod.Post,
                    url = "${base}/api/parties/$code/leave",
                    token = heldToken,
                )
            }
        }
    }

    suspend fun shutdown() {
        runCatching { leaveParty() }
        close()
    }

    fun play(positionMs: Long? = null) = control("play") {
        positionMs?.let { put("positionMs", JsonPrimitive(it.coerceAtLeast(0L))) }
    }

    fun pause(positionMs: Long? = null) = control("pause") {
        positionMs?.let { put("positionMs", JsonPrimitive(it.coerceAtLeast(0L))) }
    }

    fun seek(positionMs: Long) = control("seek") {
        put("positionMs", JsonPrimitive(positionMs.coerceAtLeast(0L)))
    }

    fun next() = control("next")
    fun previous() = control("previous")

    fun setTrack(track: PartyTrack, positionMs: Long = 0L, isPlaying: Boolean = true) =
        control("setTrack") {
            put("track", PartyJsonCodec.trackJson(track))
            put("positionMs", JsonPrimitive(positionMs.coerceAtLeast(0L)))
            put("isPlaying", JsonPrimitive(isPlaying))
        }

    fun setQueue(tracks: List<PartyTrack>, index: Int) = control("setQueue") {
        put("queue", PartyJsonCodec.tracksJson(tracks))
        put("queueIndex", JsonPrimitive(index))
    }

    fun queueAdd(tracks: List<PartyTrack>, playNext: Boolean = false) = control("queueAdd") {
        put("tracks", PartyJsonCodec.tracksJson(tracks))
        put("playNext", JsonPrimitive(playNext))
    }

    fun queueRemove(videoId: String) = control("queueRemove") {
        put("videoId", JsonPrimitive(videoId))
    }

    fun queueClear() = control("queueClear")

    fun queueMove(fromIndex: Int, toIndex: Int, videoId: String? = null) = control("queueMove") {
        put("fromIndex", JsonPrimitive(fromIndex))
        put("toIndex", JsonPrimitive(toIndex))
        videoId?.let { put("videoId", JsonPrimitive(it)) }
    }

    fun setMaxMembers(value: Int) = control("setMaxMembers") {
        put("maxMembers", JsonPrimitive(value))
    }

    fun kick(memberId: String) = control("kick") {
        put("memberId", JsonPrimitive(memberId))
    }

    fun setAutoplay(enabled: Boolean) = control("setAutoplay") {
        put("enabled", JsonPrimitive(enabled))
    }

    fun setHostOnlyControl(enabled: Boolean) = control("setHostOnlyControl") {
        put("enabled", JsonPrimitive(enabled))
    }

    fun partyPositionMs(): Long? {
        val playback = _state.value.playback
        val track = playback.track ?: return null
        if (!playback.isPlaying) return playback.positionMs
        val serverNow = clock.serverNowMs() ?: return playback.effectivePositionMs
        val elapsed = (serverNow - playback.anchorMs).coerceAtLeast(0L)
        val position = if (Long.MAX_VALUE - playback.positionMs < elapsed) {
            Long.MAX_VALUE
        } else {
            playback.positionMs + elapsed
        }
        return track.durationMs?.takeIf { it > 0L }?.let(position::coerceAtMost) ?: position
    }

    fun msUntilStart(): Long {
        val playback = _state.value.playback
        if (!playback.isPlaying) return 0L
        val serverNow = clock.serverNowMs() ?: return 0L
        return (playback.anchorMs - serverNow).coerceAtLeast(0L)
    }

    private fun ensureIdle() {
        check(!_state.value.inParty) { "Keluar dari party saat ini sebelum membuat atau bergabung ke room lain." }
    }

    private fun identity(): Pair<String, String> {
        val id = currentPreferences.deviceId
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("anonymous:$id".toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
        val name = currentPreferences.nickname.trim().ifBlank { "Listener" }
        return digest.take(32) to name
    }

    private fun adoptMembership(base: String, membership: PartyMembership) {
        pendingFrames.clear()
        membershipToken = membership.token
        activeServer = base
        clock.reset()
        _state.value = DesktopPartyState(
            code = membership.code,
            you = membership.you,
            members = membership.party.members,
            maxMembers = membership.party.maxMembers,
            hostOnlyControl = membership.party.hostOnlyControl,
            playback = membership.party.playback,
            queue = membership.party.queue,
            connection = PartyConnection.CONNECTING,
        )
        startSocketLoop()
    }

    private fun startSocketLoop() {
        socketJob?.cancel()
        socketJob = scope.launch { runSocketLoop() }
    }

    private suspend fun runSocketLoop() {
        var backoffMs = 1_000L
        while (scope.coroutineContext.isActive) {
            val code = _state.value.code ?: return
            val token = membershipToken ?: return
            val base = activeServer ?: return
            try {
                _state.update { it.copy(connection = PartyConnection.CONNECTING) }
                val wsBase = base.replaceFirst("https://", "wss://").replaceFirst("http://", "ws://")
                http.webSocket(
                    urlString = "$wsBase/ws/parties/$code",
                    request = { header(HttpHeaders.Authorization, "Bearer $token") },
                ) {
                    val connectedSocket = this
                    socket = connectedSocket
                    flushPendingFrames()
                    backoffMs = 1_000L
                    _state.update { it.copy(connection = PartyConnection.LIVE, error = null) }
                    coroutineScope {
                        val pingJob = launch { pingLoop() }
                        val reportJob = launch { reportLoop() }
                        try {
                            for (frame in incoming) {
                                if (frame is Frame.Text) receiveFrame(frame.readText())
                            }
                        } finally {
                            pingJob.cancel()
                            reportJob.cancel()
                            if (socket === connectedSocket) socket = null
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // The reconnect state is shown to the user; credentials and full URLs
                // are intentionally not included in logs or UI errors.
            } finally {
                socket = null
            }

            if (!scope.coroutineContext.isActive || _state.value.code == null) return
            clock.reset()
            _state.update {
                it.copy(
                    connection = PartyConnection.CONNECTING,
                    clockSynced = false,
                    roundTripMs = 0L,
                )
            }
            delay(backoffMs / 2L + Random.nextLong(backoffMs + 1L))
            backoffMs = (backoffMs * 2L).coerceAtMost(30_000L)
        }
    }

    private suspend fun DefaultClientWebSocketSession.pingLoop() {
        repeat(4) {
            sendPing()
            delay(300L)
        }
        while (scope.coroutineContext.isActive) {
            delay(PING_INTERVAL_MS)
            sendPing()
        }
    }

    private suspend fun DefaultClientWebSocketSession.sendPing() {
        val sentAt = clock.nowMs()
        val frame = buildJsonObject {
            put("type", JsonPrimitive("ping"))
            put("clientMs", JsonPrimitive(sentAt))
        }
        runCatching { send(Frame.Text(frame.toString())) }
    }

    private suspend fun DefaultClientWebSocketSession.reportLoop() {
        while (scope.coroutineContext.isActive) {
            delay(REPORT_INTERVAL_MS)
            val position = partyPositionMs() ?: continue
            val frame = buildJsonObject {
                put("type", JsonPrimitive("report"))
                put("positionMs", JsonPrimitive(position))
                put("isPlaying", JsonPrimitive(_state.value.playback.isPlaying))
            }
            runCatching { send(Frame.Text(frame.toString())) }
        }
    }

    private fun receiveFrame(raw: String) {
        val frame = runCatching { PartyJsonCodec.parseObject(raw) }.getOrNull() ?: return
        when (frame["type"]?.jsonPrimitive?.contentOrNull) {
            "welcome" -> {
                val party = frame["party"]?.takeUnless { it == JsonNull }?.let {
                    runCatching { PartyJsonCodec.partySnapshot(it.jsonObject) }.getOrNull()
                } ?: return
                val you = frame["you"]?.takeUnless { it == JsonNull }?.let {
                    runCatching { PartyJsonCodec.partyMember(it.jsonObject) }.getOrNull()
                }
                _state.update { current ->
                    current.copy(
                        code = party.code.ifBlank { current.code },
                        you = you ?: current.you,
                        members = party.members,
                        maxMembers = party.maxMembers,
                        hostOnlyControl = party.hostOnlyControl,
                        playback = party.playback,
                        queue = party.queue,
                        connection = PartyConnection.LIVE,
                        error = null,
                    )
                }
            }

            "pong" -> {
                val sentAt = frame["clientMs"]?.jsonPrimitive?.longOrNull ?: return
                val serverMs = frame["serverMs"]?.jsonPrimitive?.longOrNull ?: return
                clock.record(sentAt, serverMs, clock.nowMs())
                _state.update {
                    it.copy(clockSynced = clock.synced, roundTripMs = clock.roundTripMs)
                }
            }

            "state" -> {
                val playback = frame["playback"]?.let {
                    runCatching { PartyJsonCodec.partyPlayback(it.jsonObject) }.getOrNull()
                } ?: return
                var queueOutOfDate = false
                _state.update { current ->
                    if (playback.seq < current.playback.seq) {
                        current
                    } else {
                        queueOutOfDate = playback.queueSeq != current.queue.seq
                        current.copy(playback = playback)
                    }
                }
                if (queueOutOfDate) sendJson(buildJsonObject { put("type", JsonPrimitive("syncQueue")) })
            }

            "queue" -> {
                val queue = frame["queue"]?.let {
                    runCatching { PartyJsonCodec.partyQueue(it.jsonObject) }.getOrNull()
                } ?: return
                _state.update { current ->
                    if (queue.seq < current.queue.seq) current else current.copy(queue = queue)
                }
            }

            "members" -> {
                val members = frame["members"]?.let { element ->
                    runCatching {
                        element.jsonArray.mapNotNull { PartyJsonCodec.partyMember(it.jsonObject) }
                    }.getOrNull()
                } ?: return
                val maxMembers = frame["maxMembers"]?.jsonPrimitive?.intOrNull ?: _state.value.maxMembers
                val hostOnly = frame["hostOnlyControl"]?.jsonPrimitive?.booleanOrNull
                    ?: _state.value.hostOnlyControl
                _state.update { current ->
                    current.copy(
                        members = members,
                        maxMembers = maxMembers,
                        hostOnlyControl = hostOnly,
                        you = current.you?.let { mine ->
                            members.firstOrNull { it.memberId == mine.memberId } ?: mine
                        },
                    )
                }
            }

            "error" -> {
                val reason = frame["error"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val message = frame["message"]?.jsonPrimitive?.contentOrNull
                    ?: "Server party menolak permintaan."
                _state.update { it.copy(error = message) }
                if (reason == "bad_token" || reason == "no_such_party") {
                    scope.launch { leaveParty() }
                }
            }

            "bye" -> scope.launch { leaveParty() }
        }
    }

    private fun control(
        action: String,
        fields: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit = {},
    ) {
        val frame = buildJsonObject {
            put("type", JsonPrimitive("control"))
            put("action", JsonPrimitive(action))
            fields()
        }
        sendJson(frame)
    }

    private fun sendJson(frame: JsonObject) {
        scope.launch {
            outgoingMutex.withLock {
                val connectedSocket = socket
                if (connectedSocket == null) {
                    queuePendingFrame(frame)
                } else {
                    runCatching { connectedSocket.send(Frame.Text(frame.toString())) }
                        .onFailure { queuePendingFrame(frame) }
                }
            }
        }
    }

    private fun queuePendingFrame(frame: JsonObject) {
        // The room is small and controls are compact. Bound the buffer so an
        // offline desktop cannot accumulate unlimited commands while reconnecting.
        if (pendingFrames.size >= MAX_PENDING_CONTROL_FRAMES) pendingFrames.removeFirst()
        pendingFrames.addLast(frame)
    }

    private suspend fun flushPendingFrames() {
        outgoingMutex.withLock {
            val connectedSocket = socket ?: return
            while (pendingFrames.isNotEmpty()) {
                val frame = pendingFrames.removeFirst()
                try {
                    connectedSocket.send(Frame.Text(frame.toString()))
                } catch (failure: Exception) {
                    pendingFrames.addFirst(frame)
                    throw failure
                }
            }
        }
    }

    private suspend fun requestJson(
        method: HttpMethod,
        url: String,
        body: String? = null,
        token: String? = null,
    ): JsonObject {
        val response = withTimeout(HTTP_TIMEOUT_MS) {
            when (method) {
                HttpMethod.Get -> http.get(url) {
                    token?.let { header(HttpHeaders.Authorization, "Bearer $it") }
                }
                HttpMethod.Post -> http.post(url) {
                    contentType(ContentType.Application.Json)
                    token?.let { header(HttpHeaders.Authorization, "Bearer $it") }
                    if (body != null) setBody(body)
                }
                else -> error("Metode HTTP tidak didukung.")
            }
        }
        val raw = runCatching { response.bodyAsText() }.getOrDefault("")
        if (!response.status.isSuccess()) {
            val (code, message) = PartyJsonCodec.serverError(raw, "Server party menjawab HTTP ${response.status.value}.")
            throw PartyException(code, message, response.status.value)
        }
        return runCatching { PartyJsonCodec.parseObject(raw) }
            .getOrElse { throw PartyException("invalid_response", "Respons server party bukan JSON yang valid.", response.status.value) }
    }

    override fun close() {
        socketJob?.cancel()
        socketJob = null
        socket = null
        scope.cancel()
        http.close()
        clock.reset()
        membershipToken = null
        activeServer = null
        _state.value = DesktopPartyState()
    }

    companion object {
        const val DEFAULT_SERVER_URL = "https://bitchord-listen-together.onrender.com"
        private const val HTTP_TIMEOUT_MS = 15_000L
        private const val PING_INTERVAL_MS = 15_000L
        private const val REPORT_INTERVAL_MS = 10_000L
        private const val MAX_PENDING_CONTROL_FRAMES = 64

        private fun newHttpClient(): HttpClient = HttpClient(OkHttp) {
            expectSuccess = false
            install(WebSockets)
            engine {
                config {
                    connectTimeout(15, TimeUnit.SECONDS)
                    readTimeout(0, TimeUnit.MILLISECONDS)
                    pingInterval(20, TimeUnit.SECONDS)
                    followRedirects(false)
                    followSslRedirects(false)
                    retryOnConnectionFailure(true)
                    // Resolve once, validate every returned address, then hand
                    // those exact addresses to OkHttp to prevent DNS rebinding.
                    dns { hostname ->
                        val addresses = Dns.SYSTEM.lookup(hostname)
                        if (!PartyServerUrl.isAllowedServerResolution(
                                hostname,
                                addresses,
                                allowLocal = PartyServerUrl.isLocalDevelopmentHost(hostname),
                            )
                        ) {
                            throw UnknownHostException(
                                "Listen Together server resolved to a private or special-use address",
                            )
                        }
                        addresses
                    }
                    // Keep the server-origin policy on every HTTP and WebSocket
                    // exchange. Redirects are disabled above, but validate anyway.
                    addNetworkInterceptor { chain ->
                        val url = chain.request().url
                        val localHost = PartyServerUrl.isLocalDevelopmentHost(url.host)
                        val allowedScheme = url.scheme == "https" ||
                            (url.scheme == "http" && localHost)
                        if (
                            !allowedScheme ||
                            url.username.isNotEmpty() ||
                            url.password.isNotEmpty() ||
                            (url.scheme == "https" && PartyServerUrl.isPrivateOrSpecialHostname(url.host))
                        ) {
                            throw IOException("Listen Together request target is not allowed")
                        }
                        chain.proceed(chain.request())
                    }
                }
            }
        }
    }
}

internal object PartyServerUrl {
    fun normalize(raw: String): String {
        val trimmed = raw.trim()
        require(trimmed.isNotEmpty()) { "Alamat server Listen Together belum diisi." }
        require(trimmed.none(Char::isWhitespace)) { "Alamat server tidak boleh mengandung spasi." }
        val candidate = if (trimmed.contains("://")) trimmed else "https://$trimmed"
        val uri = runCatching { URI(candidate) }
            .getOrElse { throw IllegalArgumentException("Alamat server Listen Together tidak valid.") }
        require(uri.rawUserInfo == null) { "Alamat server tidak boleh menyertakan username atau password." }
        require(uri.rawQuery.isNullOrEmpty() && uri.rawFragment.isNullOrEmpty()) {
            "Alamat server tidak boleh menyertakan query atau fragment."
        }
        val scheme = uri.scheme?.lowercase().orEmpty()
        val host = uri.host?.lowercase().orEmpty()
        require(host.isNotBlank()) { "Hostname server Listen Together tidak valid." }
        val localHost = isLocalDevelopmentHost(host)
        require(scheme == "https" || (scheme == "http" && localHost)) {
            "Server Listen Together harus memakai HTTPS. HTTP hanya diizinkan untuk localhost."
        }
        require(scheme != "https" || !isPrivateOrSpecialHostname(host)) {
            "Server Listen Together tidak boleh memakai alamat lokal atau jaringan privat."
        }
        require(uri.port == -1 || uri.port in 1..65535) { "Port server Listen Together tidak valid." }
        require(uri.rawPath.isNullOrEmpty() || uri.rawPath == "/") {
            "Alamat server Listen Together harus mengarah ke root domain."
        }
        return "$scheme://$host${if (uri.port == -1) "" else ":${uri.port}"}"
    }

    private val NUMERIC_HOST = Regex("""(?i)^(?:0x[0-9a-f]+|[0-9]+)(?:\\.(?:0x[0-9a-f]+|[0-9]+))*$""")
    private val LOCAL_HTTP_HOSTS = setOf("localhost", "127.0.0.1", "::1")

    fun isLocalDevelopmentHost(rawHost: String): Boolean {
        val host = rawHost.removePrefix("[").removeSuffix("]").lowercase().trimEnd('.')
        return host in LOCAL_HTTP_HOSTS
    }

    fun isPrivateOrSpecialHostname(rawHost: String): Boolean {
        val host = rawHost.removePrefix("[").removeSuffix("]").lowercase().trimEnd('.')
        if (
            host == "localhost" || host.endsWith(".localhost") ||
            host.endsWith(".local") || host.endsWith(".lan") ||
            host.endsWith(".internal") || host.endsWith(".home") ||
            host.endsWith(".home.arpa") || host.endsWith(".localdomain") ||
            host.endsWith(".test") || host.endsWith(".example") || host.endsWith(".invalid")
        ) return true
        if (!host.contains(':') && !host.matches(NUMERIC_HOST)) return false
        val address = runCatching { InetAddress.getByName(host) }.getOrNull() ?: return true
        return isPrivateOrSpecialAddress(address)
    }

    fun isAllowedServerResolution(
        hostname: String,
        addresses: List<InetAddress>,
        allowLocal: Boolean,
    ): Boolean {
        if (addresses.isEmpty()) return false
        if (addresses.any { it.isAnyLocalAddress || it.isMulticastAddress }) return false
        if (allowLocal) return addresses.all { it.isLoopbackAddress }
        if (isPrivateOrSpecialHostname(hostname)) return false
        return addresses.none(::isPrivateOrSpecialAddress)
    }

    fun isPrivateOrSpecialAddress(address: InetAddress): Boolean {
        if (
            address.isLoopbackAddress || address.isLinkLocalAddress ||
            address.isSiteLocalAddress || address.isAnyLocalAddress || address.isMulticastAddress
        ) return true

        val bytes = address.address.map { it.toInt() and 0xff }
        if (bytes.size == 16) {
            if (bytes.take(10).all { it == 0 } && bytes[10] == 0xff && bytes[11] == 0xff) {
                val mappedIpv4 = InetAddress.getByAddress(
                    bytes.drop(12).map { it.toByte() }.toByteArray(),
                )
                return isPrivateOrSpecialAddress(mappedIpv4)
            }
            // Only global-unicast 2000::/3 IPv6 addresses may be public.
            if ((bytes[0] and 0xe0) != 0x20) return true
            val first = ((bytes[0] and 0xff) shl 8) or (bytes[1] and 0xff)
            val second = (bytes[2] shl 8) or bytes[3]
            val third = (bytes[4] shl 8) or bytes[5]
            return first == 0x2002 || first == 0x3fff ||
                (first == 0x2001 && (
                    second == 0x0000 ||
                        second == 0x0002 && third == 0x0000 ||
                        second in 0x0010..0x001f ||
                        second in 0x0020..0x002f ||
                        second == 0x0db8
                    ))
        }
        if (bytes.size != 4) return true
        val a = bytes[0]
        val b = bytes[1]
        val c = bytes[2]
        return a == 0 || a == 10 || a == 127 || a >= 224 ||
            (a == 100 && b in 64..127) ||
            (a == 169 && b == 254) ||
            (a == 172 && b in 16..31) ||
            (a == 192 && ((b == 0 && (c == 0 || c == 2)) || b == 168 || (b == 88 && c == 99))) ||
            (a == 198 && (b in 18..19 || (b == 51 && c == 100))) ||
            (a == 203 && b == 0 && c == 113)
    }
}

internal fun normalizePartyCode(raw: String): String {
    val code = raw.filter(Char::isLetterOrDigit).uppercase()
    require(code.length == 6) { "Kode room harus terdiri dari 6 huruf atau angka." }
    return code
}
