package io.freeflix.tv.data.api

import io.freeflix.tv.data.model.AddonCollectionEnvelope
import io.freeflix.tv.data.model.DatastoreGetEnvelope
import io.freeflix.tv.data.model.DatastorePutEnvelope
import io.freeflix.tv.data.model.InstalledAddon
import io.freeflix.tv.data.model.LibraryItem
import io.freeflix.tv.data.model.LinkCodeResult
import io.freeflix.tv.data.model.LinkCreateEnvelope
import io.freeflix.tv.data.model.LinkReadEnvelope
import io.freeflix.tv.data.model.LoginEnvelope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

object StremioJson {
    val instance: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }
}

sealed class LinkPollState {
    data object Pending : LinkPollState()
    data object Expired : LinkPollState()
    data class Authorized(val authKey: String, val email: String?) : LinkPollState()
}

class StremioApiClient(
    private val httpClient: OkHttpClient,
    private val json: Json = StremioJson.instance
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun createLinkCode(): LinkCodeResult = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("https://link.stremio.com/api/v2/create?type=Create")
            .get()
            .build()

        val body = executeForBody(request)
        val envelope = json.decodeFromString<LinkCreateEnvelope>(body)
        envelope.result?.takeIf { it.success && it.code.isNotBlank() }
            ?: throw IOException(envelope.error?.message ?: "Impossible de créer un code Stremio")
    }

    suspend fun pollLinkCode(code: String): LinkPollState = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("https://link.stremio.com/api/v2/read?type=Read&code=$code")
            .get()
            .build()

        val body = executeForBody(request)
        parseLinkReadResponse(body, json)
    }

    suspend fun login(email: String, password: String): Pair<String, String?> =
        withContext(Dispatchers.IO) {
            val payload = buildJsonObject {
                put("email", email.trim())
                put("password", password)
                put("type", "Login")
                put("facebook", false)
            }
            val request = Request.Builder()
                .url("https://api.strem.io/api/login")
                .post(json.encodeToString(payload).toRequestBody(jsonMediaType))
                .build()

            val body = executeForBody(request)
            val envelope = json.decodeFromString<LoginEnvelope>(body)
            val result = envelope.result
            if (result != null && result.authKey.isNotBlank()) {
                return@withContext result.authKey to (result.user?.email ?: email.trim())
            }
            throw IOException(envelope.error?.message ?: "Identifiants Stremio invalides")
        }

    suspend fun getAddonCollection(authKey: String): List<InstalledAddon> =
        withContext(Dispatchers.IO) {
            val payload = buildJsonObject {
                put("type", "AddonCollectionGet")
                put("authKey", authKey)
                put("update", true)
            }
            val request = Request.Builder()
                .url("https://api.strem.io/api/addonCollectionGet")
                .post(json.encodeToString(payload).toRequestBody(jsonMediaType))
                .build()

            val body = executeForBody(request)
            val envelope = json.decodeFromString<AddonCollectionEnvelope>(body)
            if (envelope.error != null) {
                throw IOException(envelope.error.message ?: "Erreur lors du chargement des addons")
            }
            envelope.result?.addons.orEmpty()
        }

    suspend fun getLibraryItems(authKey: String): List<LibraryItem> =
        withContext(Dispatchers.IO) {
            val payload = buildJsonObject {
                put("type", "DatastoreGet")
                put("authKey", authKey)
                put("collection", "libraryItem")
                put("all", true)
            }
            val request = Request.Builder()
                .url("https://api.strem.io/api/datastoreGet")
                .post(json.encodeToString(payload).toRequestBody(jsonMediaType))
                .build()

            val body = executeForBody(request)
            val envelope = json.decodeFromString<DatastoreGetEnvelope>(body)
            if (envelope.error != null) {
                throw IOException(envelope.error.message ?: "Erreur lors de la synchronisation bibliothèque")
            }
            envelope.result
        }

    suspend fun putLibraryItem(authKey: String, item: LibraryItem): Boolean =
        withContext(Dispatchers.IO) {
            val payload = buildJsonObject {
                put("authKey", authKey)
                put("collection", "libraryItem")
                putJsonArray("changes") {
                    add(json.encodeToJsonElement(item))
                }
            }
            val request = Request.Builder()
                .url("https://api.strem.io/api/datastorePut")
                .post(json.encodeToString(payload).toRequestBody(jsonMediaType))
                .build()

            val body = executeForBody(request)
            val envelope = runCatching { json.decodeFromString<DatastorePutEnvelope>(body) }.getOrNull()
            envelope?.error == null
        }

    private fun executeForBody(request: Request): String {
        httpClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful && raw.isBlank()) {
                throw IOException("HTTP ${response.code}")
            }
            return raw
        }
    }

    companion object {
        fun parseLinkReadResponse(
            body: String,
            json: Json = StremioJson.instance
        ): LinkPollState {
            val envelope = runCatching { json.decodeFromString<LinkReadEnvelope>(body) }.getOrNull()
                ?: return LinkPollState.Pending
            val token = envelope.result?.authKey?.takeIf { it.isNotBlank() }
                ?: envelope.authKey?.takeIf { it.isNotBlank() }
            return if (token != null) {
                LinkPollState.Authorized(
                    authKey = token,
                    email = envelope.result?.user?.email
                )
            } else {
                // Stremio returns {"error":{"code":101,"message":"Invalid or expired token"}}
                // while waiting for the user to approve the link code on link.stremio.com.
                LinkPollState.Pending
            }
        }

        fun parseErrorMessage(rawJson: String): String? = runCatching {
            val root: JsonElement = StremioJson.instance.parseToJsonElement(rawJson)
            root.jsonObject["error"]?.jsonObject?.get("message")?.jsonPrimitive?.content
                ?: root.jsonObject["error"]?.jsonPrimitive?.content
        }.getOrNull()
    }
}
