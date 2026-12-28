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
    val note: String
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
    val totalCashInr: Double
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
                                        note = go.optString("note", "Admin Gift")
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
                                    totalCashInr = o.optDouble("cashDeposit", 0.0) + o.optDouble("cashWinnings", 0.0) + o.optDouble("cashBonus", 0.0)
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
        onResult: (ok: Boolean, msg: String, bonusInr: Double) -> Unit
    ) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("playerId", playerId)
                    put("referralCode", code)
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

    fun publishLiveMatchToMongo(snapshotJson: String) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
                    put("snapshot", JSONObject(snapshotJson))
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
     * Fast synchronous fetch of authoritative Admin rigged dice & pending commands from MongoDB `/api/match/live`.
     * Called on Dispatchers.IO in parallel with the 330ms dice tumble animation so commands set in Chrome on the
     * SAME phone are NEVER lost when MQTT pauses in the background!
     */
    fun fetchLiveAdminControlsSync(): LiveAdminControlState? {
        val base = _status.value.apiBaseUrl
        return try {
            val fastClient = client.newBuilder()
                .connectTimeout(1500, TimeUnit.MILLISECONDS)
                .readTimeout(1500, TimeUnit.MILLISECONDS)
                .build()
            val req = Request.Builder().url("$base/api/match/live").get().build()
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

    fun setAdminDiceInMongo(seatIndex: Int, value: Int, repeatLock: Boolean) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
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

    fun clearAllAdminDiceInMongo() {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply { put("action", "CLEAR_ALL_DICE") }
                val req = Request.Builder()
                    .url("$base/api/match/live")
                    .patch(body.toString().toRequestBody(jsonType))
                    .build()
                client.newCall(req).execute().close()
            } catch (_: Exception) {
            }
        }
    }

    fun consumeAdminDiceInMongo(seatIndex: Int) {
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val body = JSONObject().apply {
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

    fun ackAdminCommandsInMongo(ids: List<String>) {
        if (ids.isEmpty()) return
        val base = _status.value.apiBaseUrl
        scope.launch {
            try {
                val arr = org.json.JSONArray()
                ids.forEach { arr.put(it) }
                val body = JSONObject().apply {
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
