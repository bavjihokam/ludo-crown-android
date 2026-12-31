package com.ludocrown.app.data

import android.content.Context
import com.google.gson.Gson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.LocalTime
import java.time.format.DateTimeFormatter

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
    val source: String,
    val action: String,
    val details: String
)

data class AdminLiveConfig(
    val configRev: Long = 0L,
    val adminPin: String = "",
    val maintenanceMode: Boolean = false,
    val maintenanceMessage: String = "Scheduled Server Upgrade in progress. Back in 10 minutes!",
    val globalAnnouncement: String = "",
    val minRequiredVersion: String = "1.0.0",
    val featureOnline: Boolean = true,
    val featureFriendsVoice: Boolean = true,
    val feature5p6pBoards: Boolean = true,
    val featureTournament: Boolean = true,
    val featureSnakesLadders: Boolean = true,
    val featureSevenUpDown: Boolean = true,
    val featureSpinWheel: Boolean = true,
    val featureAdda: Boolean = true,
    val winRewardMultiplier: Float = 1.0f,
    val houseRakePercent: Int = 5,
    val globalStoreDiscountPercent: Int = 0,
    val flashSale50Active: Boolean = true,
    val starterPackInr: Int = 25,
    val crownPassInr: Int = 199,
    val noAdsInr: Int = 99,
    val bannerAdsEnabled: Boolean = true,
    val interstitialAdsEnabled: Boolean = true,
    val rewardedAdsEnabled: Boolean = true,
    val rewardedAdCoinPayout: Int = 1000,
    val interstitialEveryNMatches: Int = 1,
    val admobAppId: String = "ca-app-pub-3940256099942544~3347511713",
    val admobBannerId: String = "ca-app-pub-3940256099942544/6300978111",
    val admobRewardedId: String = "ca-app-pub-3940256099942544/5224354917",
    val classicTurnSeconds: Int = 15,
    val rushTurnSeconds: Int = 10,
    val rushMatchSeconds: Int = 180,
    val aiDifficulty: String = "PRO",
    val qaTestModeEnabled: Boolean = false,
    val qaForcedDice: Int = 0,
    val bannedUsernames: Set<String> = emptySet(),
    val mutedUsernames: Set<String> = emptySet(),
    val promoCodes: List<PromoCodeItem> = listOf(
        PromoCodeItem("KING5000", 5000, 25, true),
        PromoCodeItem("ROYALVIP", 2500, 50, true),
        PromoCodeItem("LUDO2026", 10000, 100, true)
    ),
    val rmgEnabled: Boolean = true,
    val rmgAllowTestTopup: Boolean = false,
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
    val allowOnlineBotFill: Boolean = false,
    val botFillWaitSeconds: Int = 25,
    val supremeMatchSeconds: Int = 240,
    val latestAppVersion: String = "8.1.0",
    val forceUpdateEnabled: Boolean = false,
    val apkDownloadUrl: String = "https://github.com/bavjihokam/ludo-crown-android/releases/latest",
    val updateReleaseNotes: String = "Ludo Crown v8.1.0: True In-App APK Auto-Updater, Fixed Deep Links, Ludo King 1:1 UI & Zero-Hang Online Sync!",
    val vipCashbackEnabled: Boolean = true,
    val tdsEnabled: Boolean = false,
    val tdsPercent: Int = 30,
    val defaultAffiliatePercent: Int = 15,
    val turboMovesPerPlayer: Int = 24
)

class AdminRepository(context: Context) {
    private val prefs = context.getSharedPreferences("ludo_crown_admin_v4", Context.MODE_PRIVATE)
    private val gson = Gson()
    private val timeFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")
    private val auditLock = Any()

    private val _config = MutableStateFlow(loadConfig())
    val config: StateFlow<AdminLiveConfig> = _config.asStateFlow()

    private val _auditLogs = MutableStateFlow(loadAuditLogs())
    val auditLogs: StateFlow<List<AdminAuditEntry>> = _auditLogs.asStateFlow()

    @Volatile private var lastLocalWriteMs: Long = 0L

    var onPublishConfigToCloud: ((cfg: AdminLiveConfig, json: String, action: String, details: String) -> Unit)? = null

    private fun nowTime(): String = try { LocalTime.now().format(timeFmt) } catch (_: Exception) { "00:00:00" }

    // Sanitize ALL Gson-deserialized non-null String/Collection fields so partial JSON NEVER causes NPE!
    @Suppress("USELESS_ELVIS")
    private fun sanitize(raw: AdminLiveConfig): AdminLiveConfig {
        val d = AdminLiveConfig()
        val safePromos = (raw.promoCodes ?: d.promoCodes).mapNotNull { p ->
            val code = (p?.code ?: "").trim()
            if (code.isEmpty()) null else p.copy(code = code)
        }
        return raw.copy(
            adminPin = raw.adminPin ?: "",
            maintenanceMessage = raw.maintenanceMessage ?: d.maintenanceMessage,
            globalAnnouncement = raw.globalAnnouncement ?: "",
            minRequiredVersion = raw.minRequiredVersion ?: d.minRequiredVersion,
            admobAppId = raw.admobAppId ?: d.admobAppId,
            admobBannerId = raw.admobBannerId ?: d.admobBannerId,
            admobRewardedId = raw.admobRewardedId ?: d.admobRewardedId,
            aiDifficulty = raw.aiDifficulty ?: d.aiDifficulty,
            bannedUsernames = raw.bannedUsernames ?: emptySet(),
            mutedUsernames = raw.mutedUsernames ?: emptySet(),
            promoCodes = safePromos,
            rmgAllowTestTopup = false,
            adminUpiId = raw.adminUpiId ?: d.adminUpiId,
            adminUpiName = raw.adminUpiName ?: d.adminUpiName,
            latestAppVersion = raw.latestAppVersion ?: d.latestAppVersion,
            apkDownloadUrl = raw.apkDownloadUrl ?: d.apkDownloadUrl,
            updateReleaseNotes = raw.updateReleaseNotes ?: d.updateReleaseNotes,
            classicTurnSeconds = raw.classicTurnSeconds.coerceIn(5, 60),
            rushTurnSeconds = raw.rushTurnSeconds.coerceIn(5, 30),
            turboMovesPerPlayer = raw.turboMovesPerPlayer.coerceIn(6, 60)
        )
    }

    private fun loadConfig(): AdminLiveConfig {
        val raw = prefs.getString("admin_cfg_json", null) ?: return AdminLiveConfig()
        return try {
            val parsed = gson.fromJson(raw, AdminLiveConfig::class.java) ?: return AdminLiveConfig()
            sanitize(parsed)
        } catch (_: Exception) {
            AdminLiveConfig()
        }
    }

    private fun saveConfig(cfg: AdminLiveConfig) {
        // Never persist plaintext adminPin locally on device
        val safe = cfg.copy(adminPin = "", rmgAllowTestTopup = false)
        prefs.edit().putString("admin_cfg_json", gson.toJson(safe)).apply()
    }

    private fun loadAuditLogs(): List<AdminAuditEntry> {
        val raw = prefs.getString("admin_audit_json", null) ?: return listOf(
            AdminAuditEntry("init", nowTime(), "SYSTEM", "ADMIN_READY", "Super Admin Console v7.3 initialized")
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
            val next = sanitize(transform(cur)).copy(configRev = cur.configRev + 1L)
            updated = next
            next
        }
        lastLocalWriteMs = System.currentTimeMillis()
        saveConfig(updated)
        if (broadcastToCloud) {
            // Strip local redeemedByMe flags before pushing globally (prevents locking out all players!)
            val cleanForCloud = updated.copy(
                promoCodes = updated.promoCodes.map { it.copy(redeemedByMe = false) }
            )
            onPublishConfigToCloud?.invoke(cleanForCloud, gson.toJson(cleanForCloud.copy(adminPin = "")), action, details)
        }
        logAudit(source, action, details)
    }

    fun applyRemoteCloudConfig(json: String, forceFromMongo: Boolean = false) {
        try {
            val parsed = gson.fromJson(json, AdminLiveConfig::class.java) ?: return
            val remote = sanitize(parsed)
            val current = _config.value
            if (!forceFromMongo) {
                if (current.configRev > 0L && remote.configRev < current.configRev) return
                val recentlyWrote = (System.currentTimeMillis() - lastLocalWriteMs) < 3000L
                if (recentlyWrote && remote.configRev <= current.configRev) return
            }
            val localRedeemed = current.promoCodes.filter { it.redeemedByMe }.map { it.code.uppercase() }.toSet()
            val mergedPromos = remote.promoCodes.map { p ->
                // NEVER inherit redeemedByMe=true from remote; only preserve this device's own redemptions!
                p.copy(redeemedByMe = p.code.uppercase() in localRedeemed)
            }
            val merged = remote.copy(promoCodes = mergedPromos, adminPin = "")
            if (merged == current) return
            _config.value = merged
            saveConfig(merged)
            logAudit("WEB_ADMIN", "CLOUD_CONFIG_SYNC", "Applied config rev=${merged.configRev} (maint=${merged.maintenanceMode})")
        } catch (_: Exception) {
        }
    }

    fun logAudit(source: String, action: String, details: String) = synchronized(auditLock) {
        val entry = AdminAuditEntry(
            id = "a_${System.currentTimeMillis()}",
            time = nowTime(),
            source = source,
            action = action,
            details = details
        )
        val updated = (listOf(entry) + _auditLogs.value).take(60)
        _auditLogs.value = updated
        saveAuditLogs(updated)
    }

    fun markPromoRedeemedLocally(code: String) {
        val clean = code.trim().uppercase()
        _config.update { cur ->
            val updated = cur.copy(
                promoCodes = cur.promoCodes.map { if (it.code.equals(clean, true)) it.copy(redeemedByMe = true) else it }
            )
            saveConfig(updated)
            updated
        }
    }

    fun clearLocalPromoRedemptions() {
        _config.update { cur ->
            val updated = cur.copy(promoCodes = cur.promoCodes.map { it.copy(redeemedByMe = false) })
            saveConfig(updated)
            updated
        }
    }

    fun exportConfigJson(): String = gson.toJson(_config.value.copy(adminPin = ""))
}
