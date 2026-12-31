package com.ludocrown.app.network

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.google.gson.Gson
import com.ludocrown.app.data.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class DbSyncStatus(
    val connected: Boolean = false,
    val apiBaseUrl: String = "https://ludo-crown-admin.vercel.app",
    val lastSyncLabel: String = "Connecting to MongoDB..."
)

data class PendingGrantItem(
    val grantId: String,
    val coinsDelta: Int,
    val diamondsDelta: Int,
    val note: String,
    val mode: String = "DELTA",
    val setCoins: Int? = null,
    val setDiamonds: Int? = null
)

data class RegisteredPlayerSummary(
    val playerId: String,
    val name: String,
    val level: Int,
    val coins: Int,
    val diamonds: Int,
    val gamesWon: Int,
    val gamesPlayed: Int,
    val banned: Boolean,
    val totalCashInr: Double,
    val cashDeposit: Double = 0.0,
    val cashWinnings: Double = 0.0,
    val cashBonus: Double = 0.0,
    val kycStatus: String = "UNVERIFIED",
    val userCode: String = "",
    val noAds: Boolean = false,
    val kingPassActive: Boolean = false
)

data class ServerWalletSync(
    val coins: Int,
    val diamonds: Int,
    val noAds: Boolean,
    val kingPass: Boolean,
    val cashDeposit: Double,
    val cashWinnings: Double,
    val cashBonus: Double,
    val kycStatus: String,
    val referralCode: String,
    val banned: Boolean = false,
    val muted: Boolean = false,
    val userCode: String = "",
    val vipTier: String = "BRONZE",
    val vipCashbackPct: Int = 0,
    val dailyDepositLimitInr: Int = -1,
    val claimedGrants: List<PendingGrantItem> = emptyList()
)

data class LiveAdminControlState(
    val adminDiceBySeat: Map<Int, Int> = emptyMap(),
    val adminRepeatSeats: Set<Int> = emptySet(),
    val pendingCommands: List<Triple<String, String, String>> = emptyList() // (id, cmd, args)
)

class CloudDatabaseApi(context: Context) {
    private val defaultProdUrl = "https://ludo-crown-admin.vercel.app"
    private val prefs = context.getSharedPreferences("ludo_crown_db_api", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val gson = Gson()
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private val initialUrl = prefs.getString("api_base_url", defaultProdUrl)
        ?.let { if (it.contains("127.0.0.1")) defaultProdUrl else it }
        ?: defaultProdUrl

    private val _status = MutableStateFlow(DbSyncStatus(apiBaseUrl = initialUrl))
    val status: StateFlow<DbSyncStatus> = _status.asStateFlow()

    @Volatile private var sessionAuthToken: String = ""
    @Volatile private var adminSessionToken: String = ""

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block()
        else mainHandler.post(block)
    }

    fun setAuthToken(token: String) {
        sessionAuthToken = token.trim()
    }

    fun setAdminToken(token: String) {
        adminSessionToken = token.trim()
    }

    fun clearAdminToken() {
        adminSessionToken = ""
    }

    fun hasAdminToken(): Boolean = adminSessionToken.isNotBlank()

    private fun Request.Builder.withBearer(): Request.Builder {
        val tok = sessionAuthToken
        if (tok.isNotBlank()) header("Authorization", "Bearer $tok")
        return this
    }

    private fun Request.Builder.withAdminAuth(): Request.Builder {
        val tok = adminSessionToken
        if (tok.isNotBlank()) header("X-Admin-Token", tok)
        return this
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    private fun parseJsonStringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        val list = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val s = arr.optString(i, "")
            if (s.isNotBlank()) list.add(s)
        }
        return list
    }

    private fun parseServerWalletFromPlayer(pl: JSONObject, fallback: PlayerProfile? = null): ServerWalletSync {
        return ServerWalletSync(
            coins = pl.optInt("coins", fallback?.coins ?: 2850),
            diamonds = pl.optInt("diamonds", fallback?.diamonds ?: 150),
            noAds = pl.optBoolean("noAds", fallback?.noAds ?: false),
            kingPass = pl.optBoolean("kingPassActive", fallback?.kingPassActive ?: false),
            cashDeposit = if (pl.has("cashDeposit")) pl.optDouble("cashDeposit", fallback?.cashDeposit ?: 0.0) else (fallback?.cashDeposit ?: 0.0),
            cashWinnings = if (pl.has("cashWinnings")) pl.optDouble("cashWinnings", fallback?.cashWinnings ?: 0.0) else (fallback?.cashWinnings ?: 0.0),
            cashBonus = if (pl.has("cashBonus")) pl.optDouble("cashBonus", fallback?.cashBonus ?: 0.0) else (fallback?.cashBonus ?: 0.0),
            kycStatus = pl.optString("kycStatus", fallback?.kycStatus ?: "UNVERIFIED"),
            referralCode = pl.optString("referralCode", fallback?.referralCode ?: "CROWN2026"),
            banned = pl.optBoolean("banned", false),
            muted = pl.optBoolean("muted", false),
            userCode = pl.optString("userCode", fallback?.userCode ?: ""),
            vipTier = pl.optString("vipTier", fallback?.vipTier ?: "BRONZE"),
            vipCashbackPct = pl.optInt("vipCashbackPct", fallback?.vipCashbackPct ?: 0),
            dailyDepositLimitInr = if (pl.has("dailyDepositLimitInr")) pl.optInt("dailyDepositLimitInr", -1) else -1
        )
    }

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
                        _status.value = _status.value.copy(connected = false, lastSyncLabel = "Local Cache (Offline)")
                    }
                }
            } catch (_: Exception) {
                _status.value = _status.value.copy(connected = false, lastSyncLabel = "Local Cache (Offline)")
            }
        }
    }

    fun verifyAdminPinInMongo(
        pin: String,
        onResult: (ok: Boolean, token: String, error: String) -> Unit
    ) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply { put("pin", pin.trim()) }
                val req = Request.Builder()
                    .url("$base/api/admin/auth")
                    .post(body.toString().toRequestBody(jsonType))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val root = try { JSONObject(resp.body?.string() ?: "{}") } catch (_: Exception) { JSONObject() }
                    if (resp.isSuccessful && root.optBoolean("ok", false)) {
                        val tok = root.optString("adminToken", "")
                        if (tok.isNotBlank()) setAdminToken(tok)
                        onMain { onResult(true, tok, "") }
                    } else {
                        onMain { onResult(false, "", root.optString("error", "Invalid Admin PIN")) }
                    }
                }
            } catch (_: Exception) {
                onMain { onResult(false, "", "Internet required to verify Admin PIN") }
            }
        }
    }

    fun syncPlayerToMongo(
        profile: PlayerProfile,
        appliedGrantIds: List<String> = emptyList(),
        deviceId: String = "",
        explicitDepositLimit: Boolean = false,
        onAuthoritative: ((ServerWalletSync) -> Unit)? = null
    ) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val payload = JSONObject().apply {
                    put("playerId", profile.linkedEmail.ifBlank { profile.name })
                    put("name", profile.name)
                    put("linkedEmail", profile.linkedEmail)
                    put("loginProvider", profile.loginProvider)
                    if (deviceId.isNotBlank()) put("deviceId", deviceId)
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
                    put("referralCode", profile.referralCode)
                    if (explicitDepositLimit) {
                        put("dailyDepositLimitInr", profile.dailyDepositLimitInr)
                        put("explicitDepositLimit", true)
                    }
                    if (appliedGrantIds.isNotEmpty()) {
                        val arr = JSONArray()
                        appliedGrantIds.forEach { arr.put(it) }
                        put("alreadyAppliedGrantIds", arr)
                    }
                }
                val req = Request.Builder()
                    .url("$base/api/players/sync")
                    .withBearer()
                    .header("Cache-Control", "no-cache")
                    .post(payload.toString().toRequestBody(jsonType))
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        _status.value = _status.value.copy(connected = true, lastSyncLabel = "🍃 MongoDB Atlas Synced")
                        val body = resp.body?.string() ?: return@use
                        val root = JSONObject(body)
                        val pl = root.optJSONObject("player") ?: return@use
                        val claimed = mutableListOf<PendingGrantItem>()
                        val gArr = root.optJSONArray("claimedGrants")
                        if (gArr != null) {
                            for (i in 0 until gArr.length()) {
                                val go = gArr.getJSONObject(i)
                                claimed.add(
                                    PendingGrantItem(
                                        grantId = go.optString("grantId", ""),
                                        coinsDelta = go.optInt("coinsDelta", 0),
                                        diamondsDelta = go.optInt("diamondsDelta", 0),
                                        note = go.optString("note", "Admin Gift"),
                                        mode = go.optString("mode", "DELTA"),
                                        setCoins = if (go.has("setCoins") && !go.isNull("setCoins")) go.optInt("setCoins") else null,
                                        setDiamonds = if (go.has("setDiamonds") && !go.isNull("setDiamonds")) go.optInt("setDiamonds") else null
                                    )
                                )
                            }
                        }
                        val sync = parseServerWalletFromPlayer(pl, profile).copy(claimedGrants = claimed)
                        if (onAuthoritative != null) onMain { onAuthoritative(sync) }
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    fun fetchAllPlayersFromMongo(onLoaded: (List<RegisteredPlayerSummary>) -> Unit) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val req = Request.Builder()
                    .url("$base/api/players?t=${System.currentTimeMillis()}")
                    .withAdminAuth()
                    .header("Cache-Control", "no-cache")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val arr = JSONObject(resp.body?.string() ?: "{}").optJSONArray("players") ?: return@use
                        val list = mutableListOf<RegisteredPlayerSummary>()
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            val dep = o.optDouble("cashDeposit", 0.0)
                            val win = o.optDouble("cashWinnings", 0.0)
                            val bon = o.optDouble("cashBonus", 0.0)
                            list.add(
                                RegisteredPlayerSummary(
                                    playerId = o.optString("playerId", ""),
                                    name = o.optString("name", "Player"),
                                    level = o.optInt("level", 1),
                                    coins = o.optInt("coins", 0),
                                    diamonds = o.optInt("diamonds", 0),
                                    gamesWon = o.optInt("gamesWon", 0),
                                    gamesPlayed = o.optInt("gamesPlayed", 0),
                                    banned = o.optBoolean("banned", false),
                                    totalCashInr = dep + win + bon,
                                    cashDeposit = dep,
                                    cashWinnings = win,
                                    cashBonus = bon,
                                    kycStatus = o.optString("kycStatus", "UNVERIFIED"),
                                    userCode = o.optString("userCode", ""),
                                    noAds = o.optBoolean("noAds", false),
                                    kingPassActive = o.optBoolean("kingPassActive", false)
                                )
                            )
                        }
                        onMain { onLoaded(list) }
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    fun adminPatchPlayerInMongo(
        targetPlayerId: String,
        coinsDelta: Int = 0,
        diamondsDelta: Int = 0,
        banned: Boolean? = null,
        reason: String = "Android Super Admin",
        onDone: (ok: Boolean, grantId: String) -> Unit
    ) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("playerId", targetPlayerId)
                    put("coinsDelta", coinsDelta)
                    put("diamondsDelta", diamondsDelta)
                    if (banned != null) put("banned", banned)
                    put("reason", reason)
                    put("source", "ANDROID_ADMIN")
                }
                val req = Request.Builder()
                    .url("$base/api/players")
                    .withAdminAuth()
                    .patch(body.toString().toRequestBody(jsonType))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val txt = resp.body?.string() ?: "{}"
                    if (resp.isSuccessful) {
                        val gid = JSONObject(txt).optJSONObject("grant")?.optString("grantId", "") ?: ""
                        onMain { onDone(true, gid) }
                    } else {
                        onMain { onDone(false, "") }
                    }
                }
            } catch (_: Exception) {
                onMain { onDone(false, "") }
            }
        }
    }

    fun adminEditUserWalletInMongo(
        targetPlayerId: String,
        mode: String, // "SET" or "DELTA"
        coins: Int? = null,
        diamonds: Int? = null,
        cashDeposit: Double? = null,
        cashWinnings: Double? = null,
        cashBonus: Double? = null,
        kycStatus: String? = null,
        noAds: Boolean? = null,
        kingPassActive: Boolean? = null,
        reason: String = "Android Admin Wallet Edit",
        onDone: (ok: Boolean, grantId: String, updated: RegisteredPlayerSummary?, errMsg: String) -> Unit
    ) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val isSet = mode.equals("SET", ignoreCase = true)
                val body = JSONObject().apply {
                    put("playerId", targetPlayerId)
                    put("mode", if (isSet) "SET" else "DELTA")
                    if (isSet) {
                        if (coins != null) put("setCoins", coins.coerceAtLeast(0))
                        if (diamonds != null) put("setDiamonds", diamonds.coerceAtLeast(0))
                        if (cashDeposit != null) put("setCashDeposit", cashDeposit.coerceAtLeast(0.0))
                        if (cashWinnings != null) put("setCashWinnings", cashWinnings.coerceAtLeast(0.0))
                        if (cashBonus != null) put("setCashBonus", cashBonus.coerceAtLeast(0.0))
                    } else {
                        if (coins != null) put("coinsDelta", coins)
                        if (diamonds != null) put("diamondsDelta", diamonds)
                        if (cashDeposit != null) put("cashDepositDelta", cashDeposit)
                        if (cashWinnings != null) put("cashWinningsDelta", cashWinnings)
                        if (cashBonus != null) put("cashBonusDelta", cashBonus)
                    }
                    if (!kycStatus.isNullOrBlank()) put("kycStatus", kycStatus)
                    if (noAds != null) put("noAds", noAds)
                    if (kingPassActive != null) put("kingPassActive", kingPassActive)
                    put("reason", reason.ifBlank { "Android Admin Wallet Edit" })
                    put("source", "ANDROID_ADMIN")
                }
                val req = Request.Builder()
                    .url("$base/api/players")
                    .withAdminAuth()
                    .patch(body.toString().toRequestBody(jsonType))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val txt = resp.body?.string() ?: "{}"
                    val root = try { JSONObject(txt) } catch (_: Exception) { JSONObject() }
                    if (resp.isSuccessful && root.optBoolean("ok", false)) {
                        val gid = root.optJSONObject("grant")?.optString("grantId", "") ?: ""
                        val o = root.optJSONObject("player")
                        val summary = if (o != null) {
                            val dep = o.optDouble("cashDeposit", 0.0)
                            val win = o.optDouble("cashWinnings", 0.0)
                            val bon = o.optDouble("cashBonus", 0.0)
                            RegisteredPlayerSummary(
                                playerId = o.optString("playerId", targetPlayerId),
                                name = o.optString("name", "Player"),
                                level = o.optInt("level", 1),
                                coins = o.optInt("coins", 0),
                                diamonds = o.optInt("diamonds", 0),
                                gamesWon = o.optInt("gamesWon", 0),
                                gamesPlayed = o.optInt("gamesPlayed", 0),
                                banned = o.optBoolean("banned", false),
                                totalCashInr = dep + win + bon,
                                cashDeposit = dep,
                                cashWinnings = win,
                                cashBonus = bon,
                                kycStatus = o.optString("kycStatus", "UNVERIFIED"),
                                userCode = o.optString("userCode", ""),
                                noAds = o.optBoolean("noAds", false),
                                kingPassActive = o.optBoolean("kingPassActive", false)
                            )
                        } else null
                        onMain { onDone(true, gid, summary, "") }
                    } else {
                        onMain { onDone(false, "", null, root.optString("error", "Failed to update wallet")) }
                    }
                }
            } catch (e: Exception) {
                onMain { onDone(false, "", null, e.message ?: "Network error") }
            }
        }
    }

    fun redeemPromoInMongo(
        playerId: String,
        code: String,
        onResult: (ok: Boolean, coins: Int, diamonds: Int, grantId: String, msg: String) -> Unit
    ) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("playerId", playerId)
                    put("code", code.trim().uppercase())
                }
                val req = Request.Builder()
                    .url("$base/api/promo/redeem")
                    .withBearer()
                    .post(body.toString().toRequestBody(jsonType))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val root = try { JSONObject(resp.body?.string() ?: "{}") } catch (_: Exception) { JSONObject() }
                    if (resp.isSuccessful && root.optBoolean("ok", false)) {
                        val promoObj = root.optJSONObject("promo")
                        val coins = (promoObj?.optInt("rewardCoins", -1)?.takeIf { it >= 0 }) ?: root.optInt("coins", 0)
                        val diamonds = (promoObj?.optInt("rewardDiamonds", -1)?.takeIf { it >= 0 }) ?: root.optInt("diamonds", 0)
                        val grantId = root.optString("grantId", "")
                        onMain { onResult(true, coins, diamonds, grantId, "Promo redeemed! +$coins 🪙 +$diamonds 💎") }
                    } else {
                        onMain { onResult(false, 0, 0, "", root.optString("error", "Invalid or already redeemed promo")) }
                    }
                }
            } catch (_: Exception) {
                onMain { onResult(false, 0, 0, "", "Internet required to redeem promo code") }
            }
        }
    }

    fun addClubWarPointsInMongo(playerId: String, points: Int) {
        if (playerId.isBlank() || points <= 0) return
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("action", "ADD_WAR_POINTS")
                    put("playerId", playerId)
                    put("points", points)
                }
                val req = Request.Builder()
                    .url("$base/api/clubs")
                    .withBearer()
                    .post(body.toString().toRequestBody(jsonType))
                    .build()
                client.newCall(req).execute().close()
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
        opponentName: String,
        roomCode: String = "",
        moveLog: List<RecordedMoveStep> = emptyList()
    ) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val logArr = JSONArray()
                moveLog.take(300).forEach { m ->
                    logArr.put(
                        JSONObject().apply {
                            put("step", m.step)
                            put("seat", m.seatIndex)
                            put("color", m.colorName)
                            put("name", m.playerName)
                            put("dice", m.dice)
                            put("tokenId", m.tokenId)
                            put("fromProg", m.fromProg)
                            put("toProg", m.toProg)
                            put("captured", m.captured)
                            put("reachedHome", m.reachedHome)
                            put("score", m.scoreAfter)
                        }
                    )
                }
                val body = JSONObject().apply {
                    put("playerId", playerId)
                    put("playerName", playerName)
                    put("roomCode", roomCode)
                    put("modeLabel", modeLabel)
                    put("won", won)
                    put("rank", rank)
                    put("coinsDelta", coinsDelta)
                    put("captures", captures)
                    put("sixes", sixes)
                    put("opponentName", opponentName)
                    put("moveLog", logArr)
                }
                val req = Request.Builder()
                    .url("$base/api/matches")
                    .withBearer()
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
                    .withBearer()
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
                val req = Request.Builder()
                    .url("$base/api/admin/config?t=${System.currentTimeMillis()}")
                    .header("Cache-Control", "no-cache")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val txt = resp.body?.string() ?: return@use
                        val cfgObj = JSONObject(txt).optJSONObject("config") ?: return@use
                        onMain { onConfigJson(cfgObj.toString()) }
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    fun saveAdminConfigToMongo(
        cfg: AdminLiveConfig,
        action: String,
        details: String,
        onConfirmedJson: ((String) -> Unit)? = null
    ) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val cfgJsonObj = JSONObject(gson.toJson(cfg)).apply {
                    remove("adminPin")
                    put("rmgAllowTestTopup", false)
                    optJSONArray("promoCodes")?.let { arr ->
                        for (i in 0 until arr.length()) arr.optJSONObject(i)?.remove("redeemedByMe")
                    }
                }
                val wrapper = JSONObject().apply {
                    put("config", cfgJsonObj)
                    put("action", action)
                    put("details", details)
                    put("source", "ANDROID_ADMIN")
                }
                val req = Request.Builder()
                    .url("$base/api/admin/config")
                    .withAdminAuth()
                    .post(wrapper.toString().toRequestBody(jsonType))
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful && onConfirmedJson != null) {
                        val txt = resp.body?.string() ?: return@use
                        val cfgObj = JSONObject(txt).optJSONObject("config") ?: return@use
                        onMain { onConfirmedJson(cfgObj.toString()) }
                    }
                }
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
                        onMain { onLoaded(list) }
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    // ==================== REAL MONEY GAMING (RMG v7.3) MONGO APIs ====================

    fun submitDeposit(
        playerId: String,
        playerName: String,
        amountInr: Int,
        utrNumber: String,
        upiApp: String,
        onResult: (ok: Boolean, msg: String, autoApproved: Boolean, reqItem: DepositReqItem?) -> Unit
    ) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("playerId", playerId)
                    put("playerName", playerName)
                    put("amountInr", amountInr)
                    put("utrNumber", utrNumber.trim().uppercase())
                    put("upiApp", upiApp)
                }
                val req = Request.Builder()
                    .url("$base/api/rmg/deposits")
                    .withBearer()
                    .post(body.toString().toRequestBody(jsonType))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val txt = resp.body?.string() ?: ""
                    if (resp.isSuccessful) {
                        val root = JSONObject(txt)
                        val dep = root.optJSONObject("deposit")
                        val item = dep?.let { parseDeposit(it) }
                        val approved = item?.status == "APPROVED"
                        onMain {
                            onResult(
                                true,
                                if (approved) "⚡ ₹$amountInr Credited to Deposit Balance!" else "📥 Deposit ₹$amountInr submitted! Pending Admin Approval.",
                                approved,
                                item
                            )
                        }
                    } else {
                        val err = try { JSONObject(txt).optString("error", "Deposit failed") } catch (_: Exception) { "Deposit failed (${resp.code})" }
                        onMain { onResult(false, err, false, null) }
                    }
                }
            } catch (_: Exception) {
                onMain { onResult(false, "Internet connection required to submit UPI deposit", false, null) }
            }
        }
    }

    fun submitWithdrawal(
        playerId: String,
        playerName: String,
        amountInr: Int,
        method: String,
        upiId: String,
        bankAccount: String,
        bankIfsc: String,
        accountHolder: String,
        onResult: (ok: Boolean, msg: String, item: WithdrawReqItem?, wallet: ServerWalletSync?) -> Unit
    ) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("playerId", playerId)
                    put("playerName", playerName)
                    put("amountInr", amountInr)
                    put("method", method)
                    put("upiId", upiId.trim())
                    put("bankAccount", bankAccount.trim())
                    put("bankIfsc", bankIfsc.trim().uppercase())
                    put("accountHolder", accountHolder.trim())
                }
                val req = Request.Builder()
                    .url("$base/api/rmg/withdrawals")
                    .withBearer()
                    .post(body.toString().toRequestBody(jsonType))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val txt = resp.body?.string() ?: ""
                    if (resp.isSuccessful) {
                        val root = JSONObject(txt)
                        val w = root.optJSONObject("withdrawal")?.let { parseWithdraw(it) }
                        val wallet = root.optJSONObject("player")?.let { parseServerWalletFromPlayer(it) }
                        onMain { onResult(true, "💸 Withdrawal ₹$amountInr requested! Admin will transfer shortly.", w, wallet) }
                    } else {
                        val err = try { JSONObject(txt).optString("error", "Withdraw failed") } catch (_: Exception) { "Withdraw failed" }
                        onMain { onResult(false, err, null, null) }
                    }
                }
            } catch (_: Exception) {
                onMain { onResult(false, "Internet connection required for withdrawal", null, null) }
            }
        }
    }

    fun submitKyc(
        playerId: String,
        playerName: String,
        fullName: String,
        panNumber: String,
        aadhaarLast4: String,
        upiId: String,
        bankAccount: String,
        ifscCode: String,
        onResult: (ok: Boolean, msg: String) -> Unit
    ) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("playerId", playerId)
                    put("playerName", playerName)
                    put("fullName", fullName.trim())
                    put("panNumber", panNumber.trim().uppercase())
                    put("aadhaarLast4", aadhaarLast4.trim())
                    put("upiId", upiId.trim())
                    put("bankAccount", bankAccount.trim())
                    put("ifscCode", ifscCode.trim().uppercase())
                }
                val req = Request.Builder()
                    .url("$base/api/rmg/kyc")
                    .withBearer()
                    .post(body.toString().toRequestBody(jsonType))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val txt = resp.body?.string() ?: ""
                    if (resp.isSuccessful) {
                        onMain { onResult(true, "🪪 KYC Submitted! Pending Super Admin Verification.") }
                    } else {
                        val err = try { JSONObject(txt).optString("error", "KYC failed") } catch (_: Exception) { "KYC failed" }
                        onMain { onResult(false, err) }
                    }
                }
            } catch (_: Exception) {
                onMain { onResult(false, "Internet connection required to submit KYC") }
            }
        }
    }

    fun applyReferralCode(
        playerId: String,
        code: String,
        defaultBonus: Int,
        deviceId: String = "",
        onResult: (ok: Boolean, msg: String, bonusInr: Double) -> Unit
    ) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("playerId", playerId)
                    put("referralCode", code.trim().uppercase())
                    if (deviceId.isNotBlank()) put("deviceId", deviceId)
                }
                val req = Request.Builder()
                    .url("$base/api/rmg/referral")
                    .withBearer()
                    .post(body.toString().toRequestBody(jsonType))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val txt = resp.body?.string() ?: ""
                    if (resp.isSuccessful) {
                        val b = JSONObject(txt).optDouble("bonusInr", defaultBonus.toDouble())
                        onMain { onResult(true, "🎁 Referral Applied! +₹${b.toInt()} Bonus Cash credited!", b) }
                    } else {
                        val err = try { JSONObject(txt).optString("error", "Invalid code") } catch (_: Exception) { "Invalid code" }
                        onMain { onResult(false, err, 0.0) }
                    }
                }
            } catch (_: Exception) {
                onMain { onResult(false, "Internet connection required to apply referral code", 0.0) }
            }
        }
    }

    fun logCashTransactionToMongo(
        playerId: String,
        playerName: String,
        type: String,
        amountInr: Double,
        depositDelta: Double,
        winningsDelta: Double,
        bonusDelta: Double,
        rakeInr: Double,
        bucket: String,
        note: String,
        gameType: String = "",
        stakeInr: Double = 0.0,
        pickLabel: String = "",
        odds: Double = 0.0,
        payoutInr: Double = 0.0,
        won: Boolean = false
    ) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("playerId", playerId)
                    put("playerName", playerName)
                    put("type", type)
                    put("amountInr", amountInr)
                    put("depositDelta", depositDelta)
                    put("winningsDelta", winningsDelta)
                    put("bonusDelta", bonusDelta)
                    put("rakeInr", rakeInr)
                    put("bucket", bucket)
                    put("note", note)
                    put("gameType", gameType)
                    put("stakeInr", stakeInr)
                    put("pickLabel", pickLabel)
                    put("odds", odds)
                    put("payoutInr", payoutInr)
                    put("won", won)
                }
                val req = Request.Builder()
                    .url("$base/api/rmg/ledger")
                    .withBearer()
                    .post(body.toString().toRequestBody(jsonType))
                    .build()
                client.newCall(req).execute().close()
            } catch (_: Exception) {
            }
        }
    }

    fun refreshPlayerRmgData(
        playerId: String,
        onLoaded: (
            deposits: List<DepositReqItem>,
            withdrawals: List<WithdrawReqItem>,
            txns: List<CashTxnItem>,
            wallet: ServerWalletSync?
        ) -> Unit
    ) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val depList = mutableListOf<DepositReqItem>()
                val wdrList = mutableListOf<WithdrawReqItem>()
                val txnList = mutableListOf<CashTxnItem>()
                var walletSync: ServerWalletSync? = null

                client.newCall(Request.Builder().url("$base/api/rmg/deposits?playerId=${enc(playerId)}").withBearer().get().build()).execute().use { r ->
                    if (r.isSuccessful) {
                        val arr = JSONObject(r.body?.string() ?: "{}").optJSONArray("deposits")
                        if (arr != null) for (i in 0 until arr.length()) depList.add(parseDeposit(arr.getJSONObject(i)))
                    }
                }
                client.newCall(Request.Builder().url("$base/api/rmg/withdrawals?playerId=${enc(playerId)}").withBearer().get().build()).execute().use { r ->
                    if (r.isSuccessful) {
                        val arr = JSONObject(r.body?.string() ?: "{}").optJSONArray("withdrawals")
                        if (arr != null) for (i in 0 until arr.length()) wdrList.add(parseWithdraw(arr.getJSONObject(i)))
                    }
                }
                client.newCall(Request.Builder().url("$base/api/rmg/ledger?playerId=${enc(playerId)}").withBearer().get().build()).execute().use { r ->
                    if (r.isSuccessful) {
                        val root = JSONObject(r.body?.string() ?: "{}")
                        val arr = root.optJSONArray("transactions")
                        if (arr != null) for (i in 0 until arr.length()) txnList.add(parseTxn(arr.getJSONObject(i)))
                        val pl = root.optJSONObject("player")
                        if (pl != null) {
                            walletSync = parseServerWalletFromPlayer(pl)
                        }
                    }
                }
                onMain { onLoaded(depList, wdrList, txnList, walletSync) }
            } catch (_: Exception) {
            }
        }
    }

    fun fetchAdminRmgQueues(
        onLoaded: (List<DepositReqItem>, List<WithdrawReqItem>, List<KycReqItem>, RmgKpis) -> Unit
    ) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val depList = mutableListOf<DepositReqItem>()
                val wdrList = mutableListOf<WithdrawReqItem>()
                val kycList = mutableListOf<KycReqItem>()
                var kpis = RmgKpis()

                client.newCall(Request.Builder().url("$base/api/rmg/deposits").withAdminAuth().get().build()).execute().use { r ->
                    if (r.isSuccessful) {
                        val arr = JSONObject(r.body?.string() ?: "{}").optJSONArray("deposits")
                        if (arr != null) for (i in 0 until arr.length()) depList.add(parseDeposit(arr.getJSONObject(i)))
                    }
                }
                client.newCall(Request.Builder().url("$base/api/rmg/withdrawals").withAdminAuth().get().build()).execute().use { r ->
                    if (r.isSuccessful) {
                        val arr = JSONObject(r.body?.string() ?: "{}").optJSONArray("withdrawals")
                        if (arr != null) for (i in 0 until arr.length()) wdrList.add(parseWithdraw(arr.getJSONObject(i)))
                    }
                }
                client.newCall(Request.Builder().url("$base/api/rmg/kyc").withAdminAuth().get().build()).execute().use { r ->
                    if (r.isSuccessful) {
                        val arr = JSONObject(r.body?.string() ?: "{}").optJSONArray("kycs")
                        if (arr != null) for (i in 0 until arr.length()) kycList.add(parseKyc(arr.getJSONObject(i)))
                    }
                }
                client.newCall(Request.Builder().url("$base/api/rmg/ledger").withAdminAuth().get().build()).execute().use { r ->
                    if (r.isSuccessful) {
                        val k = JSONObject(r.body?.string() ?: "{}").optJSONObject("kpis")
                        if (k != null) {
                            kpis = RmgKpis(
                                totalDepositsInr = k.optInt("totalDepositsInr", 0),
                                totalWithdrawalsInr = k.optInt("totalWithdrawalsInr", 0),
                                totalRakeInr = k.optDouble("totalRakeInr", 0.0),
                                totalBetVolumeInr = k.optInt("totalBetVolumeInr", 0),
                                pendingDeposits = k.optInt("pendingDeposits", 0),
                                pendingWithdrawals = k.optInt("pendingWithdrawals", 0),
                                pendingKyc = k.optInt("pendingKyc", 0)
                            )
                        }
                    }
                }
                onMain { onLoaded(depList, wdrList, kycList, kpis) }
            } catch (_: Exception) {
            }
        }
    }

    fun processDepositAdmin(reqId: String, action: String, onDone: (Boolean) -> Unit) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("reqId", reqId)
                    put("action", action)
                    put("source", "ANDROID_ADMIN")
                }
                val req = Request.Builder().url("$base/api/rmg/deposits").withAdminAuth().patch(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { val ok = it.isSuccessful; onMain { onDone(ok) } }
            } catch (_: Exception) { onMain { onDone(false) } }
        }
    }

    fun processWithdrawalAdmin(reqId: String, action: String, payoutUtr: String, onDone: (Boolean) -> Unit) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("reqId", reqId)
                    put("action", action)
                    put("payoutUtr", payoutUtr)
                    put("source", "ANDROID_ADMIN")
                }
                val req = Request.Builder().url("$base/api/rmg/withdrawals").withAdminAuth().patch(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { val ok = it.isSuccessful; onMain { onDone(ok) } }
            } catch (_: Exception) { onMain { onDone(false) } }
        }
    }

    fun processKycAdmin(playerId: String, action: String, onDone: (Boolean) -> Unit) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("playerId", playerId)
                    put("action", action)
                    put("source", "ANDROID_ADMIN")
                }
                val req = Request.Builder().url("$base/api/rmg/kyc").withAdminAuth().patch(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { val ok = it.isSuccessful; onMain { onDone(ok) } }
            } catch (_: Exception) { onMain { onDone(false) } }
        }
    }

    private fun parseDeposit(o: JSONObject) = DepositReqItem(
        reqId = o.optString("reqId", ""),
        playerId = o.optString("playerId", ""),
        playerName = o.optString("playerName", "Player"),
        amountInr = o.optDouble("amountInr", 0.0),
        utrNumber = o.optString("utrNumber", ""),
        upiApp = o.optString("upiApp", "UPI"),
        status = o.optString("status", "PENDING"),
        adminNote = o.optString("adminNote", ""),
        createdAt = o.optString("createdAt", "").take(16)
    )

    private fun parseWithdraw(o: JSONObject) = WithdrawReqItem(
        reqId = o.optString("reqId", ""),
        playerId = o.optString("playerId", ""),
        playerName = o.optString("playerName", "Player"),
        amountInr = o.optDouble("amountInr", 0.0),
        method = o.optString("method", "UPI"),
        upiId = o.optString("upiId", ""),
        bankAccount = o.optString("bankAccount", ""),
        bankIfsc = o.optString("bankIfsc", ""),
        accountHolder = o.optString("accountHolder", ""),
        status = o.optString("status", "PENDING"),
        payoutUtr = o.optString("payoutUtr", ""),
        adminNote = o.optString("adminNote", ""),
        createdAt = o.optString("createdAt", "").take(16)
    )

    private fun parseKyc(o: JSONObject) = KycReqItem(
        playerId = o.optString("playerId", ""),
        playerName = o.optString("playerName", "Player"),
        fullName = o.optString("fullName", ""),
        panNumber = o.optString("panNumber", ""),
        aadhaarLast4 = o.optString("aadhaarLast4", ""),
        upiId = o.optString("upiId", ""),
        bankAccount = o.optString("bankAccount", ""),
        ifscCode = o.optString("ifscCode", ""),
        status = o.optString("status", "PENDING"),
        adminNote = o.optString("adminNote", "")
    )

    private fun parseTxn(o: JSONObject) = CashTxnItem(
        txnId = o.optString("txnId", ""),
        type = o.optString("type", "TXN"),
        amountInr = o.optDouble("amountInr", 0.0),
        bucket = o.optString("bucket", "MIXED"),
        rakeInr = o.optDouble("rakeInr", 0.0),
        note = o.optString("note", ""),
        status = o.optString("status", "SUCCESS"),
        timeLabel = o.optString("createdAt", "").take(16).replace("T", " ")
    )

    // ==================== REAL MULTI-DEVICE MULTIPLAYER ROOMS ====================

    fun fetchActiveRooms(
        mode: String? = null,
        status: String? = null,
        onLoaded: (List<ActiveRoomInfo>, LiveLobbyCounts) -> Unit
    ) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val qs = buildList {
                    if (!mode.isNullOrBlank()) add("mode=${enc(mode)}")
                    if (!status.isNullOrBlank()) add("status=${enc(status)}")
                }.joinToString("&").let { if (it.isEmpty()) "" else "?$it" }
                val req = Request.Builder().url("$base/api/multiplayer/rooms$qs").get().build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val root = JSONObject(resp.body?.string() ?: "{}")
                        val arr = root.optJSONArray("rooms")
                        val rooms = mutableListOf<ActiveRoomInfo>()
                        if (arr != null) {
                            for (i in 0 until arr.length()) {
                                rooms.add(parseActiveRoom(arr.getJSONObject(i)))
                            }
                        }
                        val lc = root.optJSONObject("liveCounts")
                        val counts = if (lc != null) {
                            LiveLobbyCounts(
                                onlineTotal = lc.optInt("onlineTotal", 0),
                                teamUpTotal = lc.optInt("teamUpTotal", 0),
                                friendsTotal = lc.optInt("friendsTotal", 0),
                                cashTotal = lc.optInt("cashTotal", 0),
                                totalActivePlayers = lc.optInt("totalActivePlayers", 0),
                                livePlayingMatches = lc.optInt("livePlayingMatches", 0)
                            )
                        } else LiveLobbyCounts()
                        onMain { onLoaded(rooms, counts) }
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    fun matchmakeRoom(
        mode: String,
        variant: String,
        maxPlayers: Int,
        playerId: String,
        playerName: String,
        preferredColor: String,
        isTeamUp: Boolean = false,
        entryFee: Int = 0,
        prizePool: Int = 0,
        isCashMatch: Boolean = false,
        cashEntryInr: Double = 0.0,
        cashPrizePoolInr: Double = 0.0,
        cashRakeInr: Double = 0.0,
        twoWinnersSplit: Boolean = false,
        onResult: (ok: Boolean, room: ActiveRoomInfo?, mySeatIndex: Int, error: String) -> Unit
    ) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("action", "MATCHMAKE")
                    put("mode", mode)
                    put("variant", variant)
                    put("maxPlayers", maxPlayers)
                    put("playerId", playerId)
                    put("playerName", playerName)
                    put("preferredColor", preferredColor)
                    put("isTeamUp", isTeamUp)
                    put("entryFee", entryFee)
                    put("prizePool", prizePool)
                    put("isCashMatch", isCashMatch)
                    put("cashEntryInr", cashEntryInr)
                    put("cashPrizePoolInr", cashPrizePoolInr)
                    put("cashRakeInr", cashRakeInr)
                    put("twoWinnersSplit", twoWinnersSplit)
                }
                val req = Request.Builder()
                    .url("$base/api/multiplayer/rooms")
                    .withBearer()
                    .post(body.toString().toRequestBody(jsonType))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val txt = resp.body?.string() ?: ""
                    if (resp.isSuccessful) {
                        val root = JSONObject(txt)
                        val rObj = root.optJSONObject("room")
                        if (rObj != null) {
                            val parsed = parseActiveRoom(rObj)
                            val seat = root.optInt("mySeatIndex", 0)
                            onMain { onResult(true, parsed, seat, "") }
                        } else {
                            onMain { onResult(false, null, 0, "Invalid room response") }
                        }
                    } else if (isCashMatch) {
                        val err = try { JSONObject(txt).optString("error", "Matchmaking unavailable") } catch (_: Exception) { "Matchmaking unavailable" }
                        onMain { onResult(false, null, 0, err) }
                    } else {
                        val code = "ONL${(100000..999999).random()}"
                        val fallback = ActiveRoomInfo(
                            roomCode = code,
                            mode = mode,
                            variant = variant,
                            maxPlayers = maxPlayers,
                            isTeamUp = isTeamUp,
                            isCashMatch = false,
                            entryFee = entryFee,
                            prizePool = prizePool,
                            twoWinnersSplit = twoWinnersSplit,
                            hostPlayerId = playerId,
                            status = "WAITING",
                            players = listOf(ActiveRoomPlayer(0, playerId, playerName, preferredColor, false, if (isTeamUp) 0 else -1))
                        )
                        onMain { onResult(true, fallback, 0, "P2P_MQTT") }
                    }
                }
            } catch (_: Exception) {
                if (isCashMatch) {
                    onMain { onResult(false, null, 0, "Internet connection required for Real Cash matchmaking") }
                } else {
                    val code = "ONL${(100000..999999).random()}"
                    val fallback = ActiveRoomInfo(
                        roomCode = code,
                        mode = mode,
                        variant = variant,
                        maxPlayers = maxPlayers,
                        isTeamUp = isTeamUp,
                        isCashMatch = false,
                        entryFee = entryFee,
                        prizePool = prizePool,
                        twoWinnersSplit = twoWinnersSplit,
                        hostPlayerId = playerId,
                        status = "WAITING",
                        players = listOf(ActiveRoomPlayer(0, playerId, playerName, preferredColor, false, if (isTeamUp) 0 else -1))
                    )
                    onMain { onResult(true, fallback, 0, "P2P_MQTT") }
                }
            }
        }
    }

    fun createPrivateRoom(
        roomCode: String,
        playerId: String,
        playerName: String,
        maxPlayers: Int,
        variant: String = "CLASSIC",
        boardShape: String = "FOUR_PLAYER",
        isTeamUp: Boolean = false,
        entryFee: Int = 0,
        prizePool: Int = 0,
        isCashMatch: Boolean = false,
        cashEntryInr: Double = 0.0,
        cashPrizePoolInr: Double = 0.0,
        cashRakeInr: Double = 0.0,
        voiceChatEnabled: Boolean = true,
        onResult: (ok: Boolean, room: ActiveRoomInfo?, error: String) -> Unit
    ) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("action", "CREATE_PRIVATE")
                    put("roomCode", roomCode)
                    put("playerId", playerId)
                    put("playerName", playerName)
                    put("maxPlayers", maxPlayers)
                    put("variant", variant)
                    put("boardShape", boardShape)
                    put("isTeamUp", isTeamUp)
                    put("entryFee", entryFee)
                    put("prizePool", prizePool)
                    put("isCashMatch", isCashMatch)
                    put("cashEntryInr", cashEntryInr)
                    put("cashPrizePoolInr", cashPrizePoolInr)
                    put("cashRakeInr", cashRakeInr)
                    put("voiceChatEnabled", voiceChatEnabled)
                }
                val req = Request.Builder().url("$base/api/multiplayer/rooms").withBearer().post(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { resp ->
                    val txt = resp.body?.string() ?: ""
                    if (resp.isSuccessful) {
                        val rObj = JSONObject(txt).optJSONObject("room")
                        if (rObj != null) onMain { onResult(true, parseActiveRoom(rObj), "") }
                        else onMain { onResult(false, null, "Failed to create room") }
                    } else if (isCashMatch || resp.code == 409) {
                        val err = try { JSONObject(txt).optString("error", "Failed to create room") } catch (_: Exception) { "Failed to create room" }
                        onMain { onResult(false, null, err) }
                    } else {
                        val fallback = ActiveRoomInfo(
                            roomCode = roomCode.uppercase(),
                            mode = "FRIENDS",
                            variant = variant,
                            boardShape = boardShape,
                            maxPlayers = maxPlayers,
                            isTeamUp = isTeamUp,
                            isCashMatch = false,
                            entryFee = entryFee,
                            prizePool = prizePool,
                            voiceChatEnabled = voiceChatEnabled,
                            hostPlayerId = playerId,
                            status = "WAITING",
                            players = listOf(ActiveRoomPlayer(0, playerId, playerName, "BLUE", false, if (isTeamUp) 0 else -1))
                        )
                        onMain { onResult(true, fallback, "P2P_MQTT") }
                    }
                }
            } catch (_: Exception) {
                if (isCashMatch) {
                    onMain { onResult(false, null, "Internet connection required for Real Cash rooms") }
                } else {
                    val fallback = ActiveRoomInfo(
                        roomCode = roomCode.uppercase(),
                        mode = "FRIENDS",
                        variant = variant,
                        boardShape = boardShape,
                        maxPlayers = maxPlayers,
                        isTeamUp = isTeamUp,
                        isCashMatch = false,
                        entryFee = entryFee,
                        prizePool = prizePool,
                        voiceChatEnabled = voiceChatEnabled,
                        hostPlayerId = playerId,
                        status = "WAITING",
                        players = listOf(ActiveRoomPlayer(0, playerId, playerName, "BLUE", false, if (isTeamUp) 0 else -1))
                    )
                    onMain { onResult(true, fallback, "P2P_MQTT") }
                }
            }
        }
    }

    fun joinPrivateRoom(
        roomCode: String,
        playerId: String,
        playerName: String,
        onResult: (ok: Boolean, room: ActiveRoomInfo?, mySeatIndex: Int, error: String) -> Unit
    ) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("action", "JOIN_PRIVATE")
                    put("roomCode", roomCode.trim().uppercase())
                    put("playerId", playerId)
                    put("playerName", playerName)
                }
                val req = Request.Builder().url("$base/api/multiplayer/rooms").withBearer().post(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { resp ->
                    val txt = resp.body?.string() ?: ""
                    if (resp.isSuccessful) {
                        val root = JSONObject(txt)
                        val rObj = root.optJSONObject("room")
                        if (rObj != null) {
                            val parsed = parseActiveRoom(rObj)
                            val seat = root.optInt("mySeatIndex", 1)
                            onMain { onResult(true, parsed, seat, "") }
                        } else {
                            onMain { onResult(false, null, 0, "Room not found") }
                        }
                    } else {
                        val err = try { JSONObject(txt).optString("error", "Could not join room") } catch (_: Exception) { "Room not found" }
                        onMain { onResult(false, null, 0, err) }
                    }
                }
            } catch (_: Exception) {
                onMain { onResult(false, null, 0, "Network error — check internet connection") }
            }
        }
    }

    fun startPrivateRoom(
        roomCode: String,
        playerId: String = "",
        onResult: (ok: Boolean, room: ActiveRoomInfo?, error: String) -> Unit
    ) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("action", "START_ROOM")
                    put("roomCode", roomCode.trim().uppercase())
                    if (playerId.isNotBlank()) put("playerId", playerId)
                }
                val req = Request.Builder().url("$base/api/multiplayer/rooms").withBearer().post(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { resp ->
                    val txt = resp.body?.string() ?: ""
                    if (resp.isSuccessful) {
                        val rObj = JSONObject(txt).optJSONObject("room")
                        val parsed = rObj?.let { parseActiveRoom(it) }
                        onMain { onResult(true, parsed, "") }
                    } else {
                        val err = try { JSONObject(txt).optString("error", "Cannot start") } catch (_: Exception) { "Cannot start" }
                        onMain { onResult(false, null, err) }
                    }
                }
            } catch (_: Exception) {
                onMain { onResult(false, null, "Offline") }
            }
        }
    }

    fun leaveRoom(roomCode: String, playerId: String) {
        if (roomCode.isBlank()) return
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("action", "LEAVE_ROOM")
                    put("roomCode", roomCode.trim().uppercase())
                    put("playerId", playerId)
                }
                val req = Request.Builder().url("$base/api/multiplayer/rooms").withBearer().post(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().close()
            } catch (_: Exception) {
            }
        }
    }

    fun pollRoomByCode(roomCode: String, onLoaded: (ActiveRoomInfo?) -> Unit) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val req = Request.Builder().url("$base/api/multiplayer/rooms?roomCode=${enc(roomCode.trim().uppercase())}").get().build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val rObj = JSONObject(resp.body?.string() ?: "{}").optJSONObject("room")
                        val parsed = rObj?.let { parseActiveRoom(it) }
                        onMain { onLoaded(parsed) }
                    } else {
                        onMain { onLoaded(null) }
                    }
                }
            } catch (_: Exception) {
                onMain { onLoaded(null) }
            }
        }
    }

    fun publishLiveMatchToMongo(snapshotJson: String, roomCode: String = "") {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val snapObj = JSONObject(snapshotJson)
                val rc = roomCode.ifBlank { snapObj.optString("roomCode", "LOCAL_DEFAULT") }
                val body = JSONObject().apply {
                    put("roomCode", rc)
                    put("snapshot", snapObj)
                }
                val req = Request.Builder()
                    .url("$base/api/match/live")
                    .withBearer()
                    .post(body.toString().toRequestBody(jsonType))
                    .build()
                client.newCall(req).execute().close()
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Fast synchronous fetch of authoritative Room-Scoped Admin rigged dice & pending commands from MongoDB `/api/match/live`.
     */
    fun fetchLiveAdminControlsSync(roomCode: String = ""): LiveAdminControlState? {
        val base = _status.value.apiBaseUrl
        return try {
            val fastClient = client.newBuilder()
                .connectTimeout(1500, TimeUnit.MILLISECONDS)
                .readTimeout(1500, TimeUnit.MILLISECONDS)
                .build()
            val qs = if (roomCode.isNotBlank()) "?roomCode=${enc(roomCode)}" else ""
            val req = Request.Builder().url("$base/api/match/live$qs").header("Cache-Control", "no-cache").get().build()
            fastClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val root = JSONObject(resp.body?.string() ?: "{}")
                val diceObj = root.optJSONObject("adminDiceBySeat")
                val diceMap = mutableMapOf<Int, Int>()
                if (diceObj != null) {
                    val keys = diceObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val seat = k.toIntOrNull()
                        val v = diceObj.optInt(k, 0)
                        if (seat != null && v in 1..6) diceMap[seat] = v
                    }
                }
                val repArr = root.optJSONArray("adminRepeatSeats")
                val repSet = mutableSetOf<Int>()
                if (repArr != null) {
                    for (i in 0 until repArr.length()) repSet.add(repArr.optInt(i))
                }
                val cmdArr = root.optJSONArray("pendingCommands")
                val cmds = mutableListOf<Triple<String, String, String>>()
                if (cmdArr != null) {
                    for (i in 0 until cmdArr.length()) {
                        val co = cmdArr.getJSONObject(i)
                        val id = co.optString("id", "")
                        val cmd = co.optString("cmd", "")
                        val args = co.optString("args", "")
                        if (id.isNotBlank() && cmd.isNotBlank()) cmds.add(Triple(id, cmd, args))
                    }
                }
                LiveAdminControlState(diceMap, repSet, cmds)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun setAdminDiceInMongo(seatIndex: Int, value: Int, repeatLock: Boolean, roomCode: String = "") {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    if (roomCode.isNotBlank()) put("roomCode", roomCode)
                    put("action", "SET_PLAYER_DICE")
                    put("seatIndex", seatIndex)
                    put("value", value)
                    put("repeatLock", repeatLock)
                }
                val req = Request.Builder()
                    .url("$base/api/match/live")
                    .withAdminAuth()
                    .patch(body.toString().toRequestBody(jsonType))
                    .build()
                client.newCall(req).execute().close()
            } catch (_: Exception) {
            }
        }
    }

    fun clearAllAdminDiceInMongo(roomCode: String = "") {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    if (roomCode.isNotBlank()) put("roomCode", roomCode)
                    put("action", "CLEAR_ALL_DICE")
                }
                val req = Request.Builder()
                    .url("$base/api/match/live")
                    .withAdminAuth()
                    .patch(body.toString().toRequestBody(jsonType))
                    .build()
                client.newCall(req).execute().close()
            } catch (_: Exception) {
            }
        }
    }

    fun consumeAdminDiceSync(seatIndex: Int, roomCode: String = "") {
        val base = _status.value.apiBaseUrl
        try {
            val body = JSONObject().apply {
                if (roomCode.isNotBlank()) put("roomCode", roomCode)
                put("action", "CONSUME_DICE")
                put("seatIndex", seatIndex)
            }
            val req = Request.Builder()
                .url("$base/api/match/live")
                .withBearer()
                .patch(body.toString().toRequestBody(jsonType))
                .build()
            client.newCall(req).execute().close()
        } catch (_: Exception) {
        }
    }

    fun consumeAdminDiceInMongo(seatIndex: Int, roomCode: String = "") {
        scope.launch { consumeAdminDiceSync(seatIndex, roomCode) }
    }

    fun ackAdminCommandsInMongo(ids: List<String>, roomCode: String = "") {
        if (ids.isEmpty()) return
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val arr = JSONArray()
                ids.forEach { arr.put(it) }
                val body = JSONObject().apply {
                    if (roomCode.isNotBlank()) put("roomCode", roomCode)
                    put("action", "ACK_COMMANDS")
                    put("ids", arr)
                }
                val req = Request.Builder()
                    .url("$base/api/match/live")
                    .withBearer()
                    .patch(body.toString().toRequestBody(jsonType))
                    .build()
                client.newCall(req).execute().close()
            } catch (_: Exception) {
            }
        }
    }

    // ==================== AUTH, RECONNECT, ESCROW, SOCIAL, SUPPORT, TOURNAMENTS, WEEKLY ====================

    fun authAccount(
        action: String, // REGISTER | LOGIN | LINK_GUEST
        identifier: String,
        password: String,
        name: String,
        deviceId: String,
        oldPlayerId: String,
        profile: PlayerProfile,
        securityAnswer: String = "",
        onResult: (ok: Boolean, msg: String, authToken: String, playerObj: JSONObject?, appliedGrantIds: List<String>) -> Unit
    ) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("action", action)
                    put("identifier", identifier)
                    put("password", password)
                    put("name", name)
                    put("deviceId", deviceId)
                    if (oldPlayerId.isNotBlank()) put("oldPlayerId", oldPlayerId)
                    if (securityAnswer.isNotBlank()) put("securityAnswer", securityAnswer)
                }
                val req = Request.Builder().url("$base/api/auth").withBearer().post(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { resp ->
                    val txt = resp.body?.string() ?: "{}"
                    val root = try { JSONObject(txt) } catch (_: Exception) { JSONObject() }
                    if (resp.isSuccessful && root.optBoolean("ok", false)) {
                        val tok = root.optString("authToken", "")
                        if (tok.isNotBlank()) setAuthToken(tok)
                        val playerObj = root.optJSONObject("player")
                        val gids = parseJsonStringList(root.optJSONArray("appliedGrantIds"))
                        onMain { onResult(true, root.optString("message", "Success!"), tok, playerObj, gids) }
                    } else {
                        onMain { onResult(false, root.optString("error", "Auth failed (${resp.code})"), "", null, emptyList()) }
                    }
                }
            } catch (_: Exception) {
                onMain { onResult(false, "Network error — check internet connection", "", null, emptyList()) }
            }
        }
    }

    fun forgotPasswordMongo(
        identifier: String,
        securityAnswer: String,
        newPassword: String,
        onResult: (ok: Boolean, msg: String, authToken: String, playerObj: JSONObject?, appliedGrantIds: List<String>) -> Unit
    ) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("action", "FORGOT_PASSWORD")
                    put("identifier", identifier)
                    put("securityAnswer", securityAnswer)
                    put("newPassword", newPassword)
                }
                val req = Request.Builder().url("$base/api/auth").post(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { resp ->
                    val root = try { JSONObject(resp.body?.string() ?: "{}") } catch (_: Exception) { JSONObject() }
                    if (resp.isSuccessful && root.optBoolean("ok", false)) {
                        val tok = root.optString("authToken", "")
                        if (tok.isNotBlank()) setAuthToken(tok)
                        val playerObj = root.optJSONObject("player")
                        val gids = parseJsonStringList(root.optJSONArray("appliedGrantIds"))
                        onMain { onResult(true, root.optString("message", "Password reset!"), tok, playerObj, gids) }
                    } else {
                        onMain { onResult(false, root.optString("error", "Reset failed"), "", null, emptyList()) }
                    }
                }
            } catch (_: Exception) {
                onMain { onResult(false, "Network error", "", null, emptyList()) }
            }
        }
    }

    fun changePasswordMongo(
        identifier: String,
        oldPassword: String,
        newPassword: String,
        onResult: (ok: Boolean, msg: String, newToken: String) -> Unit
    ) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("action", "CHANGE_PASSWORD")
                    put("identifier", identifier)
                    put("oldPassword", oldPassword)
                    put("newPassword", newPassword)
                    if (sessionAuthToken.isNotBlank()) put("authToken", sessionAuthToken)
                }
                val req = Request.Builder().url("$base/api/auth").withBearer().post(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { resp ->
                    val root = try { JSONObject(resp.body?.string() ?: "{}") } catch (_: Exception) { JSONObject() }
                    if (resp.isSuccessful && root.optBoolean("ok", false)) {
                        val tok = root.optString("authToken", "")
                        if (tok.isNotBlank()) setAuthToken(tok)
                        onMain { onResult(true, root.optString("message", "Password changed!"), tok) }
                    } else {
                        onMain { onResult(false, root.optString("error", "Failed to change password"), "") }
                    }
                }
            } catch (_: Exception) {
                onMain { onResult(false, "Network error", "") }
            }
        }
    }

    fun saveMatchRecoveryToMongo(roomCode: String, playerId: String, seatIndex: Int, launchJson: String, stateJson: String, active: Boolean = true) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("roomCode", roomCode)
                    put("playerId", playerId)
                    put("seatIndex", seatIndex)
                    put("launchConfigJson", launchJson)
                    put("matchStateJson", stateJson)
                    put("active", active)
                }
                val req = Request.Builder().url("$base/api/match/reconnect").withBearer().post(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().close()
            } catch (_: Exception) {
            }
        }
    }

    fun checkMatchRecoveryFromMongo(playerId: String, onLoaded: (MatchRecoveryPayload?) -> Unit) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val req = Request.Builder().url("$base/api/match/reconnect?playerId=${enc(playerId)}").withBearer().header("Cache-Control", "no-cache").get().build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val rec = JSONObject(resp.body?.string() ?: "{}").optJSONObject("recovery")
                        if (rec != null && rec.optString("launchConfigJson").isNotBlank() && rec.optString("matchStateJson").isNotBlank()) {
                            val disc = mutableListOf<Int>()
                            rec.optJSONArray("disconnectedSeats")?.let { arr ->
                                for (i in 0 until arr.length()) disc.add(arr.optInt(i))
                            }
                            val payload = MatchRecoveryPayload(
                                roomCode = rec.optString("roomCode"),
                                launchConfigJson = rec.optString("launchConfigJson"),
                                matchStateJson = rec.optString("matchStateJson"),
                                disconnectedSeats = disc
                            )
                            onMain { onLoaded(payload) }
                        } else onMain { onLoaded(null) }
                    } else onMain { onLoaded(null) }
                }
            } catch (_: Exception) {
                onMain { onLoaded(null) }
            }
        }
    }

    fun lockCashEscrowInMongo(
        playerId: String,
        playerName: String,
        roomCode: String,
        entryInr: Double,
        prizePoolInr: Double,
        rakeInr: Double,
        gameType: String,
        maxPlayers: Int = 2,
        onResult: (ok: Boolean, escrowId: String, wallet: ServerWalletSync?, error: String) -> Unit
    ) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("playerId", playerId)
                    put("playerName", playerName)
                    put("roomCode", roomCode)
                    put("entryInr", entryInr)
                    put("maxPlayers", maxPlayers)
                    put("prizePoolInr", prizePoolInr)
                    put("rakeInr", rakeInr)
                    put("gameType", gameType)
                }
                val req = Request.Builder().url("$base/api/rmg/escrow").withBearer().post(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { resp ->
                    val root = try { JSONObject(resp.body?.string() ?: "{}") } catch (_: Exception) { JSONObject() }
                    if (resp.isSuccessful && root.optBoolean("ok", false)) {
                        val escId = root.optJSONObject("escrow")?.optString("escrowId", "") ?: ""
                        val wallet = root.optJSONObject("player")?.let { parseServerWalletFromPlayer(it) }
                        onMain { onResult(true, escId, wallet, "") }
                    } else {
                        onMain { onResult(false, "", null, root.optString("error", "Escrow lock failed")) }
                    }
                }
            } catch (_: Exception) {
                onMain { onResult(false, "", null, "Internet required to lock Real Cash escrow") }
            }
        }
    }

    fun settleCashEscrowInMongo(
        escrowId: String,
        roomCode: String,
        playerId: String,
        won: Boolean,
        payoutInr: Double,
        onDone: ((ok: Boolean, wallet: ServerWalletSync?) -> Unit)? = null
    ) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("action", "SETTLE")
                    put("escrowId", escrowId)
                    put("roomCode", roomCode)
                    put("playerId", playerId)
                    put("won", won)
                    put("payoutInr", payoutInr)
                }
                val req = Request.Builder().url("$base/api/rmg/escrow").withBearer().patch(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { resp ->
                    val root = try { JSONObject(resp.body?.string() ?: "{}") } catch (_: Exception) { JSONObject() }
                    val ok = resp.isSuccessful && root.optBoolean("ok", false)
                    val wallet = root.optJSONObject("player")?.let { parseServerWalletFromPlayer(it) }
                    if (onDone != null) onMain { onDone(ok, wallet) }
                }
            } catch (_: Exception) {
                if (onDone != null) onMain { onDone(false, null) }
            }
        }
    }

    fun fetchSocialFromMongo(
        playerId: String,
        search: String = "",
        onLoaded: (friends: List<FriendEntry>, incoming: List<FriendEntry>, searchRes: List<SocialSearchUser>) -> Unit
    ) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val qs = "playerId=${enc(playerId)}" + if (search.isNotBlank()) "&search=${enc(search)}" else ""
                val req = Request.Builder().url("$base/api/social?$qs").withBearer().header("Cache-Control", "no-cache").get().build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val root = JSONObject(resp.body?.string() ?: "{}")
                        fun parseFriends(key: String): List<FriendEntry> {
                            val list = mutableListOf<FriendEntry>()
                            val arr = root.optJSONArray(key) ?: return list
                            for (i in 0 until arr.length()) {
                                val o = arr.getJSONObject(i)
                                list.add(
                                    FriendEntry(
                                        id = o.optString("playerId", o.optString("id")),
                                        name = o.optString("name", "Player"),
                                        avatarEmoji = o.optString("avatarEmoji", "🤴"),
                                        level = o.optInt("level", 1),
                                        online = o.optBoolean("online", false),
                                        lastMessage = o.optString("lastMessage", ""),
                                        userCode = o.optString("userCode", ""),
                                        status = o.optString("status", "ACCEPTED")
                                    )
                                )
                            }
                            return list
                        }
                        val found = mutableListOf<SocialSearchUser>()
                        root.optJSONArray("searchResults")?.let { arr ->
                            for (i in 0 until arr.length()) {
                                val o = arr.getJSONObject(i)
                                found.add(
                                    SocialSearchUser(
                                        playerId = o.optString("playerId"),
                                        userCode = o.optString("userCode"),
                                        name = o.optString("name"),
                                        level = o.optInt("level", 1),
                                        gamesWon = o.optInt("gamesWon", 0),
                                        online = o.optBoolean("online", false)
                                    )
                                )
                            }
                        }
                        val f = parseFriends("friends")
                        val inc = parseFriends("incomingRequests")
                        onMain { onLoaded(f, inc, found) }
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    fun sendFriendRequestMongo(fromId: String, target: String, onDone: (Boolean, String) -> Unit) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("action", "SEND_REQUEST")
                    put("fromId", fromId)
                    put("target", target)
                }
                val req = Request.Builder().url("$base/api/social").withBearer().post(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { resp ->
                    val root = try { JSONObject(resp.body?.string() ?: "{}") } catch (_: Exception) { JSONObject() }
                    if (resp.isSuccessful && root.optBoolean("ok", false)) onMain { onDone(true, root.optString("message", "Sent!")) }
                    else onMain { onDone(false, root.optString("error", "Player not found")) }
                }
            } catch (_: Exception) { onMain { onDone(false, "Offline") } }
        }
    }

    fun respondFriendRequestMongo(playerId: String, peerId: String, accept: Boolean, onDone: (Boolean) -> Unit) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("action", if (accept) "ACCEPT_REQUEST" else "REJECT_REQUEST")
                    put("playerId", playerId)
                    put("peerId", peerId)
                }
                val req = Request.Builder().url("$base/api/social").withBearer().patch(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { val ok = it.isSuccessful; onMain { onDone(ok) } }
            } catch (_: Exception) { onMain { onDone(false) } }
        }
    }

    fun fetchChatThreadMongo(playerId: String, peerId: String, onLoaded: (List<ChatMsg>) -> Unit) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val req = Request.Builder()
                    .url("$base/api/social?playerId=${enc(playerId)}&peerId=${enc(peerId)}")
                    .withBearer()
                    .header("Cache-Control", "no-cache")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val arr = JSONObject(resp.body?.string() ?: "{}").optJSONArray("messages") ?: return@use
                        val list = mutableListOf<ChatMsg>()
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            list.add(
                                ChatMsg(
                                    id = o.optString("msgId", "$i"),
                                    sender = o.optString("fromName", "Player"),
                                    isMe = o.optString("fromId").equals(playerId, true),
                                    text = o.optString("text", ""),
                                    timeLabel = o.optString("createdAt", "").take(16).replace("T", " "),
                                    inviteRoomCode = o.optString("inviteRoomCode", ""),
                                    inviteModeLabel = o.optString("inviteModeLabel", "")
                                )
                            )
                        }
                        onMain { onLoaded(list) }
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    fun sendChatMsgMongo(
        fromId: String,
        fromName: String,
        toId: String,
        text: String,
        inviteRoomCode: String = "",
        inviteModeLabel: String = "",
        onDone: (Boolean) -> Unit
    ) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("action", "SEND_MESSAGE")
                    put("fromId", fromId)
                    put("fromName", fromName)
                    put("toId", toId)
                    put("text", text)
                    if (inviteRoomCode.isNotBlank()) put("inviteRoomCode", inviteRoomCode)
                    if (inviteModeLabel.isNotBlank()) put("inviteModeLabel", inviteModeLabel)
                }
                val req = Request.Builder().url("$base/api/social").withBearer().post(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { val ok = it.isSuccessful; onMain { onDone(ok) } }
            } catch (_: Exception) { onMain { onDone(false) } }
        }
    }

    fun fetchSupportTicketsMongo(playerId: String, onLoaded: (List<SupportTicketItem>) -> Unit) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val req = Request.Builder().url("$base/api/support?playerId=${enc(playerId)}").withBearer().header("Cache-Control", "no-cache").get().build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val arr = JSONObject(resp.body?.string() ?: "{}").optJSONArray("tickets") ?: return@use
                        val list = mutableListOf<SupportTicketItem>()
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            val msgs = mutableListOf<SupportTicketMsg>()
                            o.optJSONArray("messages")?.let { mArr ->
                                for (j in 0 until mArr.length()) {
                                    val mo = mArr.getJSONObject(j)
                                    msgs.add(
                                        SupportTicketMsg(
                                            sender = mo.optString("sender", "PLAYER"),
                                            senderName = mo.optString("senderName", "Player"),
                                            text = mo.optString("text", ""),
                                            createdAt = mo.optString("createdAt", "").take(16).replace("T", " ")
                                        )
                                    )
                                }
                            }
                            list.add(
                                SupportTicketItem(
                                    ticketId = o.optString("ticketId"),
                                    category = o.optString("category", "OTHER"),
                                    refCode = o.optString("refCode", ""),
                                    subject = o.optString("subject", "Help"),
                                    status = o.optString("status", "OPEN"),
                                    refundedInr = o.optDouble("refundedInr", 0.0),
                                    messages = msgs
                                )
                            )
                        }
                        onMain { onLoaded(list) }
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    fun createSupportTicketMongo(
        playerId: String,
        playerName: String,
        category: String,
        refCode: String,
        subject: String,
        message: String,
        onDone: (Boolean, String) -> Unit
    ) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("playerId", playerId)
                    put("playerName", playerName)
                    put("category", category)
                    put("refCode", refCode)
                    put("subject", subject)
                    put("message", message)
                }
                val req = Request.Builder().url("$base/api/support").withBearer().post(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { resp ->
                    val root = try { JSONObject(resp.body?.string() ?: "{}") } catch (_: Exception) { JSONObject() }
                    if (resp.isSuccessful && root.optBoolean("ok", false)) {
                        onMain { onDone(true, "🎧 Ticket ${root.optJSONObject("ticket")?.optString("ticketId")} Created!") }
                    } else onMain { onDone(false, root.optString("error", "Failed to create ticket")) }
                }
            } catch (_: Exception) { onMain { onDone(false, "Offline") } }
        }
    }

    fun replySupportTicketMongo(ticketId: String, text: String, playerId: String = "", onDone: (Boolean) -> Unit) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("ticketId", ticketId)
                    put("action", "REPLY")
                    put("sender", "PLAYER")
                    if (playerId.isNotBlank()) put("playerId", playerId)
                    put("text", text)
                }
                val req = Request.Builder().url("$base/api/support").withBearer().patch(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { val ok = it.isSuccessful; onMain { onDone(ok) } }
            } catch (_: Exception) { onMain { onDone(false) } }
        }
    }

    fun fetchScheduledTournamentsMongo(myPlayerId: String, onLoaded: (List<ScheduledTournamentItem>) -> Unit) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val req = Request.Builder().url("$base/api/tournaments").header("Cache-Control", "no-cache").get().build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val arr = JSONObject(resp.body?.string() ?: "{}").optJSONArray("tournaments") ?: return@use
                        val list = mutableListOf<ScheduledTournamentItem>()
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            val pNames = mutableListOf<String>()
                            var joined = false
                            o.optJSONArray("participants")?.let { pArr ->
                                for (j in 0 until pArr.length()) {
                                    val po = pArr.getJSONObject(j)
                                    pNames.add(po.optString("playerName", "Player"))
                                    if (po.optString("playerId").equals(myPlayerId, true)) joined = true
                                }
                            }
                            list.add(
                                ScheduledTournamentItem(
                                    tournamentId = o.optString("tournamentId"),
                                    title = o.optString("title", "Royal Cup"),
                                    variant = o.optString("variant", "SUPREME"),
                                    isCash = o.optBoolean("isCash", false),
                                    entryInr = o.optInt("entryInr", 0),
                                    maxPlayers = o.optInt("maxPlayers", 4),
                                    prizePoolInr = o.optInt("prizePoolInr", 0),
                                    prizePoolCoins = o.optInt("prizePoolCoins", 10000),
                                    roomCode = o.optString("roomCode", ""),
                                    status = o.optString("status", "OPEN"),
                                    startsAtIso = o.optString("startsAt", "").take(16).replace("T", " "),
                                    participantsCount = pNames.size,
                                    isRegisteredByMe = joined,
                                    participantNames = pNames
                                )
                            )
                        }
                        onMain { onLoaded(list) }
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    fun joinScheduledTournamentMongo(tournamentId: String, playerId: String, playerName: String, onDone: (Boolean, String, String) -> Unit) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("action", "JOIN")
                    put("tournamentId", tournamentId)
                    put("playerId", playerId)
                    put("playerName", playerName)
                }
                val req = Request.Builder().url("$base/api/tournaments").withBearer().post(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { resp ->
                    val root = try { JSONObject(resp.body?.string() ?: "{}") } catch (_: Exception) { JSONObject() }
                    if (resp.isSuccessful && root.optBoolean("ok", false)) {
                        val rc = root.optJSONObject("tournament")?.optString("roomCode", "") ?: ""
                        onMain { onDone(true, root.optString("message", "Registered!"), rc) }
                    } else onMain { onDone(false, root.optString("error", "Could not join"), "") }
                }
            } catch (_: Exception) { onMain { onDone(false, "Offline", "") } }
        }
    }

    fun fetchWeeklyLeaderboardMongo(playerId: String, onLoaded: (List<WeeklyLeaderboardEntry>, String, Int, Double) -> Unit) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val req = Request.Builder().url("$base/api/leaderboard/weekly?playerId=${enc(playerId)}").header("Cache-Control", "no-cache").get().build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val root = JSONObject(resp.body?.string() ?: "{}")
                        val list = mutableListOf<WeeklyLeaderboardEntry>()
                        root.optJSONArray("leaderboard")?.let { arr ->
                            for (i in 0 until arr.length()) {
                                val o = arr.getJSONObject(i)
                                list.add(
                                    WeeklyLeaderboardEntry(
                                        rank = o.optInt("rank", i + 1),
                                        playerId = o.optString("playerId"),
                                        userCode = o.optString("userCode"),
                                        name = o.optString("name"),
                                        country = o.optString("country", "IN"),
                                        wins = o.optInt("wins", 0),
                                        weeklyWins = o.optInt("weeklyWins", 0),
                                        coins = o.optInt("coins", 0),
                                        vipTier = o.optString("vipTier", "BRONZE"),
                                        vipCashbackPct = o.optInt("vipCashbackPct", 0),
                                        prizeInr = o.optInt("prizeInr", 0),
                                        prizeCoins = o.optInt("prizeCoins", 0)
                                    )
                                )
                            }
                        }
                        val vipObj = root.optJSONObject("myVip")
                        val tier = vipObj?.optString("tier", "BRONZE") ?: "BRONZE"
                        val cb = vipObj?.optInt("cashbackPct", 0) ?: 0
                        val wager = vipObj?.optDouble("lifetimeWagerInr", 0.0) ?: 0.0
                        onMain { onLoaded(list, tier, cb, wager) }
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    // ==================== ENTERPRISE APIs: SCRATCH CARDS, LIFAFA, CLUBS, AFFILIATE ====================

    fun fetchRewardsMongo(playerId: String, onLoaded: (List<ScratchCardItem>, List<LifafaItem>) -> Unit) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val req = Request.Builder().url("$base/api/rewards?playerId=${enc(playerId)}").withBearer().header("Cache-Control", "no-cache").get().build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val root = JSONObject(resp.body?.string() ?: "{}")
                        val cards = mutableListOf<ScratchCardItem>()
                        root.optJSONArray("scratchCards")?.let { arr ->
                            for (i in 0 until arr.length()) {
                                val o = arr.getJSONObject(i)
                                cards.add(
                                    ScratchCardItem(
                                        cardId = o.optString("cardId"),
                                        reason = o.optString("reason", "Royal Reward"),
                                        rewardType = o.optString("rewardType", "CASH_BONUS"),
                                        amount = o.optInt("amount", 10),
                                        scratched = o.optBoolean("scratched", false)
                                    )
                                )
                            }
                        }
                        val lfs = mutableListOf<LifafaItem>()
                        root.optJSONArray("lifafas")?.let { arr ->
                            for (i in 0 until arr.length()) {
                                val o = arr.getJSONObject(i)
                                lfs.add(
                                    LifafaItem(
                                        code = o.optString("code"),
                                        creatorName = o.optString("creatorName", "Admin"),
                                        rewardType = o.optString("rewardType", "CASH_BONUS"),
                                        totalAmount = o.optInt("totalAmount", 100),
                                        perClaim = o.optInt("perClaim", 20),
                                        maxClaims = o.optInt("maxClaims", 5),
                                        claimedCount = o.optInt("claimedCount", 0),
                                        claimedByMe = o.optBoolean("claimedByMe", false),
                                        note = o.optString("note", "Lucky Lifafa")
                                    )
                                )
                            }
                        }
                        onMain { onLoaded(cards, lfs) }
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    fun issueScratchCardMongo(
        playerId: String,
        playerName: String,
        reason: String,
        onDone: ((Boolean, String) -> Unit)? = null
    ) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("action", "ISSUE_SCRATCH")
                    put("playerId", playerId)
                    put("playerName", playerName)
                    put("reason", reason)
                }
                val req = Request.Builder().url("$base/api/rewards").withBearer().post(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { resp ->
                    val root = try { JSONObject(resp.body?.string() ?: "{}") } catch (_: Exception) { JSONObject() }
                    val ok = resp.isSuccessful && root.optBoolean("ok", false)
                    val msg = if (ok) "🎟️ Scratch card unlocked!" else root.optString("error", "Could not issue scratch card")
                    if (onDone != null) onMain { onDone(ok, msg) }
                }
            } catch (_: Exception) {
                if (onDone != null) onMain { onDone(false, "Offline") }
            }
        }
    }

    fun claimScratchCardMongo(cardId: String, playerId: String, onDone: (Boolean, String, Int, String) -> Unit) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("action", "CLAIM_SCRATCH")
                    put("cardId", cardId)
                    put("playerId", playerId)
                }
                val req = Request.Builder().url("$base/api/rewards").withBearer().post(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { resp ->
                    val root = try { JSONObject(resp.body?.string() ?: "{}") } catch (_: Exception) { JSONObject() }
                    if (resp.isSuccessful && root.optBoolean("ok", false)) {
                        val c = root.optJSONObject("card")
                        val rType = c?.optString("rewardType", "CASH_BONUS") ?: "CASH_BONUS"
                        val amt = c?.optInt("amount", 0) ?: 0
                        val grantId = root.optString("grantId", "")
                        onMain { onDone(true, rType, amt, grantId) }
                    } else onMain { onDone(false, root.optString("error", "Already claimed"), 0, "") }
                }
            } catch (_: Exception) { onMain { onDone(false, "Offline", 0, "") } }
        }
    }

    fun createLifafaMongo(creatorId: String, creatorName: String, rewardType: String, totalAmount: Int, maxClaims: Int, note: String, onDone: (Boolean, String) -> Unit) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("action", "CREATE_LIFAFA")
                    put("creatorId", creatorId)
                    put("creatorName", creatorName)
                    put("rewardType", rewardType)
                    put("totalAmount", totalAmount)
                    put("maxClaims", maxClaims)
                    put("note", note)
                }
                val req = Request.Builder().url("$base/api/rewards").withBearer().post(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { resp ->
                    val root = try { JSONObject(resp.body?.string() ?: "{}") } catch (_: Exception) { JSONObject() }
                    if (resp.isSuccessful && root.optBoolean("ok", false)) {
                        onMain { onDone(true, "🧧 Lifafa ${root.optJSONObject("lifafa")?.optString("code")} Dropped!") }
                    } else onMain { onDone(false, root.optString("error", "Failed")) }
                }
            } catch (_: Exception) { onMain { onDone(false, "Offline") } }
        }
    }

    fun claimLifafaMongo(code: String, playerId: String, playerName: String, onDone: (Boolean, String, String, Int, String) -> Unit) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("action", "CLAIM_LIFAFA")
                    put("code", code)
                    put("playerId", playerId)
                    put("playerName", playerName)
                }
                val req = Request.Builder().url("$base/api/rewards").withBearer().post(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { resp ->
                    val root = try { JSONObject(resp.body?.string() ?: "{}") } catch (_: Exception) { JSONObject() }
                    if (resp.isSuccessful && root.optBoolean("ok", false)) {
                        val msg = root.optString("message", "Claimed!")
                        val rType = root.optString("rewardType", "CASH_BONUS")
                        val amt = root.optInt("amount", 0)
                        val grantId = root.optString("grantId", "")
                        onMain { onDone(true, msg, rType, amt, grantId) }
                    } else onMain { onDone(false, root.optString("error", "Invalid Lifafa"), "", 0, "") }
                }
            } catch (_: Exception) { onMain { onDone(false, "Offline", "", 0, "") } }
        }
    }

    fun fetchClubsMongo(playerId: String, onLoaded: (List<ClubItem>, ClubItem?, List<ClubChatMsg>) -> Unit) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val req = Request.Builder().url("$base/api/clubs?playerId=${enc(playerId)}").withBearer().header("Cache-Control", "no-cache").get().build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val root = JSONObject(resp.body?.string() ?: "{}")
                        fun parseClub(o: JSONObject): ClubItem {
                            val mems = mutableListOf<ClubMemberItem>()
                            o.optJSONArray("members")?.let { arr ->
                                for (j in 0 until arr.length()) {
                                    val mo = arr.getJSONObject(j)
                                    mems.add(ClubMemberItem(mo.optString("playerId"), mo.optString("playerName"), mo.optString("role", "MEMBER"), mo.optInt("contribution", 0)))
                                }
                            }
                            return ClubItem(
                                clubId = o.optString("clubId"),
                                name = o.optString("name"),
                                tag = o.optString("tag"),
                                emblem = o.optString("emblem", "👑"),
                                leaderName = o.optString("leaderName"),
                                warPoints = o.optInt("warPoints", 0),
                                maxMembers = o.optInt("maxMembers", 30),
                                members = mems
                            )
                        }
                        val all = mutableListOf<ClubItem>()
                        root.optJSONArray("clubs")?.let { arr -> for (i in 0 until arr.length()) all.add(parseClub(arr.getJSONObject(i))) }
                        val mine = root.optJSONObject("myClub")?.let { parseClub(it) }
                        val msgs = mutableListOf<ClubChatMsg>()
                        root.optJSONArray("myClubMessages")?.let { arr ->
                            for (i in 0 until arr.length()) {
                                val mo = arr.getJSONObject(i)
                                msgs.add(ClubChatMsg(mo.optString("msgId"), mo.optString("playerName"), mo.optString("text"), mo.optString("createdAt").take(16).replace("T", " ")))
                            }
                        }
                        onMain { onLoaded(all, mine, msgs) }
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    fun clubActionMongo(payload: JSONObject, onDone: (Boolean, String) -> Unit) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val req = Request.Builder().url("$base/api/clubs").withBearer().post(payload.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { resp ->
                    val root = try { JSONObject(resp.body?.string() ?: "{}") } catch (_: Exception) { JSONObject() }
                    if (resp.isSuccessful && root.optBoolean("ok", false)) onMain { onDone(true, root.optString("message", "Done!")) }
                    else onMain { onDone(false, root.optString("error", "Club action failed")) }
                }
            } catch (_: Exception) { onMain { onDone(false, "Offline") } }
        }
    }

    fun fetchAffiliateMongo(playerId: String, onLoaded: (AffiliateStats) -> Unit) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val req = Request.Builder().url("$base/api/affiliate?playerId=${enc(playerId)}").withBearer().header("Cache-Control", "no-cache").get().build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val ag = JSONObject(resp.body?.string() ?: "{}").optJSONObject("agent") ?: return@use
                        val logs = mutableListOf<String>()
                        ag.optJSONArray("commissions")?.let { arr ->
                            for (i in 0 until arr.length()) {
                                val co = arr.getJSONObject(i)
                                logs.add("${co.optString("fromPlayerName")} (${co.optString("roomCode")}): +₹${co.optDouble("commissionInr", 0.0)} (${co.optInt("ratePct", 15)}%)")
                            }
                        }
                        val stats = AffiliateStats(
                            referralCode = ag.optString("referralCode"),
                            commissionRatePct = ag.optInt("commissionRatePct", 15),
                            totalEarnedInr = ag.optDouble("totalEarnedInr", 0.0),
                            claimableInr = ag.optDouble("claimableInr", 0.0),
                            referredCount = ag.optInt("referredCount", 0),
                            recentLogs = logs
                        )
                        onMain { onLoaded(stats) }
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    fun claimAffiliateCommissionMongo(playerId: String, onDone: (Boolean, String, Double) -> Unit) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("action", "CLAIM_TO_WINNINGS")
                    put("playerId", playerId)
                }
                val req = Request.Builder().url("$base/api/affiliate").withBearer().post(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { resp ->
                    val root = try { JSONObject(resp.body?.string() ?: "{}") } catch (_: Exception) { JSONObject() }
                    if (resp.isSuccessful && root.optBoolean("ok", false)) {
                        onMain { onDone(true, root.optString("message", "Claimed!"), root.optDouble("claimedInr", 0.0)) }
                    } else onMain { onDone(false, root.optString("error", "Cannot claim"), 0.0) }
                }
            } catch (_: Exception) { onMain { onDone(false, "Offline", 0.0) } }
        }
    }

    fun publishRoomHeartbeat(roomCode: String, snapshotJson: String?, finished: Boolean = false, playerId: String = "") {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("action", "HEARTBEAT_STATE")
                    put("roomCode", roomCode.trim().uppercase())
                    if (playerId.isNotBlank()) put("playerId", playerId)
                    if (snapshotJson != null) put("snapshot", JSONObject(snapshotJson))
                    put("finished", finished)
                }
                val req = Request.Builder().url("$base/api/multiplayer/rooms").withBearer().post(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().close()
            } catch (_: Exception) {
            }
        }
    }

    fun cancelAll() {
        scope.cancel()
    }

    private fun parseActiveRoom(o: JSONObject): ActiveRoomInfo {
        val pArr = o.optJSONArray("players")
        val players = mutableListOf<ActiveRoomPlayer>()
        if (pArr != null) {
            for (i in 0 until pArr.length()) {
                val po = pArr.getJSONObject(i)
                players.add(
                    ActiveRoomPlayer(
                        seatIndex = po.optInt("seatIndex", i),
                        playerId = po.optString("playerId", ""),
                        name = po.optString("name", "Player ${i + 1}"),
                        colorName = po.optString("color", "BLUE"),
                        isBot = po.optBoolean("isBot", false),
                        teamId = po.optInt("teamId", -1)
                    )
                )
            }
        }
        val snapObj = o.optJSONObject("liveSnapshot")
        val snap = if (snapObj != null) {
            try { gson.fromJson(snapObj.toString(), LiveMatchSnapshot::class.java) } catch (_: Exception) { null }
        } else null
        return ActiveRoomInfo(
            roomCode = o.optString("roomCode", ""),
            mode = o.optString("mode", "ONLINE"),
            variant = o.optString("variant", "CLASSIC"),
            boardShape = o.optString("boardShape", "FOUR_PLAYER"),
            maxPlayers = o.optInt("maxPlayers", 2),
            isTeamUp = o.optBoolean("isTeamUp", false),
            isCashMatch = o.optBoolean("isCashMatch", false),
            entryFee = o.optInt("entryFee", 0),
            prizePool = o.optInt("prizePool", 0),
            cashEntryInr = o.optDouble("cashEntryInr", 0.0),
            cashPrizePoolInr = o.optDouble("cashPrizePoolInr", 0.0),
            cashRakeInr = o.optDouble("cashRakeInr", 0.0),
            twoWinnersSplit = o.optBoolean("twoWinnersSplit", false),
            voiceChatEnabled = o.optBoolean("voiceChatEnabled", false),
            hostPlayerId = o.optString("hostPlayerId", ""),
            status = o.optString("status", "WAITING"),
            players = players,
            liveSnapshot = snap
        )
    }
}
