package com.ludocrown.app.data

data class LiveLobbyCounts(
    val onlineTotal: Int = 0,
    val teamUpTotal: Int = 0,
    val friendsTotal: Int = 0,
    val cashTotal: Int = 0,
    val totalActivePlayers: Int = 0,
    val livePlayingMatches: Int = 0
)

data class ActiveRoomPlayer(
    val seatIndex: Int,
    val playerId: String,
    val name: String,
    val colorName: String,
    val isBot: Boolean = false,
    val teamId: Int = -1
)

data class ActiveRoomInfo(
    val roomCode: String,
    val mode: String, // ONLINE | TEAM_UP | FRIENDS | CASH | PRIVATE_CASH | TOURNAMENT
    val variant: String = "CLASSIC",
    val boardShape: String = "FOUR_PLAYER",
    val maxPlayers: Int = 2,
    val isTeamUp: Boolean = false,
    val isCashMatch: Boolean = false,
    val entryFee: Int = 0,
    val prizePool: Int = 0,
    val cashEntryInr: Double = 0.0,
    val cashPrizePoolInr: Double = 0.0,
    val cashRakeInr: Double = 0.0,
    val twoWinnersSplit: Boolean = false,
    val voiceChatEnabled: Boolean = false,
    val hostPlayerId: String = "",
    val status: String = "WAITING", // WAITING | PLAYING | FINISHED
    val players: List<ActiveRoomPlayer> = emptyList(),
    val liveSnapshot: LiveMatchSnapshot? = null
) {
    fun toGameLaunchConfig(myPlayerId: String, fallbackSeat: Int = 0): GameLaunchConfig {
        // Sort players FIRST so myIdx matches the sorted seats array index accurately!
        val sortedPlayers = players.sortedBy { it.seatIndex }
        val myIdx = sortedPlayers.indexOfFirst { it.playerId.equals(myPlayerId, ignoreCase = true) }
            .let { if (it >= 0) it else fallbackSeat.coerceIn(0, (sortedPlayers.size - 1).coerceAtLeast(0)) }

        val parsedVariant = LudoRuleVariant.entries.firstOrNull { it.name.equals(variant, true) } ?: LudoRuleVariant.CLASSIC
        val parsedShape = BoardShape.entries.firstOrNull { it.name.equals(boardShape, true) }
            ?: when (sortedPlayers.size) {
                5 -> BoardShape.FIVE_PLAYER
                6 -> BoardShape.SIX_PLAYER
                else -> BoardShape.FOUR_PLAYER
            }
        val parsedMatchType = when (mode.uppercase()) {
            "TEAM_UP" -> MatchType.TEAM_UP
            "FRIENDS", "PRIVATE_CASH" -> MatchType.FRIENDS
            "TOURNAMENT" -> MatchType.TOURNAMENT
            else -> MatchType.ONLINE
        }
        val seats = sortedPlayers.mapIndexed { idx, p ->
            val col = LudoColor.entries.firstOrNull { it.name.equals(p.colorName, true) }
                ?: LudoColor.entries[idx % LudoColor.entries.size]
            PlayerSeatConfig(
                color = col,
                name = p.name,
                isBot = p.isBot,
                teamId = p.teamId,
                avatarIndex = idx % GameCatalog.avatars.size
            )
        }
        return GameLaunchConfig(
            matchType = parsedMatchType,
            variant = parsedVariant,
            boardShape = parsedShape,
            seats = seats,
            isTeamUp = isTeamUp,
            entryFee = entryFee,
            prizePool = prizePool,
            twoWinnersSplit = twoWinnersSplit,
            voiceChatEnabled = voiceChatEnabled,
            roomCode = roomCode,
            isCashMatch = isCashMatch,
            cashEntryInr = cashEntryInr,
            cashPrizePoolInr = cashPrizePoolInr,
            cashRakeInr = cashRakeInr,
            mySeatIndex = myIdx,
            isRemoteMultiplayer = seats.count { !it.isBot } >= 2
        )
    }
}
