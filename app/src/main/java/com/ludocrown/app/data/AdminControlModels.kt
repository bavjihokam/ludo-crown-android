package com.ludocrown.app.data

import android.content.Context
import com.google.gson.Gson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PromoCodeItem(
    val code: String,
    val rewardCoins: Int,
    val rewardDiamonds: Int,
    val active: Boolean = true,
    val redeemedByMe: Boolean = false
)

data class AdminAuditEntry(
    val id: String,
    val time: String,
    val source: String, // "ANDROID" or "WEB_ADMIN"
    val action: String,
    val details: String
)

/**
 * Deep-Level Super Admin Live Configuration — synced seamlessly between
 * the In-App Android Super Admin Console AND the Next.js Web Admin Dashboard!
 */
data class AdminLiveConfig(
    // Monotonic revision counter (prevents stale MQTT/cache overwrites across devices!)
    val configRev: Long = 0L,
    // Security
    val adminPin: String = "2580",
    // Live Ops & Maintenance
    val maintenanceMode: Boolean = false,
    val maintenanceMessage: String = "Scheduled Server Upgrade in progress. Back in 10 minutes!",
    val globalAnnouncement: String = "",
    val minRequiredVersion: String = "1.0.0",
    // Feature Flag Kill-Switches
    val featureOnline: Boolean = true,
    val featureFriendsVoice: Boolean = true,
    val feature5p6pBoards: Boolean = true,
    val featureTournament: Boolean = true,
    val featureSnakesLadders: Boolean = true,
    val featureSevenUpDown: Boolean = true,
    val featureSpinWheel: Boolean = true,
    val featureAdda: Boolean = true,
    // Economy & Store
    val winRewardMultiplier: Float = 1.0f,
    val houseRakePercent: Int = 5,
    val globalStoreDiscountPercent: Int = 0,
    val flashSale50Active: Boolean = true,
    val starterPackInr: Int = 25,
    val crownPassInr: Int = 199,
    val noAdsInr: Int = 99,
    // Ads & Monetization
    val bannerAdsEnabled: Boolean = true,
    val interstitialAdsEnabled: Boolean = true,
    val rewardedAdsEnabled: Boolean = true,
    val rewardedAdCoinPayout: Int = 1000,
    val interstitialEveryNMatches: Int = 1,
    val admobAppId: String = "ca-app-pub-3940256099942544~3347511713",
    val admobBannerId: String = "ca-app-pub-3940256099942544/6300978111",
    val admobRewardedId: String = "ca-app-pub-3940256099942544/5224354917",
    // Match Rules & QA Testing
    val classicTurnSeconds: Int = 15,
    val rushTurnSeconds: Int = 10,
    val rushMatchSeconds: Int = 180,
    val aiDifficulty: String = "PRO", // EASY | MEDIUM | PRO | RUTHLESS
    val qaTestModeEnabled: Boolean = false,
    val qaForcedDice: Int = 0, // 0 = fair RNG, 1..6 = deterministic QA test roll
    // Moderation
    val bannedUsernames: Set<String> = emptySet(),
    val mutedUsernames: Set<String> = emptySet(),
    // Promo Codes
    val promoCodes: List<PromoCodeItem> = listOf(
        PromoCodeItem("KING5000", 5000, 25, true),
        PromoCodeItem("ROYALVIP", 2500, 50, true),
        PromoCodeItem("LUDO2026", 10000, 100, true)
    ),
    // Real Money Gaming (RMG) v5.0 Controls
    val rmgEnabled: Boolean = true,
    val rmgAllowTestTopup: Boolean = true,
    val adminUpiId: String = "ludocrown@upi",
    val adminUpiName: String = "Ludo Crown Official",
    val minDepositInr: Int = 50,
    val maxDepositInr: Int = 50000,
    val minWithdrawInr: Int = 100,
    val maxWithdrawInr: Int = 25000,
    val platformRakePercent: Int = 10,
    val bonusUsablePercent: Int = 10,
    val referralBonusInr: Int = 25,
    val kycRequiredForWithdraw: Boolean = false,
    val cashHouseEdgePercent: Int = 0,
    // Real Multiplayer Strict Mode (Default OFF = zero fake bot matches!)
    val allowOnlineBotFill: Boolean = false,
    val botFillWaitSeconds: Int = 25,
    // v6.0 Pro Controls: Supreme Score Timer, Force Update & VIP Cashback
    val supremeMatchSeconds: Int = 240,
    val latestAppVersion: String = "6.0.0",
    val forceUpdateEnabled: Boolean = false,
    val apkDownloadUrl: String = "https://github.com/bavjihokam/ludo-crown-android/releases/latest",
    val updateReleaseNotes: String = "Ludo Crown v7.0 Enterprise: Turbo 24-Moves, Scratch Cards, Lucky Lifafa, Clubs & Clan Wars, Lifetime Affiliate, Real Replay & Deep-Links!",
    val vipCashbackEnabled: Boolean = true,
    // v7.0 Enterprise Compliance & Affiliate Controls
    val tdsEnabled: Boolean = false,
    val tdsPercent: Int = 30,
    val defaultAffiliatePercent: Int = 15,
    val turboMovesPerPlayer: Int = 24
)

class AdminRepository(context: Context) {
    private val prefs = context.getSharedPreferences("ludo_crown_admin_v4", Context.MODE_PRIVATE)
    private val gson = Gson()
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)

    private val _config = MutableStateFlow(loadConfig())
    val config: StateFlow<AdminLiveConfig> = _config.asStateFlow()

    private val _auditLogs = MutableStateFlow(loadAuditLogs())
    val auditLogs: StateFlow<List<AdminAuditEntry>> = _auditLogs.asStateFlow()

    @Volatile private var lastLocalWriteMs: Long = 0L

    var onPublishConfigToCloud: ((cfg: AdminLiveConfig, json: String, action: String, details: String) -> Unit)? = null

    private fun loadConfig(): AdminLiveConfig {
        val raw = prefs.getString("admin_cfg_json", null) ?: return AdminLiveConfig()
        return try {
            gson.fromJson(raw, AdminLiveConfig::class.java) ?: AdminLiveConfig()
        } catch (_: Exception) {
            AdminLiveConfig()
        }
    }

    private fun saveConfig(cfg: AdminLiveConfig) {
        prefs.edit().putString("admin_cfg_json", gson.toJson(cfg)).apply()
    }

    private fun loadAuditLogs(): List<AdminAuditEntry> {
        val raw = prefs.getString("admin_audit_json", null) ?: return listOf(
            AdminAuditEntry("init", timeFmt.format(Date()), "SYSTEM", "ADMIN_READY", "Super Admin Console v4.0 initialized")
        )
        return try {
            val type = object : com.google.gson.reflect.TypeToken<List<AdminAuditEntry>>() {}.type
            gson.fromJson(raw, type) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveAuditLogs(list: List<AdminAuditEntry>) {
        prefs.edit().putString("admin_audit_json", gson.toJson(list.take(60))).apply()
    }

    fun updateConfig(
        action: String,
        details: String,
        source: String = "ANDROID",
        broadcastToCloud: Boolean = true,
        transform: (AdminLiveConfig) -> AdminLiveConfig
    ) {
        var updated: AdminLiveConfig = _config.value
        _config.update { cur ->
            val next = transform(cur).copy(configRev = cur.configRev + 1L)
            updated = next
            next
        }
        lastLocalWriteMs = System.currentTimeMillis()
        saveConfig(updated)
        if (broadcastToCloud) {
            onPublishConfigToCloud?.invoke(updated, gson.toJson(updated), action, details)
        }
        logAudit(source, action, details)
    }

    fun applyRemoteCloudConfig(json: String, forceFromMongo: Boolean = false) {
        try {
            val remote = gson.fromJson(json, AdminLiveConfig::class.java) ?: return
            val current = _config.value
            // Reject older retained MQTT / in-flight poll snapshots if we already have a newer configRev!
            if (!forceFromMongo) {
                if (remote.configRev > 0L && current.configRev > 0L && remote.configRev < current.configRev) return
                val recentlyWrote = (System.currentTimeMillis() - lastLocalWriteMs) < 3000L
                if (recentlyWrote && remote.configRev <= current.configRev) return
            }
            // Preserve local redeemed flags on promo codes
            val localRedeemed = current.promoCodes.filter { it.redeemedByMe }.map { it.code }.toSet()
            val mergedPromos = (remote.promoCodes ?: current.promoCodes).map { p ->
                if (p.code in localRedeemed) p.copy(redeemedByMe = true) else p
            }
            val merged = remote.copy(
                promoCodes = mergedPromos,
                bannedUsernames = remote.bannedUsernames ?: emptySet(),
                mutedUsernames = remote.mutedUsernames ?: emptySet()
            )
            if (merged == current) return
            _config.value = merged
            saveConfig(merged)
            logAudit("WEB_ADMIN", "CLOUD_CONFIG_SYNC", "Applied config rev=${merged.configRev} (maint=${merged.maintenanceMode})")
        } catch (_: Exception) {
        }
    }

    fun logAudit(source: String, action: String, details: String) {
        val entry = AdminAuditEntry(
            id = "a_${System.currentTimeMillis()}",
            time = timeFmt.format(Date()),
            source = source,
            action = action,
            details = details
        )
        val updated = (listOf(entry) + _auditLogs.value).take(60)
        _auditLogs.value = updated
        saveAuditLogs(updated)
    }

    fun redeemPromoCode(inputCode: String): PromoCodeItem? {
        val clean = inputCode.trim().uppercase()
        val match = _config.value.promoCodes.firstOrNull { it.code.equals(clean, ignoreCase = true) && it.active && !it.redeemedByMe }
            ?: return null
        _config.update { cur ->
            val updated = cur.copy(
                promoCodes = cur.promoCodes.map { if (it.code == match.code) it.copy(redeemedByMe = true) else it }
            )
            saveConfig(updated)
            updated
        }
        logAudit("PLAYER", "PROMO_REDEEM", "Redeemed ${match.code} (+${match.rewardCoins} coins, +${match.rewardDiamonds} diamonds)")
        return match
    }

    fun exportConfigJson(): String = gson.toJson(_config.value)
}
