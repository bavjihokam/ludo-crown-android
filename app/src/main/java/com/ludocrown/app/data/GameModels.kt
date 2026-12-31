package com.ludocrown.app.data

import androidx.compose.ui.graphics.Color

enum class BottomTab { HOME, EVENT, ADDA, INVENTORY, SOCIAL }

enum class LudoRuleVariant(val label: String, val desc: String) {
    CLASSIC("Classic", "All 4 tokens must reach home. Roll 6 to exit yard."),
    POPULAR("Popular", "Classic Ludo + Dice Re-Roll & Shield Power-Ups using Diamonds!"),
    SUPREME("Supreme Score", "Zupee-style! All 4 tokens open, +1/step, +56 capture/home, top score in 4 min wins!"),
    TURBO("Turbo 24-Moves", "Zupee Turbo! All 4 tokens open, exact 24 moves each, +1/step, +56 capture/home, top score wins!"),
    RUSH("Rush Mode", "Fast 10s turns! Start 1 token out, 2 tokens home or 3-min top score wins."),
    QUICK("Quick", "Start 1 token out! First to get 2 tokens home wins fast."),
    MASK("Mask Mode", "Mystery Masked opponents! Identities stay hidden until podium reveal.")
}

enum class MatchType {
    ONLINE, TEAM_UP, FRIENDS, COMPUTER, PASS_N_PLAY, TOURNAMENT
}

enum class BoardShape(val arms: Int, val label: String) {
    FOUR_PLAYER(4, "2P/3P/4P"),
    FIVE_PLAYER(5, "5P"),
    SIX_PLAYER(6, "6P")
}

enum class LudoColor(val displayName: String, val primary: Color, val dark: Color, val light: Color) {
    BLUE("Blue", Color(0xFF2896F3), Color(0xFF125BA8), Color(0xFF81D4FA)),
    RED("Red", Color(0xFFDF2929), Color(0xFF961111), Color(0xFFFF8A80)),
    GREEN("Green", Color(0xFF2FA347), Color(0xFF176628), Color(0xFF81C784)),
    YELLOW("Yellow", Color(0xFFF5CA23), Color(0xFFB58C06), Color(0xFFFFF176)),
    PURPLE("Purple", Color(0xFF9C27B0), Color(0xFF5C106B), Color(0xFFCE93D8)),
    ORANGE("Orange", Color(0xFFFF6D00), Color(0xFFA84200), Color(0xFFFFB74D))
}

data class PlayerSeatConfig(
    val color: LudoColor,
    val name: String,
    val isBot: Boolean,
    val teamId: Int = -1,
    val avatarIndex: Int = 0,
    val frameIndex: Int = 0
)

data class GameLaunchConfig(
    val matchType: MatchType,
    val variant: LudoRuleVariant = LudoRuleVariant.CLASSIC,
    val boardShape: BoardShape = BoardShape.FOUR_PLAYER,
    val seats: List<PlayerSeatConfig>,
    val isTeamUp: Boolean = false,
    val entryFee: Int = 0,
    val prizePool: Int = 0,
    val twoWinnersSplit: Boolean = false,
    val keepOneTokenOut: Boolean = false,
    val voiceChatEnabled: Boolean = false,
    val roomCode: String? = null,
    val tournamentRound: Int = -1,
    // Real Money Gaming (RMG) v5.0 Cash Match Stakes
    val isCashMatch: Boolean = false,
    val cashEntryInr: Double = 0.0,
    val cashPrizePoolInr: Double = 0.0,
    val cashRakeInr: Double = 0.0,
    // Real Multi-Device Multiplayer (v5.1) + Server Escrow (v6.0)
    val mySeatIndex: Int = 0, // -1 = all local human seats (Pass N Play), 0..5 = this phone's seat
    val isRemoteMultiplayer: Boolean = false,
    val activeEscrowId: String = ""
)

enum class InventoryCategory(val title: String) {
    DICE("Dice"),
    TOKENS("Tokens"),
    EMOJIS("Emojis"),
    THEMES("Themes"),
    AVATARS("Avatars"),
    FRAMES("Frames"),
    CHAT("Voice & Chat")
}

data class DiceSkin(
    val id: String,
    val name: String,
    val bodyColor: Long,
    val pipColor: Long,
    val rimColor: Long,
    val priceCoins: Int,
    val priceDiamonds: Int = 0,
    val badge: String = ""
)

data class TokenSkin(
    val id: String,
    val name: String,
    val shapeKey: String,
    val priceCoins: Int
)

data class BoardThemeItem(
    val id: String,
    val name: String,
    val boardBg: Long,
    val cellLight: Long,
    val cellTint: Long,
    val accentGold: Long,
    val priceCoins: Int
)

data class AvatarItem(
    val id: String,
    val name: String,
    val emoji: String,
    val bgHex: Long,
    val priceCoins: Int
)

data class FrameItem(
    val id: String,
    val name: String,
    val borderHex: Long,
    val glowHex: Long,
    val priceCoins: Int
)

data class EmojiPackItem(
    val id: String,
    val name: String,
    val emoji: String,
    val priceCoins: Int
)

data class QuickChatItem(
    val id: String,
    val text: String,
    val priceCoins: Int
)

data class DailyGoal(
    val id: String,
    val title: String,
    val target: Int,
    val progress: Int,
    val rewardCoins: Int,
    val rewardXp: Int,
    val claimed: Boolean
)

data class SeasonTier(
    val tier: Int,
    val xpRequired: Int,
    val rewardLabel: String,
    val rewardCoins: Int,
    val rewardDiamonds: Int,
    val claimed: Boolean
)

data class MatchRecord(
    val id: String,
    val modeLabel: String,
    val won: Boolean,
    val rank: Int,
    val coinsDelta: Int,
    val opponentName: String,
    val timestamp: Long,
    val fairnessSeedHash: String = "",
    val recordedMoves: List<RecordedMoveStep> = emptyList()
)

data class FriendEntry(
    val id: String,
    val name: String,
    val avatarEmoji: String,
    val level: Int,
    val online: Boolean,
    val lastMessage: String,
    val userCode: String = "",
    val status: String = "ACCEPTED"
)

data class ChatMsg(
    val id: String,
    val sender: String,
    val isMe: Boolean,
    val text: String,
    val timeLabel: String,
    val inviteRoomCode: String = "",
    val inviteModeLabel: String = ""
)

data class AddaRoom(
    val id: String,
    val title: String,
    val hostName: String,
    val topic: String,
    val listeners: Int,
    val speakers: List<String>,
    val language: String
)

data class PlayerProfile(
    val name: String = "Player 1",
    val level: Int = 1,
    val xp: Int = 0,
    val coins: Int = 2850,
    val diamonds: Int = 150,
    val gamesPlayed: Int = 0,
    val gamesWon: Int = 0,
    val twoPlayerWins: Int = 0,
    val fourPlayerWins: Int = 0,
    val captures: Int = 0,
    val winStreak: Int = 0,
    val country: String = "India 🇮🇳",
    val avatarImagePath: String = "",
    val statusBio: String = "",
    val voiceGender: String = "Male",
    val equippedDiceId: String = "default",
    val equippedTokenId: String = "pin",
    val equippedThemeId: String = "classic",
    val equippedAvatarId: String = "royal_king",
    val equippedFrameId: String = "gold",
    val ownedItems: Set<String> = setOf(
        "default", "pin", "star_disc", "classic", "royal_king", "queen_crown",
        "gold", "e_laugh", "e_fire", "e_clap", "e_cry", "e_angry", "e_cool",
        "c_gl", "c_nice", "c_oops", "c_hurry", "c_gg", "c_haha"
    ),
    val soundFx: Boolean = true,
    val bgMusic: Boolean = false,
    val vibration: Boolean = true,
    val language: String = "English",
    val searchPrivacy: String = "Public",
    val dailyBonusDay: Int = 1,
    val lastDailyBonusEpochDay: Long = 0L,
    val lastSpinEpochDay: Long = 0L,
    val lastGoalsEpochDay: Long = 0L,
    val freeSpinsLeft: Int = 2,
    val seasonXp: Int = 0,
    val claimedSeasonTiers: Set<Int> = emptySet(),
    val matchesToday: Int = 0,
    val capturesToday: Int = 0,
    val sixesToday: Int = 0,
    val winsToday: Int = 0,
    val claimedGoalIds: Set<String> = emptySet(),
    val unreadMailCount: Int = 2,
    val noAds: Boolean = false,
    val kingPassActive: Boolean = false,
    val linkedEmail: String = "",
    val loginProvider: String = "Guest",
    val adRewardsToday: Int = 0,
    // 3-Bucket Real Money (₹ INR) Wallet + KYC + Referral
    val cashDeposit: Double = 0.0,
    val cashWinnings: Double = 0.0,
    val cashBonus: Double = 50.0,
    val kycStatus: String = "UNVERIFIED", // UNVERIFIED | PENDING | VERIFIED | REJECTED
    val kycFullName: String = "",
    val kycPan: String = "",
    val kycAadhaarLast4: String = "",
    val kycUpiId: String = "",
    val referralCode: String = "CROWN2026",
    val referredBy: String = "",
    val referralCount: Int = 0,
    val referralEarningsInr: Double = 0.0,
    // v6.0 Pro Identity & VIP Loyalty + v7.0 Responsible Gaming Cap
    val userCode: String = "",
    val vipTier: String = "BRONZE",
    val vipCashbackPct: Int = 0,
    val lifetimeWagerInr: Double = 0.0,
    val dailyDepositLimitInr: Int = 0
) {
    val totalCashInr: Double
        get() = (cashDeposit + cashWinnings + cashBonus).coerceAtLeast(0.0)
}
