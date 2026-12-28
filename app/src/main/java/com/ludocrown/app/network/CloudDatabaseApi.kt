package com.ludocrown.app.network

import android.content.Context
import com.google.gson.Gson
import com.ludocrown.app.data.*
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

    fun setAuthToken(token: String) {
        sessionAuthToken = token.trim()
    }

    private fun Request.Builder.withBearer(): Request.Builder {
        val tok = sessionAuthToken
        if (tok.isNotBlank()) header("Authorization", "Bearer $tok")
        return this
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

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

    fun syncPlayerToMongo(
        profile: PlayerProfile,
        appliedGrantIds: List<String> = emptyList(),
        deviceId: String = "",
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
                    put("cashDeposit", profile.cashDeposit)
                    put("cashWinnings", profile.cashWinnings)
                    put("cashBonus", profile.cashBonus)
                    put("kycStatus", profile.kycStatus)
                    put("referralCode", profile.referralCode)
                    put("dailyDepositLimitInr", profile.dailyDepositLimitInr)
                    if (appliedGrantIds.isNotEmpty()) {
                        val arr = org.json.JSONArray()
                        appliedGrantIds.forEach { arr.put(it) }
                        put("alreadyAppliedGrantIds", arr)
                    }
                }
                val req = Request.Builder()
                    .url("$base/api/players/sync")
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
                        onAuthoritative?.invoke(
                            ServerWalletSync(
                                coins = pl.optInt("coins", profile.coins),
                                diamonds = pl.optInt("diamonds", profile.diamonds),
                                noAds = pl.optBoolean("noAds", profile.noAds),
                                kingPass = pl.optBoolean("kingPassActive", profile.kingPassActive),
                                cashDeposit = if (pl.has("cashDeposit")) pl.optDouble("cashDeposit", profile.cashDeposit) else profile.cashDeposit,
                                cashWinnings = if (pl.has("cashWinnings")) pl.optDouble("cashWinnings", profile.cashWinnings) else profile.cashWinnings,
                                cashBonus = if (pl.has("cashBonus")) pl.optDouble("cashBonus", profile.cashBonus) else profile.cashBonus,
                                kycStatus = pl.optString("kycStatus", profile.kycStatus),
                                referralCode = pl.optString("referralCode", profile.referralCode),
                                banned = pl.optBoolean("banned", false),
                                muted = pl.optBoolean("muted", false),
                                userCode = pl.optString("userCode", profile.userCode),
                                vipTier = pl.optString("vipTier", profile.vipTier),
                                vipCashbackPct = pl.optInt("vipCashbackPct", profile.vipCashbackPct),
                                claimedGrants = claimed
                            )
                        )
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
                        onLoaded(list)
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
                    .patch(body.toString().toRequestBody(jsonType))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val txt = resp.body?.string() ?: "{}"
                    if (resp.isSuccessful) {
                        val gid = JSONObject(txt).optJSONObject("grant")?.optString("grantId", "") ?: ""
                        onDone(true, gid)
                    } else {
                        onDone(false, "")
                    }
                }
            } catch (_: Exception) {
                onDone(false, "")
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
                    .patch(body.toString().toRequestBody(jsonType))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val txt = resp.body?.string() ?: "{}"
                    val root = JSONObject(txt)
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
                        onDone(true, gid, summary, "")
                    } else {
                        onDone(false, "", null, root.optString("error", "Failed to update wallet"))
                    }
                }
            } catch (e: Exception) {
                onDone(false, "", null, e.message ?: "Network error")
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
                val logArr = org.json.JSONArray()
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
                val req = Request.Builder()
                    .url("$base/api/admin/config?t=${System.currentTimeMillis()}")
                    .header("Cache-Control", "no-cache")
                    .get()
                    .build()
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

    fun saveAdminConfigToMongo(
        cfg: AdminLiveConfig,
        action: String,
        details: String,
        onConfirmedJson: ((String) -> Unit)? = null
    ) {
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
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful && onConfirmedJson != null) {
                        val txt = resp.body?.string() ?: return@use
                        val cfgObj = JSONObject(txt).optJSONObject("config") ?: return@use
                        onConfirmedJson(cfgObj.toString())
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
                        onLoaded(list)
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    // ==================== REAL MONEY GAMING (RMG v5.0) MONGO APIs ====================

    fun submitDeposit(
        playerId: String,
        playerName: String,
        amountInr: Int,
        utrNumber: String,
        upiApp: String,
        isTestTopup: Boolean,
        onResult: (ok: Boolean, msg: String, autoApproved: Boolean, reqItem: DepositReqItem?) -> Unit
    ) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("playerId", playerId)
                    put("playerName", playerName)
                    put("amountInr", amountInr)
                    put("utrNumber", utrNumber)
                    put("upiApp", upiApp)
                    put("isTestTopup", isTestTopup)
                }
                val req = Request.Builder()
                    .url("$base/api/rmg/deposits")
                    .post(body.toString().toRequestBody(jsonType))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val txt = resp.body?.string() ?: ""
                    if (resp.isSuccessful) {
                        val root = JSONObject(txt)
                        val dep = root.optJSONObject("deposit")
                        val item = dep?.let { parseDeposit(it) }
                        val approved = item?.status == "APPROVED" || isTestTopup
                        onResult(true, if (approved) "⚡ ₹$amountInr Credited to Deposit Balance!" else "📥 Deposit ₹$amountInr submitted! Pending Admin Approval.", approved, item)
                    } else if (resp.code == 404) {
                        // Backend not yet redeployed to v5 — apply local fallback cleanly
                        val localItem = DepositReqItem(
                            reqId = "DEP${System.currentTimeMillis()}",
                            playerId = playerId,
                            playerName = playerName,
                            amountInr = amountInr.toDouble(),
                            utrNumber = if (isTestTopup) "TEST_LOCAL" else utrNumber,
                            upiApp = upiApp,
                            status = if (isTestTopup) "APPROVED" else "PENDING",
                            createdAt = "Just now"
                        )
                        onResult(true, if (isTestTopup) "⚡ ₹$amountInr Credited (Local Test Mode)" else "📥 Deposit ₹$amountInr Queued Locally (Deploy v5 API to sync)", isTestTopup, localItem)
                    } else {
                        val err = try { JSONObject(txt).optString("error", "Deposit failed") } catch (_: Exception) { "Deposit failed (${resp.code})" }
                        onResult(false, err, false, null)
                    }
                }
            } catch (_: Exception) {
                val localItem = DepositReqItem(
                    reqId = "DEP${System.currentTimeMillis()}",
                    playerId = playerId,
                    playerName = playerName,
                    amountInr = amountInr.toDouble(),
                    utrNumber = if (isTestTopup) "TEST_LOCAL" else utrNumber,
                    upiApp = upiApp,
                    status = if (isTestTopup) "APPROVED" else "PENDING",
                    createdAt = "Just now"
                )
                onResult(true, if (isTestTopup) "⚡ ₹$amountInr Credited (Offline Test Mode)" else "📥 Saved locally (Offline)", isTestTopup, localItem)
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
        onResult: (ok: Boolean, msg: String, item: WithdrawReqItem?) -> Unit
    ) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("playerId", playerId)
                    put("playerName", playerName)
                    put("amountInr", amountInr)
                    put("method", method)
                    put("upiId", upiId)
                    put("bankAccount", bankAccount)
                    put("bankIfsc", bankIfsc)
                    put("accountHolder", accountHolder)
                }
                val req = Request.Builder()
                    .url("$base/api/rmg/withdrawals")
                    .post(body.toString().toRequestBody(jsonType))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val txt = resp.body?.string() ?: ""
                    if (resp.isSuccessful) {
                        val w = JSONObject(txt).optJSONObject("withdrawal")?.let { parseWithdraw(it) }
                        onResult(true, "💸 Withdrawal ₹$amountInr requested! Admin will transfer shortly.", w)
                    } else if (resp.code == 404) {
                        val local = WithdrawReqItem(
                            reqId = "WDR${System.currentTimeMillis()}",
                            playerId = playerId,
                            playerName = playerName,
                            amountInr = amountInr.toDouble(),
                            method = method,
                            upiId = upiId,
                            bankAccount = bankAccount,
                            bankIfsc = bankIfsc,
                            accountHolder = accountHolder,
                            status = "PENDING",
                            createdAt = "Just now"
                        )
                        onResult(true, "💸 Withdrawal ₹$amountInr Queued Locally!", local)
                    } else {
                        val err = try { JSONObject(txt).optString("error", "Withdraw failed") } catch (_: Exception) { "Withdraw failed" }
                        onResult(false, err, null)
                    }
                }
            } catch (_: Exception) {
                val local = WithdrawReqItem(
                    reqId = "WDR${System.currentTimeMillis()}",
                    playerId = playerId,
                    playerName = playerName,
                    amountInr = amountInr.toDouble(),
                    method = method,
                    upiId = upiId,
                    bankAccount = bankAccount,
                    bankIfsc = bankIfsc,
                    accountHolder = accountHolder,
                    status = "PENDING",
                    createdAt = "Just now"
                )
                onResult(true, "💸 Withdrawal ₹$amountInr Queued (Offline)", local)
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
                    put("fullName", fullName)
                    put("panNumber", panNumber)
                    put("aadhaarLast4", aadhaarLast4)
                    put("upiId", upiId)
                    put("bankAccount", bankAccount)
                    put("ifscCode", ifscCode)
                }
                val req = Request.Builder()
                    .url("$base/api/rmg/kyc")
                    .post(body.toString().toRequestBody(jsonType))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val txt = resp.body?.string() ?: ""
                    if (resp.isSuccessful || resp.code == 404) {
                        onResult(true, "🪪 KYC Submitted! Pending Super Admin Verification.")
                    } else {
                        val err = try { JSONObject(txt).optString("error", "KYC failed") } catch (_: Exception) { "KYC failed" }
                        onResult(false, err)
                    }
                }
            } catch (_: Exception) {
                onResult(true, "🪪 KYC Saved Locally (Pending Verification)")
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
                    put("referralCode", code)
                    if (deviceId.isNotBlank()) put("deviceId", deviceId)
                }
                val req = Request.Builder()
                    .url("$base/api/rmg/referral")
                    .post(body.toString().toRequestBody(jsonType))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val txt = resp.body?.string() ?: ""
                    if (resp.isSuccessful) {
                        val b = JSONObject(txt).optDouble("bonusInr", defaultBonus.toDouble())
                        onResult(true, "🎁 Referral Applied! +₹${b.toInt()} Bonus Cash credited!", b)
                    } else if (resp.code == 404) {
                        if (code.uppercase().startsWith("CROWN") || code.equals("ROYAL25", true)) {
                            onResult(true, "🎁 Referral Applied! +₹$defaultBonus Bonus Cash!", defaultBonus.toDouble())
                        } else {
                            onResult(false, "Try CROWNVIP or a friend's CROWN code", 0.0)
                        }
                    } else {
                        val err = try { JSONObject(txt).optString("error", "Invalid code") } catch (_: Exception) { "Invalid code" }
                        onResult(false, err, 0.0)
                    }
                }
            } catch (_: Exception) {
                if (code.uppercase().startsWith("CROWN") || code.equals("ROYAL25", true)) {
                    onResult(true, "🎁 Referral Applied Locally! +₹$defaultBonus Bonus Cash!", defaultBonus.toDouble())
                } else {
                    onResult(false, "Try CROWNVIP or a friend's CROWN code", 0.0)
                }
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

                client.newCall(Request.Builder().url("$base/api/rmg/deposits?playerId=${enc(playerId)}").get().build()).execute().use { r ->
                    if (r.isSuccessful) {
                        val arr = JSONObject(r.body?.string() ?: "{}").optJSONArray("deposits")
                        if (arr != null) for (i in 0 until arr.length()) depList.add(parseDeposit(arr.getJSONObject(i)))
                    }
                }
                client.newCall(Request.Builder().url("$base/api/rmg/withdrawals?playerId=${enc(playerId)}").get().build()).execute().use { r ->
                    if (r.isSuccessful) {
                        val arr = JSONObject(r.body?.string() ?: "{}").optJSONArray("withdrawals")
                        if (arr != null) for (i in 0 until arr.length()) wdrList.add(parseWithdraw(arr.getJSONObject(i)))
                    }
                }
                client.newCall(Request.Builder().url("$base/api/rmg/ledger?playerId=${enc(playerId)}").get().build()).execute().use { r ->
                    if (r.isSuccessful) {
                        val root = JSONObject(r.body?.string() ?: "{}")
                        val arr = root.optJSONArray("transactions")
                        if (arr != null) for (i in 0 until arr.length()) txnList.add(parseTxn(arr.getJSONObject(i)))
                        val pl = root.optJSONObject("player")
                        if (pl != null) {
                            walletSync = ServerWalletSync(
                                coins = pl.optInt("coins", 2850),
                                diamonds = pl.optInt("diamonds", 150),
                                noAds = pl.optBoolean("noAds", false),
                                kingPass = pl.optBoolean("kingPassActive", false),
                                cashDeposit = pl.optDouble("cashDeposit", 0.0),
                                cashWinnings = pl.optDouble("cashWinnings", 0.0),
                                cashBonus = pl.optDouble("cashBonus", 50.0),
                                kycStatus = pl.optString("kycStatus", "UNVERIFIED"),
                                referralCode = pl.optString("referralCode", "CROWN2026")
                            )
                        }
                    }
                }
                onLoaded(depList, wdrList, txnList, walletSync)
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

                client.newCall(Request.Builder().url("$base/api/rmg/deposits").get().build()).execute().use { r ->
                    if (r.isSuccessful) {
                        val arr = JSONObject(r.body?.string() ?: "{}").optJSONArray("deposits")
                        if (arr != null) for (i in 0 until arr.length()) depList.add(parseDeposit(arr.getJSONObject(i)))
                    }
                }
                client.newCall(Request.Builder().url("$base/api/rmg/withdrawals").get().build()).execute().use { r ->
                    if (r.isSuccessful) {
                        val arr = JSONObject(r.body?.string() ?: "{}").optJSONArray("withdrawals")
                        if (arr != null) for (i in 0 until arr.length()) wdrList.add(parseWithdraw(arr.getJSONObject(i)))
                    }
                }
                client.newCall(Request.Builder().url("$base/api/rmg/kyc").get().build()).execute().use { r ->
                    if (r.isSuccessful) {
                        val arr = JSONObject(r.body?.string() ?: "{}").optJSONArray("kycs")
                        if (arr != null) for (i in 0 until arr.length()) kycList.add(parseKyc(arr.getJSONObject(i)))
                    }
                }
                client.newCall(Request.Builder().url("$base/api/rmg/ledger").get().build()).execute().use { r ->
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
                onLoaded(depList, wdrList, kycList, kpis)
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
                val req = Request.Builder().url("$base/api/rmg/deposits").patch(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { onDone(it.isSuccessful) }
            } catch (_: Exception) { onDone(false) }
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
                val req = Request.Builder().url("$base/api/rmg/withdrawals").patch(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { onDone(it.isSuccessful) }
            } catch (_: Exception) { onDone(false) }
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
                val req = Request.Builder().url("$base/api/rmg/kyc").patch(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { onDone(it.isSuccessful) }
            } catch (_: Exception) { onDone(false) }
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

    // ==================== REAL MULTI-DEVICE MULTIPLAYER ROOMS (v5.1) ====================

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
                        onLoaded(rooms, counts)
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
                    .post(body.toString().toRequestBody(jsonType))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val txt = resp.body?.string() ?: ""
                    if (resp.isSuccessful) {
                        val root = JSONObject(txt)
                        val rObj = root.optJSONObject("room")
                        if (rObj != null) {
                            onResult(true, parseActiveRoom(rObj), root.optInt("mySeatIndex", 0), "")
                        } else {
                            onResult(false, null, 0, "Invalid room response")
                        }
                    } else {
                        // Fallback P2P MQTT Waiting Room if v5.1 API not yet deployed
                        val code = "${if (isCashMatch) "CSH" else "ONL"}${(100000..999999).random()}"
                        val fallback = ActiveRoomInfo(
                            roomCode = code,
                            mode = mode,
                            variant = variant,
                            maxPlayers = maxPlayers,
                            isTeamUp = isTeamUp,
                            isCashMatch = isCashMatch,
                            entryFee = entryFee,
                            prizePool = prizePool,
                            cashEntryInr = cashEntryInr,
                            cashPrizePoolInr = cashPrizePoolInr,
                            cashRakeInr = cashRakeInr,
                            twoWinnersSplit = twoWinnersSplit,
                            hostPlayerId = playerId,
                            status = "WAITING",
                            players = listOf(ActiveRoomPlayer(0, playerId, playerName, preferredColor, false, if (isTeamUp) 0 else -1))
                        )
                        onResult(true, fallback, 0, "P2P_MQTT")
                    }
                }
            } catch (_: Exception) {
                val code = "${if (isCashMatch) "CSH" else "ONL"}${(100000..999999).random()}"
                val fallback = ActiveRoomInfo(
                    roomCode = code,
                    mode = mode,
                    variant = variant,
                    maxPlayers = maxPlayers,
                    isTeamUp = isTeamUp,
                    isCashMatch = isCashMatch,
                    entryFee = entryFee,
                    prizePool = prizePool,
                    cashEntryInr = cashEntryInr,
                    cashPrizePoolInr = cashPrizePoolInr,
                    cashRakeInr = cashRakeInr,
                    twoWinnersSplit = twoWinnersSplit,
                    hostPlayerId = playerId,
                    status = "WAITING",
                    players = listOf(ActiveRoomPlayer(0, playerId, playerName, preferredColor, false, if (isTeamUp) 0 else -1))
                )
                onResult(true, fallback, 0, "P2P_MQTT")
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
                val req = Request.Builder().url("$base/api/multiplayer/rooms").post(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { resp ->
                    val txt = resp.body?.string() ?: ""
                    if (resp.isSuccessful) {
                        val rObj = JSONObject(txt).optJSONObject("room")
                        if (rObj != null) onResult(true, parseActiveRoom(rObj), "")
                        else onResult(false, null, "Failed to create room")
                    } else {
                        val fallback = ActiveRoomInfo(
                            roomCode = roomCode.uppercase(),
                            mode = if (isCashMatch) "PRIVATE_CASH" else "FRIENDS",
                            variant = variant,
                            boardShape = boardShape,
                            maxPlayers = maxPlayers,
                            isTeamUp = isTeamUp,
                            isCashMatch = isCashMatch,
                            entryFee = entryFee,
                            prizePool = prizePool,
                            cashEntryInr = cashEntryInr,
                            cashPrizePoolInr = cashPrizePoolInr,
                            cashRakeInr = cashRakeInr,
                            voiceChatEnabled = voiceChatEnabled,
                            hostPlayerId = playerId,
                            status = "WAITING",
                            players = listOf(ActiveRoomPlayer(0, playerId, playerName, "BLUE", false, if (isTeamUp) 0 else -1))
                        )
                        onResult(true, fallback, "P2P_MQTT")
                    }
                }
            } catch (_: Exception) {
                val fallback = ActiveRoomInfo(
                    roomCode = roomCode.uppercase(),
                    mode = if (isCashMatch) "PRIVATE_CASH" else "FRIENDS",
                    variant = variant,
                    boardShape = boardShape,
                    maxPlayers = maxPlayers,
                    isTeamUp = isTeamUp,
                    isCashMatch = isCashMatch,
                    entryFee = entryFee,
                    prizePool = prizePool,
                    cashEntryInr = cashEntryInr,
                    cashPrizePoolInr = cashPrizePoolInr,
                    cashRakeInr = cashRakeInr,
                    voiceChatEnabled = voiceChatEnabled,
                    hostPlayerId = playerId,
                    status = "WAITING",
                    players = listOf(ActiveRoomPlayer(0, playerId, playerName, "BLUE", false, if (isTeamUp) 0 else -1))
                )
                onResult(true, fallback, "P2P_MQTT")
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
                val req = Request.Builder().url("$base/api/multiplayer/rooms").post(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { resp ->
                    val txt = resp.body?.string() ?: ""
                    if (resp.isSuccessful) {
                        val root = JSONObject(txt)
                        val rObj = root.optJSONObject("room")
                        if (rObj != null) onResult(true, parseActiveRoom(rObj), root.optInt("mySeatIndex", 1), "")
                        else onResult(false, null, 0, "Room not found")
                    } else if (resp.code == 404 && !txt.contains("Room ")) {
                        // Backend not yet deployed to v5.1 — fallback to P2P MQTT join
                        val fallback = ActiveRoomInfo(
                            roomCode = roomCode.trim().uppercase(),
                            mode = "FRIENDS",
                            maxPlayers = 4,
                            status = "WAITING",
                            players = listOf(
                                ActiveRoomPlayer(0, "Host", "Host", "BLUE", false),
                                ActiveRoomPlayer(1, playerId, playerName, "RED", false)
                            )
                        )
                        onResult(true, fallback, 1, "P2P_MQTT")
                    } else {
                        val err = try { JSONObject(txt).optString("error", "Could not join room") } catch (_: Exception) { "Room not found" }
                        onResult(false, null, 0, err)
                    }
                }
            } catch (_: Exception) {
                onResult(false, null, 0, "Network error — check internet connection")
            }
        }
    }

    fun startPrivateRoom(roomCode: String, onResult: (ok: Boolean, room: ActiveRoomInfo?, error: String) -> Unit) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("action", "START_ROOM")
                    put("roomCode", roomCode.trim().uppercase())
                }
                val req = Request.Builder().url("$base/api/multiplayer/rooms").post(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { resp ->
                    val txt = resp.body?.string() ?: ""
                    if (resp.isSuccessful) {
                        val rObj = JSONObject(txt).optJSONObject("room")
                        onResult(true, rObj?.let { parseActiveRoom(it) }, "")
                    } else {
                        val err = try { JSONObject(txt).optString("error", "Cannot start") } catch (_: Exception) { "Cannot start" }
                        onResult(false, null, err)
                    }
                }
            } catch (_: Exception) {
                onResult(false, null, "Offline")
            }
        }
    }

    fun leaveRoom(roomCode: String, playerId: String) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("action", "LEAVE_ROOM")
                    put("roomCode", roomCode.trim().uppercase())
                    put("playerId", playerId)
                }
                val req = Request.Builder().url("$base/api/multiplayer/rooms").post(body.toString().toRequestBody(jsonType)).build()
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
                        onLoaded(rObj?.let { parseActiveRoom(it) })
                    }
                }
            } catch (_: Exception) {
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
                    .patch(body.toString().toRequestBody(jsonType))
                    .build()
                client.newCall(req).execute().close()
            } catch (_: Exception) {
            }
        }
    }

    fun consumeAdminDiceInMongo(seatIndex: Int, roomCode: String = "") {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    if (roomCode.isNotBlank()) put("roomCode", roomCode)
                    put("action", "CONSUME_DICE")
                    put("seatIndex", seatIndex)
                }
                val req = Request.Builder()
                    .url("$base/api/match/live")
                    .patch(body.toString().toRequestBody(jsonType))
                    .build()
                client.newCall(req).execute().close()
            } catch (_: Exception) {
            }
        }
    }

    fun ackAdminCommandsInMongo(ids: List<String>, roomCode: String = "") {
        if (ids.isEmpty()) return
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val arr = org.json.JSONArray()
                ids.forEach { arr.put(it) }
                val body = JSONObject().apply {
                    if (roomCode.isNotBlank()) put("roomCode", roomCode)
                    put("action", "ACK_COMMANDS")
                    put("ids", arr)
                }
                val req = Request.Builder()
                    .url("$base/api/match/live")
                    .patch(body.toString().toRequestBody(jsonType))
                    .build()
                client.newCall(req).execute().close()
            } catch (_: Exception) {
            }
        }
    }

    // ==================== v6.0 PRO APIs: AUTH, RECONNECT, ESCROW, SOCIAL, SUPPORT, TOURNAMENTS, WEEKLY ====================

    fun authAccount(
        action: String, // REGISTER | LOGIN | LINK_GUEST
        identifier: String,
        password: String,
        name: String,
        deviceId: String,
        oldPlayerId: String,
        profile: PlayerProfile,
        securityAnswer: String = "",
        onResult: (ok: Boolean, msg: String, authToken: String, playerObj: JSONObject?) -> Unit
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
                    put("oldPlayerId", oldPlayerId)
                    if (securityAnswer.isNotBlank()) put("securityAnswer", securityAnswer)
                    put("coins", profile.coins)
                    put("diamonds", profile.diamonds)
                    put("level", profile.level)
                    put("xp", profile.xp)
                    put("gamesPlayed", profile.gamesPlayed)
                    put("gamesWon", profile.gamesWon)
                    put("captures", profile.captures)
                }
                val req = Request.Builder().url("$base/api/auth").withBearer().post(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { resp ->
                    val txt = resp.body?.string() ?: "{}"
                    val root = JSONObject(txt)
                    if (resp.isSuccessful && root.optBoolean("ok", false)) {
                        val tok = root.optString("authToken", "")
                        if (tok.isNotBlank()) setAuthToken(tok)
                        onResult(true, root.optString("message", "Success!"), tok, root.optJSONObject("player"))
                    } else {
                        onResult(false, root.optString("error", "Auth failed (${resp.code})"), "", null)
                    }
                }
            } catch (_: Exception) {
                onResult(false, "Network error — check internet connection", "", null)
            }
        }
    }

    fun forgotPasswordMongo(
        identifier: String,
        securityAnswer: String,
        newPassword: String,
        onResult: (ok: Boolean, msg: String, authToken: String, playerObj: JSONObject?) -> Unit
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
                    val root = JSONObject(resp.body?.string() ?: "{}")
                    if (resp.isSuccessful && root.optBoolean("ok", false)) {
                        val tok = root.optString("authToken", "")
                        if (tok.isNotBlank()) setAuthToken(tok)
                        onResult(true, root.optString("message", "Password reset!"), tok, root.optJSONObject("player"))
                    } else {
                        onResult(false, root.optString("error", "Reset failed"), "", null)
                    }
                }
            } catch (_: Exception) {
                onResult(false, "Network error", "", null)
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
                    val root = JSONObject(resp.body?.string() ?: "{}")
                    if (resp.isSuccessful && root.optBoolean("ok", false)) {
                        val tok = root.optString("authToken", "")
                        if (tok.isNotBlank()) setAuthToken(tok)
                        onResult(true, root.optString("message", "Password changed!"), tok)
                    } else {
                        onResult(false, root.optString("error", "Failed to change password"), "")
                    }
                }
            } catch (_: Exception) {
                onResult(false, "Network error", "")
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
                val req = Request.Builder().url("$base/api/match/reconnect").post(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().close()
            } catch (_: Exception) {
            }
        }
    }

    fun checkMatchRecoveryFromMongo(playerId: String, onLoaded: (MatchRecoveryPayload?) -> Unit) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val req = Request.Builder().url("$base/api/match/reconnect?playerId=${enc(playerId)}").header("Cache-Control", "no-cache").get().build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val rec = JSONObject(resp.body?.string() ?: "{}").optJSONObject("recovery")
                        if (rec != null && rec.optString("launchConfigJson").isNotBlank() && rec.optString("matchStateJson").isNotBlank()) {
                            val disc = mutableListOf<Int>()
                            rec.optJSONArray("disconnectedSeats")?.let { arr ->
                                for (i in 0 until arr.length()) disc.add(arr.optInt(i))
                            }
                            onLoaded(
                                MatchRecoveryPayload(
                                    roomCode = rec.optString("roomCode"),
                                    launchConfigJson = rec.optString("launchConfigJson"),
                                    matchStateJson = rec.optString("matchStateJson"),
                                    disconnectedSeats = disc
                                )
                            )
                        } else onLoaded(null)
                    }
                }
            } catch (_: Exception) {
                onLoaded(null)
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
        onResult: (ok: Boolean, escrowId: String, error: String) -> Unit
    ) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("playerId", playerId)
                    put("playerName", playerName)
                    put("roomCode", roomCode)
                    put("entryInr", entryInr)
                    put("prizePoolInr", prizePoolInr)
                    put("rakeInr", rakeInr)
                    put("gameType", gameType)
                }
                val req = Request.Builder().url("$base/api/rmg/escrow").post(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { resp ->
                    val root = JSONObject(resp.body?.string() ?: "{}")
                    if (resp.isSuccessful && root.optBoolean("ok", false)) {
                        onResult(true, root.optJSONObject("escrow")?.optString("escrowId", "") ?: "", "")
                    } else {
                        onResult(false, "", root.optString("error", "Escrow lock skipped"))
                    }
                }
            } catch (_: Exception) {
                onResult(false, "", "Offline")
            }
        }
    }

    fun settleCashEscrowInMongo(escrowId: String, roomCode: String, playerId: String, won: Boolean, payoutInr: Double) {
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
                val req = Request.Builder().url("$base/api/rmg/escrow").patch(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().close()
            } catch (_: Exception) {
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
                val req = Request.Builder().url("$base/api/social?$qs").header("Cache-Control", "no-cache").get().build()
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
                        onLoaded(parseFriends("friends"), parseFriends("incomingRequests"), found)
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
                val req = Request.Builder().url("$base/api/social").post(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { resp ->
                    val root = JSONObject(resp.body?.string() ?: "{}")
                    if (resp.isSuccessful && root.optBoolean("ok", false)) onDone(true, root.optString("message", "Sent!"))
                    else onDone(false, root.optString("error", "Player not found"))
                }
            } catch (_: Exception) { onDone(false, "Offline") }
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
                val req = Request.Builder().url("$base/api/social").patch(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { onDone(it.isSuccessful) }
            } catch (_: Exception) { onDone(false) }
        }
    }

    fun fetchChatThreadMongo(playerId: String, peerId: String, onLoaded: (List<ChatMsg>) -> Unit) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val req = Request.Builder()
                    .url("$base/api/social?playerId=${enc(playerId)}&peerId=${enc(peerId)}")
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
                        onLoaded(list)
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
                val req = Request.Builder().url("$base/api/social").post(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { onDone(it.isSuccessful) }
            } catch (_: Exception) { onDone(false) }
        }
    }

    fun fetchSupportTicketsMongo(playerId: String, onLoaded: (List<SupportTicketItem>) -> Unit) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val req = Request.Builder().url("$base/api/support?playerId=${enc(playerId)}").header("Cache-Control", "no-cache").get().build()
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
                        onLoaded(list)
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
                val req = Request.Builder().url("$base/api/support").post(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { resp ->
                    val root = JSONObject(resp.body?.string() ?: "{}")
                    if (resp.isSuccessful && root.optBoolean("ok", false)) {
                        onDone(true, "🎧 Ticket ${root.optJSONObject("ticket")?.optString("ticketId")} Created!")
                    } else onDone(false, root.optString("error", "Failed to create ticket"))
                }
            } catch (_: Exception) { onDone(false, "Offline") }
        }
    }

    fun replySupportTicketMongo(ticketId: String, text: String, onDone: (Boolean) -> Unit) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("ticketId", ticketId)
                    put("action", "REPLY")
                    put("sender", "PLAYER")
                    put("text", text)
                }
                val req = Request.Builder().url("$base/api/support").patch(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { onDone(it.isSuccessful) }
            } catch (_: Exception) { onDone(false) }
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
                                    maxPlayers = o.optInt("maxPlayers", 8),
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
                        onLoaded(list)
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
                val req = Request.Builder().url("$base/api/tournaments").post(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { resp ->
                    val root = JSONObject(resp.body?.string() ?: "{}")
                    if (resp.isSuccessful && root.optBoolean("ok", false)) {
                        val rc = root.optJSONObject("tournament")?.optString("roomCode", "") ?: ""
                        onDone(true, root.optString("message", "Registered!"), rc)
                    } else onDone(false, root.optString("error", "Could not join"), "")
                }
            } catch (_: Exception) { onDone(false, "Offline", "") }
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
                        onLoaded(
                            list,
                            vipObj?.optString("tier", "BRONZE") ?: "BRONZE",
                            vipObj?.optInt("cashbackPct", 0) ?: 0,
                            vipObj?.optDouble("lifetimeWagerInr", 0.0) ?: 0.0
                        )
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    // ==================== v7.0 ENTERPRISE APIs: SCRATCH CARDS, LIFAFA, CLUBS, AFFILIATE ====================

    fun fetchRewardsMongo(playerId: String, onLoaded: (List<ScratchCardItem>, List<LifafaItem>) -> Unit) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val req = Request.Builder().url("$base/api/rewards?playerId=${enc(playerId)}").header("Cache-Control", "no-cache").get().build()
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
                        onLoaded(cards, lfs)
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    fun issueScratchCardMongo(playerId: String, playerName: String, reason: String) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("action", "ISSUE_SCRATCH")
                    put("playerId", playerId)
                    put("playerName", playerName)
                    put("reason", reason)
                }
                val req = Request.Builder().url("$base/api/rewards").post(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().close()
            } catch (_: Exception) {
            }
        }
    }

    fun claimScratchCardMongo(cardId: String, playerId: String, onDone: (Boolean, String, Int) -> Unit) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("action", "CLAIM_SCRATCH")
                    put("cardId", cardId)
                    put("playerId", playerId)
                }
                val req = Request.Builder().url("$base/api/rewards").post(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { resp ->
                    val root = JSONObject(resp.body?.string() ?: "{}")
                    if (resp.isSuccessful && root.optBoolean("ok", false)) {
                        val c = root.optJSONObject("card")
                        onDone(true, c?.optString("rewardType", "CASH_BONUS") ?: "CASH_BONUS", c?.optInt("amount", 0) ?: 0)
                    } else onDone(false, root.optString("error", "Already claimed"), 0)
                }
            } catch (_: Exception) { onDone(false, "Offline", 0) }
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
                val req = Request.Builder().url("$base/api/rewards").post(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { resp ->
                    val root = JSONObject(resp.body?.string() ?: "{}")
                    if (resp.isSuccessful && root.optBoolean("ok", false)) {
                        onDone(true, "🧧 Lifafa ${root.optJSONObject("lifafa")?.optString("code")} Dropped!")
                    } else onDone(false, root.optString("error", "Failed"))
                }
            } catch (_: Exception) { onDone(false, "Offline") }
        }
    }

    fun claimLifafaMongo(code: String, playerId: String, playerName: String, onDone: (Boolean, String, String, Int) -> Unit) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("action", "CLAIM_LIFAFA")
                    put("code", code)
                    put("playerId", playerId)
                    put("playerName", playerName)
                }
                val req = Request.Builder().url("$base/api/rewards").post(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { resp ->
                    val root = JSONObject(resp.body?.string() ?: "{}")
                    if (resp.isSuccessful && root.optBoolean("ok", false)) {
                        onDone(true, root.optString("message", "Claimed!"), root.optString("rewardType", "CASH_BONUS"), root.optInt("amount", 0))
                    } else onDone(false, root.optString("error", "Invalid Lifafa"), "", 0)
                }
            } catch (_: Exception) { onDone(false, "Offline", "", 0) }
        }
    }

    fun fetchClubsMongo(playerId: String, onLoaded: (List<ClubItem>, ClubItem?, List<ClubChatMsg>) -> Unit) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val req = Request.Builder().url("$base/api/clubs?playerId=${enc(playerId)}").header("Cache-Control", "no-cache").get().build()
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
                        onLoaded(all, mine, msgs)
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
                val req = Request.Builder().url("$base/api/clubs").post(payload.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { resp ->
                    val root = JSONObject(resp.body?.string() ?: "{}")
                    if (resp.isSuccessful && root.optBoolean("ok", false)) onDone(true, root.optString("message", "Done!"))
                    else onDone(false, root.optString("error", "Club action failed"))
                }
            } catch (_: Exception) { onDone(false, "Offline") }
        }
    }

    fun fetchAffiliateMongo(playerId: String, onLoaded: (AffiliateStats) -> Unit) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val req = Request.Builder().url("$base/api/affiliate?playerId=${enc(playerId)}").header("Cache-Control", "no-cache").get().build()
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
                        onLoaded(
                            AffiliateStats(
                                referralCode = ag.optString("referralCode"),
                                commissionRatePct = ag.optInt("commissionRatePct", 15),
                                totalEarnedInr = ag.optDouble("totalEarnedInr", 0.0),
                                claimableInr = ag.optDouble("claimableInr", 0.0),
                                referredCount = ag.optInt("referredCount", 0),
                                recentLogs = logs
                            )
                        )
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
                val req = Request.Builder().url("$base/api/affiliate").post(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().use { resp ->
                    val root = JSONObject(resp.body?.string() ?: "{}")
                    if (resp.isSuccessful && root.optBoolean("ok", false)) {
                        onDone(true, root.optString("message", "Claimed!"), root.optDouble("claimedInr", 0.0))
                    } else onDone(false, root.optString("error", "Cannot claim"), 0.0)
                }
            } catch (_: Exception) { onDone(false, "Offline", 0.0) }
        }
    }

    fun publishRoomHeartbeat(roomCode: String, snapshotJson: String?, finished: Boolean = false) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("action", "HEARTBEAT_STATE")
                    put("roomCode", roomCode.trim().uppercase())
                    if (snapshotJson != null) put("snapshot", JSONObject(snapshotJson))
                    put("finished", finished)
                }
                val req = Request.Builder().url("$base/api/multiplayer/rooms").post(body.toString().toRequestBody(jsonType)).build()
                client.newCall(req).execute().close()
            } catch (_: Exception) {
            }
        }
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
