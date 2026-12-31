package com.ludocrown.app.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.LocalDate

object GameCatalog {
    val diceSkins = listOf(
        DiceSkin("default", "DEFAULT", 0xFFF8FAFC, 0xFF111827, 0xFFCBD5E1, 0),
        DiceSkin("halloween", "HALLOWEEN", 0xFF1A1A1D, 0xFFFACC15, 0xFFEAB308, 1200, badge = "🎃"),
        DiceSkin("football", "FOOTBALL", 0xFFFFFFFF, 0xFF111827, 0xFF334155, 1500, badge = "⚽"),
        DiceSkin("newyear", "NEW YEAR", 0xFF1E3A8A, 0xFFFDE047, 0xFF60A5FA, 1800, badge = "🎆"),
        DiceSkin("tricolour", "TRI-COLOUR", 0xFFFF9933, 0xFF138808, 0xFFFFFFFF, 2000, badge = "🇮🇳"),
        DiceSkin("heart", "HEART", 0xFFFFF1F2, 0xFFE11D48, 0xFFFB7185, 2200, badge = "❤️"),
        DiceSkin("colors", "COLORS", 0xFF0EA5E9, 0xFFFDE047, 0xFFEC4899, 2500, badge = "🌈"),
        DiceSkin("summer", "SUMMER", 0xFFFEF3C7, 0xFF0284C7, 0xFFF59E0B, 2500, badge = "☀️"),
        DiceSkin("monsoon", "MONSOON", 0xFF0F172A, 0xFF38BDF8, 0xFF94A3B8, 2800, badge = "⛵"),
        DiceSkin("sixer", "SIXER", 0xFF991B1B, 0xFFFFFFFF, 0xFFFCA5A5, 3000, badge = "🏏"),
        DiceSkin("cricket_king", "CRICKET KING", 0xFF1D4ED8, 0xFFFACC15, 0xFF22C55E, 3500, badge = "🏆"),
        DiceSkin("diya", "DIYA", 0xFF881337, 0xFFFDE047, 0xFFFB923C, 4000, badge = "🪔")
    )

    val tokenSkins = listOf(
        TokenSkin("pin", "Classic Pin", "pin", 0),
        TokenSkin("star_disc", "Star Coin", "star", 0),
        TokenSkin("hammer", "Thunder", "hammer", 1500),
        TokenSkin("tornado", "Cyclone", "tornado", 2000),
        TokenSkin("knight", "Masked Hero", "knight", 2800),
        TokenSkin("crown_pawn", "Royal Crown", "crown", 4000)
    )

    val boardThemes = listOf(
        BoardThemeItem("classic", "Classic", 0xFFFFFFFF, 0xFFFFFFFF, 0xFFEFF6FF, 0xFFF7C631, 0),
        BoardThemeItem("nature", "Nature", 0xFFF0FDF4, 0xFFDCFCE7, 0xFFBBF7D0, 0xFF22C55E, 1500),
        BoardThemeItem("egypt", "Egypt", 0xFFFEFCE8, 0xFFFEF3C7, 0xFFFDE68A, 0xFFD97706, 2200),
        BoardThemeItem("disco", "Disco", 0xFF1E1B4B, 0xFF312E81, 0xFF4338CA, 0xFFE879F9, 3000),
        BoardThemeItem("marble", "Marble", 0xFFF5F5F4, 0xFFE7E5E4, 0xFFD6D3D1, 0xFFA8A29E, 2400),
        BoardThemeItem("candy", "Candy", 0xFFFFF1F2, 0xFFFCE7F3, 0xFFFBCFE8, 0xFFEC4899, 2500),
        BoardThemeItem("christmas", "Christmas", 0xFFECFDF5, 0xFFD1FAE5, 0xFFFEF2F2, 0xFFDC2626, 2800),
        BoardThemeItem("penguin", "Penguin", 0xFFE0F2FE, 0xFFBAE6FD, 0xFF7DD3FC, 0xFF0284C7, 2800),
        BoardThemeItem("battle", "Battle", 0xFF292524, 0xFF44403C, 0xFF57534E, 0xFFF59E0B, 3200),
        BoardThemeItem("diwali", "Diwali", 0xFF451A03, 0xFF78350F, 0xFF92400E, 0xFFFACC15, 3200),
        BoardThemeItem("pirate", "Pirate", 0xFF1C1917, 0xFF292524, 0xFF0C4A6E, 0xFFEAB308, 3500),
        BoardThemeItem("alien", "Alien", 0xFF0F172A, 0xFF1E1B4B, 0xFF064E3B, 0xFF22D3EE, 3600)
    )

    val avatars = listOf(
        AvatarItem("royal_king", "RAJNI", "🕶️", 0xFF1D4ED8, 0),
        AvatarItem("queen_crown", "PARTY GIRL", "💃", 0xFF9333EA, 0),
        AvatarItem("kitten", "KITTEN", "🐱", 0xFF0284C7, 500),
        AvatarItem("joker", "JOKER", "🤡", 0xFFB91C1C, 600),
        AvatarItem("teddy", "TEDDY", "🧸", 0xFFD97706, 700),
        AvatarItem("cool_pro", "MILO", "😎", 0xFF0369A1, 800),
        AvatarItem("sejal", "SEJAL", "👩‍🎤", 0xFFDB2777, 900),
        AvatarItem("charlie", "CHARLIE", "🕺", 0xFF7E22CE, 900),
        AvatarItem("tiger", "TIGER", "🐯", 0xFFEA580C, 1200),
        AvatarItem("cricket_champ", "CRICKET CHAMP", "🏏", 0xFF15803D, 1500),
        AvatarItem("elon", "ELON", "🧔", 0xFF334155, 1600),
        AvatarItem("mark", "MARK", "🎩", 0xFF4338CA, 1600),
        AvatarItem("jack", "JACK", "🏴‍☠️", 0xFF78350F, 1800),
        AvatarItem("ninja", "ENIGMA", "🥷", 0xFF0F172A, 2000),
        AvatarItem("fighter", "FIGHTER", "🥊", 0xFF991B1B, 2000),
        AvatarItem("roshni", "ROSHNI", "👸", 0xFFBE185D, 2200)
    )

    val frames = listOf(
        FrameItem("gold", "DEFAULT", 0xFFFFFFFF, 0xFFE2E8F0, 0),
        FrameItem("king", "KING", 0xFFF7C631, 0xFFFDE047, 0),
        FrameItem("king_pass", "KING PASS+", 0xFFEAB308, 0xFFFEF08A, 1200),
        FrameItem("carnival", "CARNIVAL", 0xFFA855F7, 0xFF38BDF8, 1200),
        FrameItem("emerald", "ELVES", 0xFF22C55E, 0xFF86EFAC, 1400),
        FrameItem("candy", "CANDY", 0xFFEF4444, 0xFFFBCFE8, 1500),
        FrameItem("rocket", "ROCKET", 0xFF6366F1, 0xFF93C5FD, 1600),
        FrameItem("diamond", "SNOW MAN", 0xFF38BDF8, 0xFFE0F2FE, 1600),
        FrameItem("royal_purple", "ROYAL", 0xFFD97706, 0xFFFCA5A5, 1800),
        FrameItem("ruby", "VALENTINE", 0xFFEC4899, 0xFFF9A8D4, 1800),
        FrameItem("balloon", "BALLOON", 0xFF14B8A6, 0xFFFDE047, 2000),
        FrameItem("pastel", "PASTEL", 0xFFF472B6, 0xFF60A5FA, 2000),
        FrameItem("summer", "SUMMER", 0xFFF97316, 0xFF38BDF8, 2200),
        FrameItem("cyber", "CYBER BEAT", 0xFFC026D3, 0xFF22D3EE, 2500),
        FrameItem("cricket", "CRICKET", 0xFF16A34A, 0xFFFACC15, 2800),
        FrameItem("champion", "CHAMPION", 0xFFF59E0B, 0xFFFEF08A, 3200)
    )

    val emojis = listOf(
        EmojiPackItem("e_laugh", "Haha!", "😂", 0),
        EmojiPackItem("e_fire", "On Fire", "🔥", 0),
        EmojiPackItem("e_clap", "Well Played", "👏", 0),
        EmojiPackItem("e_cry", "Oh No!", "😭", 0),
        EmojiPackItem("e_angry", "Revenge!", "😡", 0),
        EmojiPackItem("e_cool", "Boss Move", "😎", 0),
        EmojiPackItem("e_crown", "King!", "👑", 500),
        EmojiPackItem("e_shock", "Whoa!", "😱", 500),
        EmojiPackItem("e_heart", "Respect", "❤️", 500),
        EmojiPackItem("e_party", "Boom!", "🎉", 800),
        EmojiPackItem("e_mind", "Genius", "🤯", 800),
        EmojiPackItem("e_wink", "Easy!", "😉", 800)
    )

    val quickChats = listOf(
        QuickChatItem("c_gl", "Good Luck! 🎲", 0),
        QuickChatItem("c_nice", "Nice Move! 👏", 0),
        QuickChatItem("c_oops", "Oops! 😅", 0),
        QuickChatItem("c_hurry", "Play Fast! ⏱️", 0),
        QuickChatItem("c_gg", "Well Played! 🏆", 0),
        QuickChatItem("c_haha", "Haha caught you! 😂", 0),
        QuickChatItem("c_rematch", "Rematch? 🔥", 400),
        QuickChatItem("c_king", "I am the Ludo Crown! 👑", 600)
    )

    val dailyBonusRewards = listOf(
        250, 500, 750, 1000, 1500, 2000, 5000
    )

    val spinSlices = listOf(
        "500 🪙" to 500,
        "100 🪙" to 100,
        "25 💎" to -25,
        "1000 🪙" to 1000,
        "250 🪙" to 250,
        "50 💎" to -50,
        "2000 🪙" to 2000,
        "300 🪙" to 300
    )

    val defaultAddaRooms = listOf(
        AddaRoom("adda_1", "Desi Ludo Adda 🎲", "Rohan_King", "Classic 4P & Voice Masti", 48, listOf("Rohan_King", "Priya99", "Vikram_Pro"), "Hindi / EN"),
        AddaRoom("adda_2", "2v2 Team Up Squad ⚔️", "Aarav_Boss", "Find active Team Up partners!", 31, listOf("Aarav_Boss", "Neha_Star"), "Hindi"),
        AddaRoom("adda_3", "Midnight Rush Club ⚡", "Kabir_X", "Quick & Rush High Stakes", 64, listOf("Kabir_X", "Simran", "Dev_07", "Ankit"), "English"),
        AddaRoom("adda_4", "6P Mega Board Party 🌈", "Meera_Queen", "Hexagon 6-Player Fun Room", 22, listOf("Meera_Queen", "Sahil"), "Hinglish")
    )

    val defaultFriends = listOf(
        FriendEntry("f1", "Aarav Sharma", "😎", 8, true, "Room code bhej bhai, 4P khelte hain!"),
        FriendEntry("f2", "Priya Verma", "👸", 12, true, "Nice capture last match 😂"),
        FriendEntry("f3", "Vikram Singh", "🐯", 6, false, "Kal Team Up karenge!"),
        FriendEntry("f4", "Kabir Patel", "🥷", 15, true, "Snakes & Ladders rematch?")
    )
}

class GameRepository(context: Context) {
    private val prefs = context.getSharedPreferences("ludo_crown_prefs_v1", Context.MODE_PRIVATE)
    private val gson = Gson()

    private val _profile = MutableStateFlow(loadProfile())
    val profile: StateFlow<PlayerProfile> = _profile.asStateFlow()

    val deviceId: String by lazy {
        prefs.getString("device_uuid", null) ?: run {
            val fresh = "DEV_" + java.util.UUID.randomUUID().toString().replace("-", "").take(12).uppercase()
            prefs.edit().putString("device_uuid", fresh).apply()
            fresh
        }
    }

    // --- Signed Session Auth Token & First-Launch Gate / Switch Account ---
    fun getAuthToken(): String = prefs.getString("auth_token", "") ?: ""

    fun saveAuthToken(token: String) {
        prefs.edit().putString("auth_token", token).apply()
    }

    fun hasPassedAuthGate(): Boolean {
        return prefs.getBoolean("auth_gate_passed", false) || _profile.value.linkedEmail.isNotBlank()
    }

    fun markAuthGatePassed(passed: Boolean = true) {
        prefs.edit().putBoolean("auth_gate_passed", passed).apply()
    }

    fun logoutAndResetForSwitch() {
        prefs.edit()
            .remove("auth_token")
            .remove("applied_grant_ids")
            .remove("history_json")
            .putBoolean("auth_gate_passed", false)
            .apply()
        clearLocalMatchRecovery()
        _history.value = emptyList()
        val freshGuest = PlayerProfile(name = "Guest_${(100..999).random()}")
        _profile.value = freshGuest
        saveProfile(freshGuest)
    }

    fun recordAlreadyAppliedGrantIds(ids: List<String>) = synchronized(grantLock) {
        if (ids.isEmpty()) return
        val merged = (getAppliedGrantIds() + ids.filter { it.isNotBlank() }).distinct().takeLast(120)
        prefs.edit().putString("applied_grant_ids", merged.joinToString(",")).apply()
    }

    fun saveMatchRecovery(roomCode: String, launchJson: String, stateJson: String) {
        prefs.edit()
            .putString("rec_room_code", roomCode)
            .putString("rec_launch_json", launchJson)
            .putString("rec_state_json", stateJson)
            .putLong("rec_saved_ms", System.currentTimeMillis())
            .apply()
    }

    fun loadLocalMatchRecovery(): MatchRecoveryPayload? {
        val savedAt = prefs.getLong("rec_saved_ms", 0L)
        if (System.currentTimeMillis() - savedAt > 10 * 60 * 1000L) return null
        val rc = prefs.getString("rec_room_code", null) ?: return null
        val lj = prefs.getString("rec_launch_json", null) ?: return null
        val sj = prefs.getString("rec_state_json", null) ?: return null
        return MatchRecoveryPayload(rc, lj, sj)
    }

    fun clearLocalMatchRecovery() {
        prefs.edit()
            .remove("rec_room_code")
            .remove("rec_launch_json")
            .remove("rec_state_json")
            .remove("rec_saved_ms")
            .apply()
    }

    private val _history = MutableStateFlow(loadHistory())
    val history: StateFlow<List<MatchRecord>> = _history.asStateFlow()

    private val _friends = MutableStateFlow(loadFriends())
    val friends: StateFlow<List<FriendEntry>> = _friends.asStateFlow()

    private val _chatMessages = MutableStateFlow(
        mapOf(
            "f1" to listOf(
                ChatMsg("m1", "Aarav Sharma", false, "Hey! Ludo Crown khelna hai?", "5m ago"),
                ChatMsg("m2", "You", true, "Haan aaja, Friends room bana raha hoon!", "2m ago")
            ),
            "f2" to listOf(
                ChatMsg("m3", "Priya Verma", false, "Nice capture last match 😂", "12m ago")
            )
        )
    )
    val chatMessages: StateFlow<Map<String, List<ChatMsg>>> = _chatMessages.asStateFlow()

    private val _addaRooms = MutableStateFlow(GameCatalog.defaultAddaRooms)
    val addaRooms: StateFlow<List<AddaRoom>> = _addaRooms.asStateFlow()

    @Suppress("USELESS_ELVIS")
    private fun sanitizeProfile(raw: PlayerProfile): PlayerProfile {
        val d = PlayerProfile()
        return raw.copy(
            name = (raw.name ?: d.name).ifBlank { d.name },
            country = raw.country ?: d.country,
            avatarImagePath = raw.avatarImagePath ?: "",
            statusBio = raw.statusBio ?: "",
            voiceGender = raw.voiceGender ?: "Male",
            equippedDiceId = raw.equippedDiceId ?: d.equippedDiceId,
            equippedTokenId = raw.equippedTokenId ?: d.equippedTokenId,
            equippedThemeId = raw.equippedThemeId ?: d.equippedThemeId,
            equippedAvatarId = raw.equippedAvatarId ?: d.equippedAvatarId,
            equippedFrameId = raw.equippedFrameId ?: d.equippedFrameId,
            ownedItems = raw.ownedItems ?: d.ownedItems,
            language = raw.language ?: d.language,
            searchPrivacy = raw.searchPrivacy ?: d.searchPrivacy,
            claimedSeasonTiers = raw.claimedSeasonTiers ?: emptySet(),
            claimedGoalIds = raw.claimedGoalIds ?: emptySet(),
            linkedEmail = raw.linkedEmail ?: "",
            loginProvider = raw.loginProvider ?: "Guest",
            kycStatus = raw.kycStatus ?: "UNVERIFIED",
            kycFullName = raw.kycFullName ?: "",
            kycPan = raw.kycPan ?: "",
            kycAadhaarLast4 = raw.kycAadhaarLast4 ?: "",
            kycUpiId = raw.kycUpiId ?: "",
            referralCode = raw.referralCode ?: d.referralCode,
            referredBy = raw.referredBy ?: "",
            userCode = raw.userCode ?: "",
            vipTier = raw.vipTier ?: "BRONZE"
        )
    }

    private fun rollOverDailyCountersIfNeeded(p: PlayerProfile): PlayerProfile {
        val today = try { LocalDate.now().toEpochDay() } catch (_: Exception) { 0L }
        if (today <= 0L) return p
        var cur = p
        if (cur.lastSpinEpochDay < today) {
            cur = cur.copy(freeSpinsLeft = 2, lastSpinEpochDay = today)
        }
        if (cur.lastGoalsEpochDay < today) {
            cur = cur.copy(
                matchesToday = 0,
                capturesToday = 0,
                sixesToday = 0,
                winsToday = 0,
                claimedGoalIds = emptySet(),
                adRewardsToday = 0,
                lastGoalsEpochDay = today
            )
        }
        return cur
    }

    private fun loadProfile(): PlayerProfile {
        val raw = prefs.getString("profile_json", null) ?: return rollOverDailyCountersIfNeeded(PlayerProfile())
        return try {
            val parsed = gson.fromJson(raw, PlayerProfile::class.java) ?: return PlayerProfile()
            var clean = rollOverDailyCountersIfNeeded(sanitizeProfile(parsed))
            // One-time cleanup: clear legacy fake default stats (12 played / 7 won / 19 captures) so Profile shows 100% real data
            if (!prefs.getBoolean("real_stats_v77_migrated", false)) {
                prefs.edit().putBoolean("real_stats_v77_migrated", true).apply()
                if (clean.gamesPlayed == 12 && clean.gamesWon == 7 && clean.captures == 19) {
                    clean = clean.copy(
                        level = 1,
                        xp = 0,
                        gamesPlayed = 0,
                        gamesWon = 0,
                        twoPlayerWins = 0,
                        fourPlayerWins = 0,
                        captures = 0,
                        winStreak = 0,
                        seasonXp = if (clean.seasonXp == 350) 0 else clean.seasonXp
                    )
                    saveProfile(clean)
                }
            }
            clean
        } catch (_: Exception) {
            PlayerProfile()
        }
    }

    private fun saveProfile(p: PlayerProfile) {
        prefs.edit().putString("profile_json", gson.toJson(p)).apply()
    }

    private fun loadHistory(): List<MatchRecord> {
        val raw = prefs.getString("history_json", null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<MatchRecord>>() {}.type
            gson.fromJson(raw, type) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveHistory(list: List<MatchRecord>) {
        prefs.edit().putString("history_json", gson.toJson(list.take(30))).apply()
    }

    private fun loadFriends(): List<FriendEntry> {
        val raw = prefs.getString("friends_json", null) ?: return GameCatalog.defaultFriends
        return try {
            val type = object : TypeToken<List<FriendEntry>>() {}.type
            gson.fromJson(raw, type) ?: GameCatalog.defaultFriends
        } catch (_: Exception) {
            GameCatalog.defaultFriends
        }
    }

    fun updateProfile(transform: (PlayerProfile) -> PlayerProfile) {
        _profile.update { current ->
            val updated = normalizeLevel(transform(current))
            saveProfile(updated)
            updated
        }
    }

    private fun normalizeLevel(p: PlayerProfile): PlayerProfile {
        var lvl = p.level
        var xp = p.xp
        while (xp >= lvl * 200) {
            xp -= lvl * 200
            lvl++
        }
        return p.copy(level = lvl, xp = xp)
    }

    fun addCoins(amount: Int) = updateProfile {
        it.copy(coins = (it.coins + amount).coerceAtLeast(0))
    }

    fun addDiamonds(amount: Int) = updateProfile {
        it.copy(diamonds = (it.diamonds + amount).coerceAtLeast(0))
    }

    // --- Real Money Gaming (RMG) 3-Bucket INR Wallet Operations ---
    fun debitCashEntry(entryInr: Double, bonusUsablePercent: Int): CashSplitResult {
        val split = RmgWalletMath.computeEntrySplit(_profile.value, entryInr, bonusUsablePercent)
        if (!split.ok) return split
        updateProfile { cur ->
            cur.copy(
                cashBonus = (cur.cashBonus - split.usedBonus).coerceAtLeast(0.0),
                cashDeposit = (cur.cashDeposit - split.usedDeposit).coerceAtLeast(0.0),
                cashWinnings = (cur.cashWinnings - split.usedWinnings).coerceAtLeast(0.0)
            )
        }
        return split
    }

    fun creditCashWinnings(amountInr: Double) = updateProfile {
        it.copy(cashWinnings = (it.cashWinnings + amountInr).coerceAtLeast(0.0))
    }

    fun creditCashDeposit(amountInr: Double) = updateProfile {
        it.copy(cashDeposit = (it.cashDeposit + amountInr).coerceAtLeast(0.0))
    }

    fun creditCashBonus(amountInr: Double) = updateProfile {
        it.copy(cashBonus = (it.cashBonus + amountInr).coerceAtLeast(0.0))
    }

    fun applyServerWallet(
        cashDeposit: Double,
        cashWinnings: Double,
        cashBonus: Double,
        kycStatus: String,
        referralCode: String,
        noAds: Boolean = false,
        kingPass: Boolean = false,
        userCode: String = "",
        vipTier: String = "",
        vipCashbackPct: Int = -1,
        dailyDepositLimitInr: Int = -1
    ) = updateProfile { cur ->
        cur.copy(
            cashDeposit = cashDeposit.coerceAtLeast(0.0),
            cashWinnings = cashWinnings.coerceAtLeast(0.0),
            cashBonus = cashBonus.coerceAtLeast(0.0),
            kycStatus = kycStatus.ifBlank { cur.kycStatus },
            referralCode = referralCode.ifBlank { cur.referralCode },
            noAds = cur.noAds || noAds,
            kingPassActive = cur.kingPassActive || kingPass,
            userCode = userCode.ifBlank { cur.userCode },
            vipTier = vipTier.ifBlank { cur.vipTier },
            vipCashbackPct = if (vipCashbackPct >= 0) vipCashbackPct else cur.vipCashbackPct,
            dailyDepositLimitInr = if (dailyDepositLimitInr >= 0) dailyDepositLimitInr else cur.dailyDepositLimitInr
        )
    }

    fun applyFullCloudAccount(
        playerId: String,
        name: String,
        userCode: String,
        loginProvider: String,
        coins: Int,
        diamonds: Int,
        level: Int,
        xp: Int,
        gamesPlayed: Int,
        gamesWon: Int,
        captures: Int,
        noAds: Boolean,
        kingPass: Boolean,
        cashDeposit: Double,
        cashWinnings: Double,
        cashBonus: Double,
        kycStatus: String,
        referralCode: String,
        vipTier: String,
        vipCashbackPct: Int,
        ownedItems: Set<String>,
        dailyDepositLimitInr: Int = 0
    ) = updateProfile { cur ->
        // Build clean profile from defaults (keeping only device audio/language prefs) so prior user's KYC/items NEVER leak!
        val defaults = PlayerProfile()
        rollOverDailyCountersIfNeeded(
            defaults.copy(
                soundFx = cur.soundFx,
                bgMusic = cur.bgMusic,
                vibration = cur.vibration,
                language = cur.language,
                linkedEmail = playerId,
                name = name.ifBlank { defaults.name },
                userCode = userCode,
                loginProvider = loginProvider.ifBlank { "Account" },
                coins = coins.coerceAtLeast(0),
                diamonds = diamonds.coerceAtLeast(0),
                level = level.coerceAtLeast(1),
                xp = xp.coerceAtLeast(0),
                gamesPlayed = gamesPlayed.coerceAtLeast(0),
                gamesWon = gamesWon.coerceAtLeast(0),
                captures = captures.coerceAtLeast(0),
                noAds = noAds,
                kingPassActive = kingPass,
                cashDeposit = cashDeposit.coerceAtLeast(0.0),
                cashWinnings = cashWinnings.coerceAtLeast(0.0),
                cashBonus = cashBonus.coerceAtLeast(0.0),
                kycStatus = kycStatus.ifBlank { "UNVERIFIED" },
                referralCode = referralCode.ifBlank { defaults.referralCode },
                vipTier = vipTier.ifBlank { "BRONZE" },
                vipCashbackPct = vipCashbackPct.coerceAtLeast(0),
                ownedItems = defaults.ownedItems + ownedItems,
                dailyDepositLimitInr = dailyDepositLimitInr.coerceAtLeast(0)
            )
        )
    }

    // --- Durable Grant Deduplication (Zero Double Credit, Zero Overwrite!) ---
    private val grantLock = Any()

    fun getAppliedGrantIds(): List<String> = synchronized(grantLock) {
        val raw = prefs.getString("applied_grant_ids", "") ?: ""
        if (raw.isBlank()) emptyList() else raw.split(",").filter { it.isNotBlank() }
    }

    fun hasAppliedGrant(grantId: String): Boolean = synchronized(grantLock) {
        if (grantId.isBlank()) return false
        grantId in getAppliedGrantIds()
    }

    fun applyDeduplicatedGrant(grantId: String, coinsDelta: Int, diamondsDelta: Int): Boolean {
        return applyDeduplicatedWalletEdit(
            grantId = grantId,
            mode = "DELTA",
            coinsDelta = coinsDelta,
            diamondsDelta = diamondsDelta
        )
    }

    fun applyDeduplicatedWalletEdit(
        grantId: String,
        mode: String = "DELTA",
        coinsDelta: Int = 0,
        diamondsDelta: Int = 0,
        setCoins: Int? = null,
        setDiamonds: Int? = null
    ): Boolean = synchronized(grantLock) {
        val isSet = mode.equals("SET", ignoreCase = true)
        val hasWork = if (isSet) (setCoins != null || setDiamonds != null) else (coinsDelta != 0 || diamondsDelta != 0)
        if (!hasWork) return false
        if (grantId.isNotBlank()) {
            val curIds = getAppliedGrantIds()
            if (grantId in curIds) return false
            val nextIds = (curIds + grantId).takeLast(120)
            prefs.edit().putString("applied_grant_ids", nextIds.joinToString(",")).apply()
        }
        updateProfile { cur ->
            if (isSet) {
                cur.copy(
                    coins = (setCoins ?: cur.coins).coerceAtLeast(0),
                    diamonds = (setDiamonds ?: cur.diamonds).coerceAtLeast(0)
                )
            } else {
                cur.copy(
                    coins = (cur.coins + coinsDelta).coerceAtLeast(0),
                    diamonds = (cur.diamonds + diamondsDelta).coerceAtLeast(0)
                )
            }
        }
        return true
    }

    fun buyOrEquipItem(category: InventoryCategory, itemId: String, priceCoins: Int): Boolean {
        val p = _profile.value
        val alreadyOwned = itemId in p.ownedItems || priceCoins == 0
        if (!alreadyOwned && p.coins < priceCoins) return false

        updateProfile { cur ->
            val newOwned = cur.ownedItems + itemId
            val newCoins = if (alreadyOwned) cur.coins else cur.coins - priceCoins
            when (category) {
                InventoryCategory.DICE -> cur.copy(coins = newCoins, ownedItems = newOwned, equippedDiceId = itemId)
                InventoryCategory.TOKENS -> cur.copy(coins = newCoins, ownedItems = newOwned, equippedTokenId = itemId)
                InventoryCategory.THEMES -> cur.copy(coins = newCoins, ownedItems = newOwned, equippedThemeId = itemId)
                InventoryCategory.AVATARS -> cur.copy(coins = newCoins, ownedItems = newOwned, equippedAvatarId = itemId)
                InventoryCategory.FRAMES -> cur.copy(coins = newCoins, ownedItems = newOwned, equippedFrameId = itemId)
                else -> cur.copy(coins = newCoins, ownedItems = newOwned)
            }
        }
        return true
    }

    fun recordMatchResult(
        modeLabel: String,
        won: Boolean,
        rank: Int,
        playerCount: Int,
        coinsDelta: Int,
        capturesMade: Int,
        sixesRolled: Int,
        opponentName: String,
        recordedMoves: List<RecordedMoveStep> = emptyList(),
        fairnessSeedHash: String = ""
    ) {
        val xpGain = if (won) 120 else 45
        updateProfile { cur ->
            cur.copy(
                coins = (cur.coins + coinsDelta).coerceAtLeast(0),
                xp = cur.xp + xpGain,
                seasonXp = cur.seasonXp + xpGain,
                gamesPlayed = cur.gamesPlayed + 1,
                gamesWon = cur.gamesWon + if (won) 1 else 0,
                twoPlayerWins = cur.twoPlayerWins + if (won && playerCount == 2) 1 else 0,
                fourPlayerWins = cur.fourPlayerWins + if (won && playerCount >= 4) 1 else 0,
                captures = cur.captures + capturesMade,
                winStreak = if (won) cur.winStreak + 1 else 0,
                matchesToday = cur.matchesToday + 1,
                capturesToday = cur.capturesToday + capturesMade,
                sixesToday = cur.sixesToday + sixesRolled,
                winsToday = cur.winsToday + if (won) 1 else 0
            )
        }
        val rec = MatchRecord(
            id = "m_${System.currentTimeMillis()}",
            modeLabel = modeLabel,
            won = won,
            rank = rank,
            coinsDelta = coinsDelta,
            opponentName = opponentName,
            timestamp = System.currentTimeMillis(),
            fairnessSeedHash = fairnessSeedHash.ifBlank { "PF_${System.currentTimeMillis().toString(16).uppercase()}" },
            recordedMoves = recordedMoves.take(250)
        )
        val updated = listOf(rec) + _history.value
        _history.value = updated
        saveHistory(updated)
    }

    fun getDailyGoals(): List<DailyGoal> {
        val p = rollOverDailyCountersIfNeeded(_profile.value)
        if (p != _profile.value) {
            _profile.value = p
            saveProfile(p)
        }
        return listOf(
            DailyGoal("g_play2", "Play 2 Ludo Matches", 2, p.matchesToday.coerceAtMost(2), 400, 80, "g_play2" in p.claimedGoalIds),
            DailyGoal("g_cap3", "Capture 3 Opponent Tokens", 3, p.capturesToday.coerceAtMost(3), 600, 100, "g_cap3" in p.claimedGoalIds),
            DailyGoal("g_six5", "Roll 5 Sixes in Matches", 5, p.sixesToday.coerceAtMost(5), 500, 90, "g_six5" in p.claimedGoalIds),
            DailyGoal("g_win1", "Win 1 Match Today", 1, p.winsToday.coerceAtMost(1), 800, 150, "g_win1" in p.claimedGoalIds)
        )
    }

    fun consumeFreeSpin(): Boolean {
        val rolled = rollOverDailyCountersIfNeeded(_profile.value)
        if (rolled.freeSpinsLeft <= 0) {
            if (rolled != _profile.value) { _profile.value = rolled; saveProfile(rolled) }
            return false
        }
        val next = rolled.copy(freeSpinsLeft = (rolled.freeSpinsLeft - 1).coerceAtLeast(0))
        _profile.value = next
        saveProfile(next)
        return true
    }

    fun claimDailyGoal(goal: DailyGoal): Boolean {
        if (goal.claimed || goal.progress < goal.target) return false
        updateProfile { cur ->
            cur.copy(
                coins = cur.coins + goal.rewardCoins,
                xp = cur.xp + goal.rewardXp,
                seasonXp = cur.seasonXp + goal.rewardXp,
                claimedGoalIds = cur.claimedGoalIds + goal.id
            )
        }
        return true
    }

    fun getSeasonTiers(): List<SeasonTier> {
        val p = _profile.value
        return (1..15).map { tier ->
            val coins = tier * 350
            val diamonds = if (tier % 3 == 0) tier * 5 else 0
            SeasonTier(
                tier = tier,
                xpRequired = tier * 150,
                rewardLabel = if (diamonds > 0) "$coins 🪙 + $diamonds 💎" else "$coins 🪙",
                rewardCoins = coins,
                rewardDiamonds = diamonds,
                claimed = tier in p.claimedSeasonTiers
            )
        }
    }

    fun claimSeasonTier(tier: SeasonTier): Boolean {
        val p = _profile.value
        if (tier.claimed || p.seasonXp < tier.xpRequired) return false
        updateProfile { cur ->
            cur.copy(
                coins = cur.coins + tier.rewardCoins,
                diamonds = cur.diamonds + tier.rewardDiamonds,
                claimedSeasonTiers = cur.claimedSeasonTiers + tier.tier
            )
        }
        return true
    }

    fun canClaimDailyBonus(): Boolean {
        val today = LocalDate.now().toEpochDay()
        return _profile.value.lastDailyBonusEpochDay < today
    }

    fun claimDailyBonus(): Int {
        if (!canClaimDailyBonus()) return 0
        val today = LocalDate.now().toEpochDay()
        val p = _profile.value
        val dayIdx = ((p.dailyBonusDay - 1).coerceIn(0, 6))
        val reward = GameCatalog.dailyBonusRewards[dayIdx]
        val nextDay = if (p.dailyBonusDay >= 7) 1 else p.dailyBonusDay + 1
        updateProfile { cur ->
            cur.copy(
                coins = cur.coins + reward,
                dailyBonusDay = nextDay,
                lastDailyBonusEpochDay = today
            )
        }
        return reward
    }

    fun sendFriendMessage(friendId: String, text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val newMsg = ChatMsg("m_${System.currentTimeMillis()}", "You", true, trimmed, "Just now")
        _chatMessages.update { map ->
            val cur = map[friendId].orEmpty()
            map + (friendId to (cur + newMsg))
        }
        _friends.update { list ->
            list.map { if (it.id == friendId) it.copy(lastMessage = trimmed) else it }
        }
    }

    fun addFriendByName(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val entry = FriendEntry(
            id = "f_${System.currentTimeMillis()}",
            name = clean,
            avatarEmoji = listOf("🤴", "👸", "😎", "🐯", "🦁").random(),
            level = (2..18).random(),
            online = true,
            lastMessage = "Added as friend! Say hi 👋"
        )
        val updated = listOf(entry) + _friends.value
        _friends.value = updated
        prefs.edit().putString("friends_json", gson.toJson(updated)).apply()
    }

    fun createAddaRoom(title: String, topic: String) {
        val room = AddaRoom(
            id = "adda_${System.currentTimeMillis()}",
            title = title.ifBlank { "Royal Ludo Lounge 🎙️" },
            hostName = _profile.value.name,
            topic = topic.ifBlank { "Open Voice Chat & Ludo" },
            listeners = 1,
            speakers = listOf(_profile.value.name),
            language = _profile.value.language
        )
        _addaRooms.update { listOf(room) + it }
    }

    // Export only safe preferences/cosmetics (never allow unsigned Base64 forgery of coins/cash/KYC/VIP!)
    fun exportSyncCode(): String {
        val p = _profile.value
        val safeMap = mapOf(
            "name" to p.name,
            "country" to p.country,
            "language" to p.language,
            "equippedDiceId" to p.equippedDiceId,
            "equippedTokenId" to p.equippedTokenId,
            "equippedThemeId" to p.equippedThemeId,
            "equippedAvatarId" to p.equippedAvatarId,
            "equippedFrameId" to p.equippedFrameId
        )
        return android.util.Base64.encodeToString(gson.toJson(safeMap).toByteArray(Charsets.UTF_8), android.util.Base64.NO_WRAP)
    }

    fun importSyncCode(code: String): Boolean {
        return try {
            val bytes = android.util.Base64.decode(code.trim(), android.util.Base64.DEFAULT)
            val obj = org.json.JSONObject(String(bytes, Charsets.UTF_8))
            // SECURITY: Only restore display/cosmetic preferences (coins/cash/KYC/VIP MUST come from verified MongoDB Login!)
            updateProfile { cur ->
                cur.copy(
                    name = obj.optString("name", cur.name).take(24).ifBlank { cur.name },
                    country = obj.optString("country", cur.country).take(32).ifBlank { cur.country },
                    language = obj.optString("language", cur.language).take(16).ifBlank { cur.language },
                    equippedDiceId = obj.optString("equippedDiceId", cur.equippedDiceId).let { if (it in cur.ownedItems) it else cur.equippedDiceId },
                    equippedTokenId = obj.optString("equippedTokenId", cur.equippedTokenId).let { if (it in cur.ownedItems) it else cur.equippedTokenId },
                    equippedThemeId = obj.optString("equippedThemeId", cur.equippedThemeId).let { if (it in cur.ownedItems) it else cur.equippedThemeId },
                    equippedAvatarId = obj.optString("equippedAvatarId", cur.equippedAvatarId).let { if (it in cur.ownedItems) it else cur.equippedAvatarId },
                    equippedFrameId = obj.optString("equippedFrameId", cur.equippedFrameId).let { if (it in cur.ownedItems) it else cur.equippedFrameId }
                )
            }
            true
        } catch (_: Exception) {
            false
        }
    }
}
