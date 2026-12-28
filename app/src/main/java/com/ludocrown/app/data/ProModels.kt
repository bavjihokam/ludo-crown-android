package com.ludocrown.app.data

/**
 * v6.0 Pro Feature Models:
 * - Real Multi-Device Friends Search
 * - In-App Support & Dispute Tickets
 * - Scheduled Multi-Human Tournaments
 * - Weekly Cash Leaderboard & VIP Cashback Tiers
 * - Match Auto-Reconnect Recovery Payload
 * - Semantic Version Comparison for Force App Update
 */

data class SocialSearchUser(
    val playerId: String,
    val userCode: String,
    val name: String,
    val level: Int,
    val gamesWon: Int,
    val online: Boolean
)

data class SupportTicketMsg(
    val sender: String, // PLAYER | ADMIN
    val senderName: String,
    val text: String,
    val createdAt: String
)

data class SupportTicketItem(
    val ticketId: String,
    val category: String,
    val refCode: String,
    val subject: String,
    val status: String, // OPEN | REPLIED | RESOLVED
    val refundedInr: Double,
    val messages: List<SupportTicketMsg>
)

data class ScheduledTournamentItem(
    val tournamentId: String,
    val title: String,
    val variant: String,
    val isCash: Boolean,
    val entryInr: Int,
    val maxPlayers: Int,
    val prizePoolInr: Int,
    val prizePoolCoins: Int,
    val roomCode: String,
    val status: String, // OPEN | LIVE | COMPLETED
    val startsAtIso: String,
    val participantsCount: Int,
    val isRegisteredByMe: Boolean,
    val participantNames: List<String>
)

data class WeeklyLeaderboardEntry(
    val rank: Int,
    val playerId: String,
    val userCode: String,
    val name: String,
    val country: String,
    val wins: Int,
    val weeklyWins: Int,
    val coins: Int,
    val vipTier: String,
    val vipCashbackPct: Int,
    val prizeInr: Int,
    val prizeCoins: Int
)

data class MatchRecoveryPayload(
    val roomCode: String,
    val launchConfigJson: String,
    val matchStateJson: String,
    val disconnectedSeats: List<Int> = emptyList()
)

object VersionChecker {
    fun compareSemVer(a: String, b: String): Int {
        val pa = a.trim().removePrefix("v").split(".").map { it.toIntOrNull() ?: 0 }
        val pb = b.trim().removePrefix("v").split(".").map { it.toIntOrNull() ?: 0 }
        val len = maxOf(pa.size, pb.size)
        for (i in 0 until len) {
            val va = pa.getOrElse(i) { 0 }
            val vb = pb.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }
}
