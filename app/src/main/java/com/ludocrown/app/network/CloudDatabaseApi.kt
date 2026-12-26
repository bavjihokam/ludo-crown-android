package com.ludocrown.app.network

import android.content.Context
import com.google.gson.Gson
import com.ludocrown.app.data.AdminLiveConfig
import com.ludocrown.app.data.PlayerProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Real MongoDB Atlas REST Sync Client for Ludo Crown Android App!
 * Connects directly to the Next.js MongoDB API backend (default: http://127.0.0.1:3040 on this phone,
 * configurable to any LAN/Vercel production URL in Admin Settings!).
 */
data class DbSyncStatus(
    val connected: Boolean = false,
    val apiBaseUrl: String = "https://ludo-crown-admin.vercel.app",
    val lastSyncLabel: String = "Connecting to MongoDB..."
)

class CloudDatabaseApi(context: Context) {
    private val defaultProdUrl = "https://ludo-crown-admin.vercel.app"
    private val prefs = context.getSharedPreferences("ludo_crown_db_api", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val gson = Gson()
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    private val initialUrl = prefs.getString("api_base_url", defaultProdUrl)
        ?.let { if (it.contains("127.0.0.1")) defaultProdUrl else it }
        ?: defaultProdUrl

    private val _status = MutableStateFlow(DbSyncStatus(apiBaseUrl = initialUrl))
    val status: StateFlow<DbSyncStatus> = _status.asStateFlow()

    fun setBaseUrl(url: String) {
        val clean = url.trim().trimEnd('/')
        if (clean.isEmpty()) return
        prefs.edit().putString("api_base_url", clean).apply()
        _status.value = _status.value.copy(apiBaseUrl = clean)
        checkHealth()
    }

    fun checkHealth() {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val req = Request.Builder().url("$base/api/health").get().build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        _status.value = _status.value.copy(connected = true, lastSyncLabel = "🍃 MongoDB Atlas Synced")
                    } else {
                        _status.value = _status.value.copy(connected = false, lastSyncLabel = "Local Cache (Start DB API)")
                    }
                }
            } catch (_: Exception) {
                _status.value = _status.value.copy(connected = false, lastSyncLabel = "Local Cache (Offline)")
            }
        }
    }

    fun syncPlayerToMongo(profile: PlayerProfile, onAuthoritativeCoins: ((coins: Int, diamonds: Int, noAds: Boolean, kingPass: Boolean) -> Unit)? = null) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val payload = JSONObject().apply {
                    put("playerId", profile.linkedEmail.ifBlank { profile.name })
                    put("name", profile.name)
                    put("linkedEmail", profile.linkedEmail)
                    put("loginProvider", profile.loginProvider)
                    put("level", profile.level)
                    put("xp", profile.xp)
                    put("coins", profile.coins)
                    put("diamonds", profile.diamonds)
                    put("gamesPlayed", profile.gamesPlayed)
                    put("gamesWon", profile.gamesWon)
                    put("captures", profile.captures)
                    put("country", profile.country)
                    put("equippedAvatarId", profile.equippedAvatarId)
                    put("noAds", profile.noAds)
                    put("kingPassActive", profile.kingPassActive)
                }
                val req = Request.Builder()
                    .url("$base/api/players/sync")
                    .post(payload.toString().toRequestBody(jsonType))
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        _status.value = _status.value.copy(connected = true, lastSyncLabel = "🍃 MongoDB Atlas Synced")
                        val body = resp.body?.string() ?: return@use
                        val root = JSONObject(body)
                        val pl = root.optJSONObject("player") ?: return@use
                        onAuthoritativeCoins?.invoke(
                            pl.optInt("coins", profile.coins),
                            pl.optInt("diamonds", profile.diamonds),
                            pl.optBoolean("noAds", profile.noAds),
                            pl.optBoolean("kingPassActive", profile.kingPassActive)
                        )
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    fun saveMatchToMongo(
        playerId: String,
        playerName: String,
        modeLabel: String,
        won: Boolean,
        rank: Int,
        coinsDelta: Int,
        captures: Int,
        sixes: Int,
        opponentName: String
    ) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("playerId", playerId)
                    put("playerName", playerName)
                    put("modeLabel", modeLabel)
                    put("won", won)
                    put("rank", rank)
                    put("coinsDelta", coinsDelta)
                    put("captures", captures)
                    put("sixes", sixes)
                    put("opponentName", opponentName)
                }
                val req = Request.Builder()
                    .url("$base/api/matches")
                    .post(body.toString().toRequestBody(jsonType))
                    .build()
                client.newCall(req).execute().close()
            } catch (_: Exception) {
            }
        }
    }

    fun saveStoreOrderToMongo(
        playerId: String,
        playerName: String,
        skuId: String,
        title: String,
        priceInr: String,
        coinsGrant: Int,
        diamondsGrant: Int,
        grantNoAds: Boolean,
        grantKingPass: Boolean
    ) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("playerId", playerId)
                    put("playerName", playerName)
                    put("skuId", skuId)
                    put("title", title)
                    put("priceInr", priceInr)
                    put("coinsGrant", coinsGrant)
                    put("diamondsGrant", diamondsGrant)
                    put("grantNoAds", grantNoAds)
                    put("grantKingPass", grantKingPass)
                }
                val req = Request.Builder()
                    .url("$base/api/store/order")
                    .post(body.toString().toRequestBody(jsonType))
                    .build()
                client.newCall(req).execute().close()
            } catch (_: Exception) {
            }
        }
    }

    fun fetchAdminConfigFromMongo(onConfigJson: (String) -> Unit) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val req = Request.Builder().url("$base/api/admin/config").get().build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val txt = resp.body?.string() ?: return@use
                        val cfgObj = JSONObject(txt).optJSONObject("config") ?: return@use
                        onConfigJson(cfgObj.toString())
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    fun saveAdminConfigToMongo(cfg: AdminLiveConfig, action: String, details: String) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val wrapper = JSONObject().apply {
                    put("config", JSONObject(gson.toJson(cfg)))
                    put("action", action)
                    put("details", details)
                    put("source", "ANDROID_ADMIN")
                }
                val req = Request.Builder()
                    .url("$base/api/admin/config")
                    .post(wrapper.toString().toRequestBody(jsonType))
                    .build()
                client.newCall(req).execute().close()
            } catch (_: Exception) {
            }
        }
    }

    fun fetchLeaderboardFromMongo(onLoaded: (List<LiveLeaderboardEntry>) -> Unit) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val req = Request.Builder().url("$base/api/leaderboard").get().build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val txt = resp.body?.string() ?: return@use
                        val arr = JSONObject(txt).optJSONArray("leaderboard") ?: return@use
                        val list = mutableListOf<LiveLeaderboardEntry>()
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            list.add(
                                LiveLeaderboardEntry(
                                    name = o.optString("name", "Player"),
                                    country = o.optString("country", "IN"),
                                    avatar = "👑",
                                    wins = o.optInt("gamesWon", 0),
                                    coins = o.optInt("coins", 0)
                                )
                            )
                        }
                        onLoaded(list)
                    }
                }
            } catch (_: Exception) {
            }
        }
    }
}
