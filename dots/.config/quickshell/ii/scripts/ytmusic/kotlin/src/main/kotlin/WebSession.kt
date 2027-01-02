// SPDX-License-Identifier: GPL-3.0
import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.models.YouTubeClient
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.json.*
import java.util.concurrent.TimeUnit
import java.security.MessageDigest

/** Only the dedicated login window writes this Secret Service item. */
object WebSession {
    private fun keyring(action: String, type: String = "web"): String? {
        val process = try {
            ProcessBuilder("secret-tool",action,"application","ii-ytmusic","type",type).start()
        } catch (_: java.io.IOException) { throw MusicError("keyring_unavailable") }
        process.outputStream.close()
        try {
            // Long enough to type the password of a locked keyring.
            if (!process.waitFor(30,TimeUnit.SECONDS)) throw MusicError("keyring_unavailable")
            if (process.exitValue() == 0) return process.inputStream.bufferedReader().use { it.readLine() }
            // Nothing saved and no keyring at all exit alike: only the second one says something.
            if (process.exitValue() == 1 && process.errorStream.bufferedReader().use { it.readText() }.isBlank()) return null
            throw MusicError("keyring_unavailable")
        } finally {
            if (process.isAlive) process.destroyForcibly()
        }
    }

    fun clear() { keyring("clear") }

    /** The other way in (login.py), kept apart from this one. */
    fun oauth(): Boolean = runCatching {
        val token = Json.parseToJsonElement(keyring("lookup","oauth").orEmpty()).field("token")
        token.field("refresh_token").str()!=null && token.field("scope").str()?.endsWith("youtube.readonly")!=true
    }.getOrDefault(false)

    class Session(val api: InnerTube, val owner: String) : AutoCloseable {
        override fun close() { api.close() }
    }

    fun open(public: InnerTube): Session? {
        val session = keyring("lookup")?.takeIf { it.isNotBlank() } ?: return null
        val api = public.createIsolatedSession(false).apply {
            replaceSession(session,null,null,"0",true)
            if (!hasSapCookieAuth()) {
                close()
                throw MusicError("web_session_unavailable")
            }
        }
        // Identify the saved login, independent of cookies updated by individual HTTP calls.
        val owner = MessageDigest.getInstance("SHA-256").digest(session.toByteArray()).toHexString()
        return Session(api, owner)
    }
}

suspend fun InnerTube.profile(): JsonObject {
    val response = accountMenu(YouTubeClient.WEB_REMIX)
    response.verify()
    val data = Json.parseToJsonElement(response.bodyAsText())
    val account = data.nodes("activeAccountHeaderRenderer").firstOrNull() ?: throw MusicError("web_session_unavailable")
    return buildJsonObject {
        put("accountName", account.field("accountName").nodes("text").firstOrNull().str())
        put("channelHandle",account.field("channelHandle").nodes("text").firstOrNull().str())
        put("accountPhotoUrl",account.field("accountPhoto").field("thumbnails").list().lastOrNull().field("url").str())
        put("browseId", account.field("browseId").str().orEmpty())
        put("channelId", account.field("channelId").str().orEmpty())
    }
}

/** Lists every account the signed-in Google account can act as: the main account plus
 * any brand channels attached to it. The active account is flagged so the QML switcher
 * can mark it and fall back to it when no brand account is chosen. */
suspend fun InnerTube.accounts(): JsonObject {
    val response = accountMenu(YouTubeClient.WEB_REMIX)
    response.verify()
    val data = Json.parseToJsonElement(response.bodyAsText())

    fun accountNode(node: JsonElement): JsonObject {
        val name = node.field("accountName")?.nodes("text")?.firstOrNull()
            ?: node.field("title")?.nodes("text")?.firstOrNull()
        val handle = node.field("channelHandle")?.nodes("text")?.firstOrNull()
            ?: node.field("subtitle")?.nodes("text")?.firstOrNull()
        val photo = node.field("accountPhoto")?.field("thumbnails")?.list()?.lastOrNull()
            ?: node.field("thumbnail")?.field("thumbnails")?.list()?.lastOrNull()
        val id = node.field("browseId").str().orEmpty()
            .takeIf { it.isNotBlank() } ?: node.field("channelId").str().orEmpty()
        return buildJsonObject {
            put("id", id)
            put("name", name?.str() ?: "")
            put("handle", handle?.str() ?: "")
            put("photoUrl", photo?.field("url")?.str() ?: "")
        }
    }

    val active = data.nodes("activeAccountHeaderRenderer").firstOrNull()
        ?: throw MusicError("web_session_unavailable")
    val activeId = active.field("browseId").str().orEmpty()
        .takeIf { it.isNotBlank() } ?: active.field("channelId").str().orEmpty()

    val out = mutableListOf<JsonObject>()
    out.add(accountNode(active) + ("active" to JsonPrimitive(true)))

    // Brand / switchable accounts attached to the same Google login.
    data.nodes("switchAccountItemRenderer").forEach { node ->
        val id = node.field("browseId").str().orEmpty()
            .takeIf { it.isNotBlank() } ?: node.field("channelId").str().orEmpty()
        if (id.isNotBlank() && id != activeId) {
            out.add(accountNode(node) + ("active" to JsonPrimitive(false)))
        }
    }

    return buildJsonObject {
        put("accounts", JsonArray(out))
        put("active", activeId)
    }
}

internal val libraryIds = mapOf(
    "songs" to "FEmusic_liked_videos", "liked" to "VLLM",
    "playlists" to "FEmusic_liked_playlists", "albums" to "FEmusic_liked_albums",
    "artists" to "FEmusic_library_corpus_artists",
    "trackArtists" to "FEmusic_library_corpus_track_artists", "history" to "FEmusic_history",
    "listenAgain" to "FEmusic_listen_again"
)

