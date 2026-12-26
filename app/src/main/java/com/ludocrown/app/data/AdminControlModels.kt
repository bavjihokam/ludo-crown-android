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
    )
)

class AdminRepository(context: Context) {
    private val prefs = context.getSharedPreferences("ludo_crown_admin_v4", Context.MODE_PRIVATE)
    private val gson = Gson()
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)

    private val _config = MutableStateFlow(loadConfig())
    val config: StateFlow<AdminLiveConfig> = _config.asStateFlow()

    private val _auditLogs = MutableStateFlow(loadAuditLogs())
    val auditLogs: StateFlow<List<AdminAuditEntry>> = _auditLogs.asStateFlow()

    var onPublishConfigToCloud: ((String) -> Unit)? = null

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
        _config.update { cur ->
            val next = transform(cur)
            saveConfig(next)
            if (broadcastToCloud) {
                onPublishConfigToCloud?.invoke(gson.toJson(next))
            }
            next
        }
        logAudit(source, action, details)
    }

    fun applyRemoteCloudConfig(json: String) {
        try {
            val remote = gson.fromJson(json, AdminLiveConfig::class.java) ?: return
            // Preserve local redeemed flags on promo codes
            val localRedeemed = _config.value.promoCodes.filter { it.redeemedByMe }.map { it.code }.toSet()
            val mergedPromos = remote.promoCodes.map { p ->
                if (p.code in localRedeemed) p.copy(redeemedByMe = true) else p
            }
            val merged = remote.copy(promoCodes = mergedPromos)
            _config.value = merged
            saveConfig(merged)
            logAudit("WEB_ADMIN", "CLOUD_CONFIG_SYNC", "Applied live config push from Web Admin")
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
