package com.ludocrown.app.engine

import com.ludocrown.app.data.BoardShape
import com.ludocrown.app.data.GameLaunchConfig
import com.ludocrown.app.data.LudoColor
import com.ludocrown.app.data.LudoRuleVariant
import kotlin.random.Random

/**
 * Complete Ludo Engine supporting:
 * - Standard 4-Arm 15x15 (2P / 3P / 4P / 2v2 Team Up) with Color-Matched Board Arms
 * - 5-Arm Pentagon (5P)
 * - 6-Arm Hexagon (6P)
 * - Classic, Quick, Rush, Popular, Supreme Score & Turbo Moves rules
 */
data class TokenState(
    val id: Int,           // 0..3
    val seatIndex: Int,    // index into MatchState.players
    val color: LudoColor,
    val progress: Int      // -1 = home yard, 0..outerLen-2 = main loop, outerLen-1..finishStep-1 = home stretch, finishStep = home!
)

data class PlayerInMatch(
    val seatIndex: Int,
    val armIndex: Int,     // 0..(arms-1) physical board arm
    val color: LudoColor,
    val name: String,
    val isBot: Boolean,
    val teamId: Int,       // -1 if solo, 0 or 1 in Team Up
    val avatarIndex: Int,
    val frameIndex: Int,
    val tokens: List<TokenState>,
    val finishedRank: Int = 0, // 0 = still playing, 1..N = rank
    val score: Int = 0,
    val captures: Int = 0,
    val sixes: Int = 0,
    val missedTurns: Int = 0,
    val movesLeft: Int = 24
)

enum class TurnPhase {
    WAITING_FOR_ROLL,
    ROLLING,
    WAITING_FOR_MOVE,
    ANIMATING_MOVE,
    MATCH_OVER
}

data class MoveEffect(
    val capturedColor: LudoColor? = null,
    val reachedHome: Boolean = false,
    val exitedYard: Boolean = false,
    val extraTurn: Boolean = false,
    val message: String = ""
)

data class MatchState(
    val config: GameLaunchConfig,
    val arms: Int,               // 4, 5, or 6
    val cellsPerArm: Int = 13,   // 13 cells per arm (52 for 4P, 65 for 5P, 78 for 6P)
    val homeStretchLen: Int = 5, // 5 colored home tiles + 1 finish center
    val players: List<PlayerInMatch>,
    val currentTurnSeat: Int = 0,
    val diceValue: Int = 6,
    val consecutiveSixes: Int = 0,
    val phase: TurnPhase = TurnPhase.WAITING_FOR_ROLL,
    val movableTokenIds: List<Int> = emptyList(),
    val controllingSeatForMove: Int = 0, // Usually == currentTurnSeat; in Team Up can point to partner if self finished
    val bannerText: String = "GAME START",
    val winnersOrder: List<Int> = emptyList(), // seat indices in finish order
    val winningTeamId: Int = -1,
    val rushSecondsLeft: Int = 180,
    val shieldedSeats: Set<Int> = emptySet(),
    val rerollUsedThisTurn: Boolean = false
) {
    val outerTrackLen: Int get() = arms * cellsPerArm
    val maxOuterProgress: Int get() = outerTrackLen - 2 // last outer cell before entering home stretch (50 for 4P)
    val finishProgress: Int get() = maxOuterProgress + homeStretchLen + 1 // 56 for 4P, 69 for 5P, 82 for 6P
    val tokensNeededToWin: Int get() = if (config.variant == LudoRuleVariant.QUICK || config.variant == LudoRuleVariant.RUSH) 2 else 4

    fun globalTrackIndex(armIndex: Int, progress: Int): Int? {
        if (progress < 0 || progress > maxOuterProgress) return null
        return (armIndex * cellsPerArm + progress) % outerTrackLen
    }

    fun isSafeGlobalCell(globalIndex: Int): Boolean {
        val local = globalIndex % cellsPerArm
        return local == 0 || local == 8 // Start cell (0) and Star cell (8) on every arm!
    }
}

object LudoEngine {

    /**
     * Standard 4-player 15x15 board (col, row) coordinates in 0..14 grid:
     * Arm 0 = BLUE (Bottom-Left), start at (6, 13), goes UP then clockwise
     * Arm 1 = RED (Top-Left), start at (1, 6), goes RIGHT
     * Arm 2 = GREEN (Top-Right), start at (8, 1), goes DOWN
     * Arm 3 = YELLOW (Bottom-Right), start at (13, 8), goes LEFT
     */
    val classicOuterCoords: List<Pair<Int, Int>> = listOf(
        // Arm 0 (Blue start at idx 0, Star at idx 8)
        6 to 13, 6 to 12, 6 to 11, 6 to 10, 6 to 9,
        5 to 8, 4 to 8, 3 to 8, 2 to 8, 1 to 8, 0 to 8,
        0 to 7, 0 to 6,
        // Arm 1 (Red start at idx 13, Star at idx 21)
        1 to 6, 2 to 6, 3 to 6, 4 to 6, 5 to 6,
        6 to 5, 6 to 4, 6 to 3, 6 to 2, 6 to 1, 6 to 0,
        7 to 0, 8 to 0,
        // Arm 2 (Green start at idx 26, Star at idx 34)
        8 to 1, 8 to 2, 8 to 3, 8 to 4, 8 to 5,
        9 to 6, 10 to 6, 11 to 6, 12 to 6, 13 to 6, 14 to 6,
        14 to 7, 14 to 8,
        // Arm 3 (Yellow start at idx 39, Star at idx 47)
        13 to 8, 12 to 8, 11 to 8, 10 to 8, 9 to 8,
        8 to 9, 8 to 10, 8 to 11, 8 to 12, 8 to 13, 8 to 14,
        7 to 14, 6 to 14
    )

    val classicHomeStretchCoords: Map<Int, List<Pair<Int, Int>>> = mapOf(
        0 to listOf(7 to 13, 7 to 12, 7 to 11, 7 to 10, 7 to 9), // Blue going UP
        1 to listOf(1 to 7, 2 to 7, 3 to 7, 4 to 7, 5 to 7),     // Red going RIGHT
        2 to listOf(7 to 1, 7 to 2, 7 to 3, 7 to 4, 7 to 5),     // Green going DOWN
        3 to listOf(13 to 7, 12 to 7, 11 to 7, 10 to 7, 9 to 7)  // Yellow going LEFT
    )

    val classicHomeFinishCoords: Map<Int, Pair<Float, Float>> = mapOf(
        0 to (7.5f to 8.3f), // Blue bottom triangle
        1 to (6.7f to 7.5f), // Red left triangle
        2 to (7.5f to 6.7f), // Green top triangle
        3 to (8.3f to 7.5f)  // Yellow right triangle
    )

    val classicYardTokenSlots: Map<Int, List<Pair<Float, Float>>> = mapOf(
        // Arm 0: Blue Bottom-Left (cols 0..5, rows 9..14)
        0 to listOf(2.0f to 11.0f, 4.0f to 11.0f, 2.0f to 13.0f, 4.0f to 13.0f),
        // Arm 1: Red Top-Left (cols 0..5, rows 0..5)
        1 to listOf(2.0f to 2.0f, 4.0f to 2.0f, 2.0f to 4.0f, 4.0f to 4.0f),
        // Arm 2: Green Top-Right (cols 9..14, rows 0..5)
        2 to listOf(11.0f to 2.0f, 13.0f to 2.0f, 11.0f to 4.0f, 13.0f to 4.0f),
        // Arm 3: Yellow Bottom-Right (cols 9..14, rows 9..14)
        3 to listOf(11.0f to 11.0f, 13.0f to 11.0f, 11.0f to 13.0f, 13.0f to 13.0f)
    )

    private fun classicArmForColor(color: LudoColor): Int = when (color) {
        LudoColor.BLUE -> 0
        LudoColor.RED -> 1
        LudoColor.GREEN -> 2
        LudoColor.YELLOW -> 3
        else -> 0
    }

    fun createMatch(config: GameLaunchConfig, turboMovesPerPlayer: Int = 24): MatchState {
        val arms = config.boardShape.arms
        val safeTurboMoves = turboMovesPerPlayer.coerceIn(6, 60)

        // Map each player's armIndex from their actual chosen color on Classic 4-arm boards
        // so selecting Red/Green/Yellow spawns tokens in the matching colored home yard & stretch!
        val armAssignments: List<Int> = if (arms == 4) {
            val used = mutableSetOf<Int>()
            config.seats.mapIndexed { idx, seat ->
                val preferred = classicArmForColor(seat.color)
                val chosen = if (preferred !in used) {
                    preferred
                } else if (config.seats.size == 2 && idx == 1) {
                    (used.first() + 2) % 4
                } else {
                    (0..3).first { it !in used }
                }
                used.add(chosen)
                chosen
            }
        } else {
            List(config.seats.size) { it % arms }
        }

        val isSupremeOrTurbo = config.variant == LudoRuleVariant.SUPREME || config.variant == LudoRuleVariant.TURBO
        val startOneOut = config.keepOneTokenOut ||
            config.variant == LudoRuleVariant.QUICK ||
            config.variant == LudoRuleVariant.RUSH

        val players = config.seats.mapIndexed { idx, seat ->
            val arm = armAssignments[idx]
            val tokens = (0..3).map { tId ->
                val initProg = when {
                    isSupremeOrTurbo -> 0 // Supreme / Turbo: ALL 4 tokens open on start square!
                    startOneOut && tId == 0 -> 0
                    else -> -1
                }
                TokenState(id = tId, seatIndex = idx, color = seat.color, progress = initProg)
            }
            PlayerInMatch(
                seatIndex = idx,
                armIndex = arm,
                color = seat.color,
                name = seat.name,
                isBot = seat.isBot,
                teamId = seat.teamId,
                avatarIndex = seat.avatarIndex,
                frameIndex = seat.frameIndex,
                tokens = tokens,
                movesLeft = safeTurboMoves
            )
        }

        return MatchState(
            config = config,
            arms = arms,
            players = players,
            currentTurnSeat = 0,
            phase = TurnPhase.WAITING_FOR_ROLL,
            rushSecondsLeft = if (config.variant == LudoRuleVariant.SUPREME) 240 else 180,
            bannerText = when (config.variant) {
                LudoRuleVariant.TURBO -> "⚡ Turbo ${safeTurboMoves}-Moves! Highest score wins!"
                LudoRuleVariant.SUPREME -> "⏱️ Supreme Score! Highest score in 4 min wins!"
                else -> "${players.firstOrNull()?.name ?: "Player"}'s Turn"
            }
        )
    }

    fun getMovableTokens(state: MatchState, seatIndex: Int, dice: Int): Pair<Int, List<Int>> {
        val player = state.players.getOrNull(seatIndex) ?: return seatIndex to emptyList()
        val ownMoves = findLegalTokenIds(player, dice, state.finishProgress)
        if (ownMoves.isNotEmpty()) return seatIndex to ownMoves

        // In Team Up mode, if this player has already finished all tokens, they help move their teammate's tokens!
        if (state.config.isTeamUp && player.finishedRank > 0) {
            val partner = state.players.firstOrNull {
                it.teamId == player.teamId && it.seatIndex != seatIndex && it.finishedRank == 0
            }
            if (partner != null) {
                val partnerMoves = findLegalTokenIds(partner, dice, state.finishProgress)
                if (partnerMoves.isNotEmpty()) return partner.seatIndex to partnerMoves
            }
        }
        return seatIndex to emptyList()
    }

    private fun findLegalTokenIds(player: PlayerInMatch, dice: Int, finishProgress: Int): List<Int> {
        return player.tokens.filter { token ->
            when {
                token.progress == -1 -> dice == 6
                token.progress >= finishProgress -> false
                else -> token.progress + dice <= finishProgress
            }
        }.map { it.id }
    }

    fun applyDiceRoll(state: MatchState, forcedRoll: Int? = null): MatchState {
        val roll = (forcedRoll ?: Random.nextInt(1, 7)).coerceIn(1, 6)
        val curSeat = state.currentTurnSeat
        val isTurbo = state.config.variant == LudoRuleVariant.TURBO
        val updatedPlayers = state.players.map { p ->
            if (p.seatIndex == curSeat) {
                p.copy(
                    sixes = if (roll == 6) p.sixes + 1 else p.sixes,
                    movesLeft = if (isTurbo) (p.movesLeft - 1).coerceAtLeast(0) else p.movesLeft
                )
            } else p
        }
        val newConsecutiveSixes = if (roll == 6) state.consecutiveSixes + 1 else 0

        // Rule: Three consecutive 6s forfeit turn!
        if (newConsecutiveSixes >= 3) {
            val afterState = state.copy(players = updatedPlayers, diceValue = roll, consecutiveSixes = 0)
            if (isTurbo && updatedPlayers.all { it.movesLeft <= 0 }) {
                return finishRushByTimer(afterState)
            }
            val nextSeat = findNextActiveSeat(afterState, curSeat)
            return afterState.copy(
                currentTurnSeat = nextSeat,
                phase = TurnPhase.WAITING_FOR_ROLL,
                movableTokenIds = emptyList(),
                bannerText = "Three 6s! Turn forfeited → ${updatedPlayers[nextSeat].name}"
            )
        }

        val tempState = state.copy(players = updatedPlayers, diceValue = roll, consecutiveSixes = newConsecutiveSixes)
        val (targetSeat, movable) = getMovableTokens(tempState, curSeat, roll)

        if (movable.isEmpty()) {
            if (isTurbo && updatedPlayers.all { it.movesLeft <= 0 }) {
                return finishRushByTimer(tempState)
            }
            val nextSeat = findNextActiveSeat(tempState, curSeat)
            return tempState.copy(
                currentTurnSeat = nextSeat,
                consecutiveSixes = 0,
                phase = TurnPhase.WAITING_FOR_ROLL,
                movableTokenIds = emptyList(),
                bannerText = "No valid move ($roll) → ${updatedPlayers[nextSeat].name}"
            )
        }

        return tempState.copy(
            phase = TurnPhase.WAITING_FOR_MOVE,
            controllingSeatForMove = targetSeat,
            movableTokenIds = movable,
            bannerText = "${updatedPlayers[curSeat].name} rolled $roll!"
        )
    }

    fun applyTokenMove(state: MatchState, tokenId: Int): Pair<MatchState, MoveEffect> {
        val moveSeat = state.controllingSeatForMove
        val turnSeat = state.currentTurnSeat
        val dice = state.diceValue
        val movingPlayer = state.players.getOrNull(moveSeat) ?: return state to MoveEffect()
        val token = movingPlayer.tokens.firstOrNull { it.id == tokenId }
            ?: return state to MoveEffect()

        val exitedYard = token.progress == -1
        val newProgress = if (exitedYard) 0 else (token.progress + dice).coerceAtMost(state.finishProgress)
        val reachedHome = newProgress == state.finishProgress

        var capturedColor: LudoColor? = null
        var capturedCount = 0
        val newGlobal = state.globalTrackIndex(movingPlayer.armIndex, newProgress)
        val isSafe = newGlobal != null && state.isSafeGlobalCell(newGlobal)

        val isSupreme = state.config.variant == LudoRuleVariant.SUPREME || state.config.variant == LudoRuleVariant.TURBO
        // Check captures on outer track (unless safe cell, shielded seat, or teammate!)
        var updatedPlayers = state.players.map { p ->
            if (p.seatIndex == moveSeat) {
                val newTokens = p.tokens.map { t ->
                    if (t.id == tokenId) t.copy(progress = newProgress) else t
                }
                val bonusScore = if (isSupreme) {
                    dice + (if (reachedHome) 56 else 0)
                } else {
                    (if (exitedYard) 10 else dice * 2) + (if (reachedHome) 50 else 0)
                }
                p.copy(tokens = newTokens, score = p.score + bonusScore)
            } else {
                val isTeammate = state.config.isTeamUp && p.teamId != -1 && p.teamId == movingPlayer.teamId
                val isShielded = p.seatIndex in state.shieldedSeats
                if (!isSafe && !isTeammate && !isShielded && newGlobal != null) {
                    val victims = p.tokens.filter { ot ->
                        state.globalTrackIndex(p.armIndex, ot.progress) == newGlobal
                    }
                    if (victims.isNotEmpty()) {
                        val victim = victims.first()
                        capturedColor = p.color
                        capturedCount++
                        val resetProg = if (isSupreme) 0 else -1
                        val lostPts = if (isSupreme) victim.progress.coerceAtLeast(0) else 0
                        p.copy(
                            tokens = p.tokens.map { ot ->
                                if (ot.id == victim.id) ot.copy(progress = resetProg) else ot
                            },
                            score = (p.score - lostPts).coerceAtLeast(0)
                        )
                    } else p
                } else p
            }
        }

        if (capturedCount > 0) {
            val capBonus = if (isSupreme) 56 else 40
            updatedPlayers = updatedPlayers.map { p ->
                if (p.seatIndex == turnSeat) p.copy(captures = p.captures + capturedCount, score = p.score + capBonus * capturedCount) else p
            }
        }

        // Check if movingPlayer finished
        var winnersOrder = state.winnersOrder
        val afterMovePlayer = updatedPlayers[moveSeat]
        val finishedCount = afterMovePlayer.tokens.count { it.progress >= state.finishProgress }
        if (finishedCount >= state.tokensNeededToWin && afterMovePlayer.finishedRank == 0) {
            val newRank = winnersOrder.size + 1
            winnersOrder = winnersOrder + moveSeat
            updatedPlayers = updatedPlayers.map { p ->
                if (p.seatIndex == moveSeat) p.copy(finishedRank = newRank) else p
            }
        }

        // Check match completion!
        var winningTeamId = -1
        var isMatchOver = false
        if (state.config.isTeamUp) {
            val team0Done = updatedPlayers.filter { it.teamId == 0 }.all { it.finishedRank > 0 }
            val team1Done = updatedPlayers.filter { it.teamId == 1 }.all { it.finishedRank > 0 }
            if (team0Done || team1Done) {
                winningTeamId = if (team0Done) 0 else 1
                isMatchOver = true
                // Assign losing team seats finishedRank = 2 so podium/results never treat rank 0 as Rank #1!
                updatedPlayers = updatedPlayers.map { p ->
                    if (p.teamId == winningTeamId) p.copy(finishedRank = 1)
                    else p.copy(finishedRank = 2)
                }
                winnersOrder = updatedPlayers.filter { it.teamId == winningTeamId }.map { it.seatIndex } +
                    updatedPlayers.filter { it.teamId != winningTeamId }.map { it.seatIndex }
            }
        } else {
            val remaining = updatedPlayers.filter { it.finishedRank == 0 }
            val needTwoWinners = state.config.twoWinnersSplit && updatedPlayers.size >= 4
            val nonClassicSingleEnd = state.config.variant != LudoRuleVariant.CLASSIC &&
                ((needTwoWinners && winnersOrder.size >= 2) || (!needTwoWinners && winnersOrder.isNotEmpty()))
            if (remaining.size <= 1 || nonClassicSingleEnd) {
                isMatchOver = true
                val sortedRem = remaining.sortedByDescending { p ->
                    if (isSupreme) p.score * 100 + p.captures * 10
                    else p.tokens.sumOf { if (it.progress < 0) 0 else it.progress + 1 }
                }
                var nextRank = winnersOrder.size + 1
                for (r in sortedRem) {
                    winnersOrder = winnersOrder + r.seatIndex
                    val assignRank = nextRank++
                    updatedPlayers = updatedPlayers.map { p ->
                        if (p.seatIndex == r.seatIndex) p.copy(finishedRank = assignRank) else p
                    }
                }
            }
        }

        // In Turbo Moves mode, finish automatically once all players exhaust their moves!
        if (state.config.variant == LudoRuleVariant.TURBO && !isMatchOver && updatedPlayers.all { it.movesLeft <= 0 }) {
            val finState = finishRushByTimer(state.copy(players = updatedPlayers))
            return finState to MoveEffect(
                capturedColor = capturedColor,
                reachedHome = reachedHome,
                exitedYard = exitedYard,
                extraTurn = false,
                message = finState.bannerText
            )
        }

        val extraTurn = !isMatchOver && (dice == 6 || capturedColor != null || reachedHome) &&
            (updatedPlayers[turnSeat].finishedRank == 0 || state.config.isTeamUp) &&
            (state.config.variant != LudoRuleVariant.TURBO || updatedPlayers[turnSeat].movesLeft > 0)

        val nextSeat = if (isMatchOver) turnSeat
        else if (extraTurn) turnSeat
        else findNextActiveSeat(state.copy(players = updatedPlayers), turnSeat)

        val msg = when {
            isMatchOver -> "🏆 Match Complete!"
            capturedColor != null && extraTurn -> "💥 Captured ${capturedColor!!.displayName}! Extra roll!"
            capturedColor != null -> "💥 Captured ${capturedColor!!.displayName}!"
            reachedHome && extraTurn -> "🏠 Token reached Home! Extra roll!"
            reachedHome -> "🏠 Token reached Home!"
            exitedYard && extraTurn -> "🎲 Token entered board! Extra roll!"
            dice == 6 && extraTurn -> "🎲 Rolled 6! Bonus turn!"
            else -> "${updatedPlayers[nextSeat].name}'s Turn"
        }

        // Only expire a seat's shield when turn actually advances to that seat (NOT on your own extra turn!)
        val nextShielded = if (nextSeat != turnSeat) state.shieldedSeats - nextSeat else state.shieldedSeats

        val nextState = state.copy(
            players = updatedPlayers,
            currentTurnSeat = nextSeat,
            consecutiveSixes = if (extraTurn && dice == 6) state.consecutiveSixes else 0,
            phase = if (isMatchOver) TurnPhase.MATCH_OVER else TurnPhase.WAITING_FOR_ROLL,
            movableTokenIds = emptyList(),
            winnersOrder = winnersOrder,
            winningTeamId = winningTeamId,
            shieldedSeats = nextShielded,
            rerollUsedThisTurn = false,
            bannerText = msg
        )

        val effect = MoveEffect(
            capturedColor = capturedColor,
            reachedHome = reachedHome,
            exitedYard = exitedYard,
            extraTurn = extraTurn,
            message = msg
        )
        return nextState to effect
    }

    fun finishRushByTimer(state: MatchState): MatchState {
        val isScoreMode = state.config.variant == LudoRuleVariant.SUPREME || state.config.variant == LudoRuleVariant.TURBO
        val ranked = state.players.sortedByDescending { p ->
            if (isScoreMode) p.score * 100 + p.captures * 10
            else p.score + p.tokens.sumOf { if (it.progress < 0) 0 else it.progress * 2 }
        }
        val order = ranked.map { it.seatIndex }
        val updated = state.players.map { p ->
            p.copy(finishedRank = order.indexOf(p.seatIndex) + 1)
        }
        val winner = ranked.firstOrNull()
        return state.copy(
            players = updated,
            winnersOrder = order,
            winningTeamId = winner?.teamId ?: -1,
            phase = TurnPhase.MATCH_OVER,
            bannerText = when (state.config.variant) {
                LudoRuleVariant.TURBO -> "⚡ Turbo Moves Over! ${winner?.name ?: "Player"} Wins (${winner?.score ?: 0} pts)!"
                LudoRuleVariant.SUPREME -> "⏱️ Supreme Score Over! ${winner?.name ?: "Player"} Wins (${winner?.score ?: 0} pts)!"
                else -> "⏱️ Rush Time Up! ${winner?.name ?: "Player"} Wins!"
            }
        )
    }

    /**
     * Super Admin Live Override: Immediately change the current dice value (1..6) and recalculate movable tokens!
     */
    fun adminOverrideCurrentDice(state: MatchState, newValue: Int): MatchState {
        val clamped = newValue.coerceIn(1, 6)
        val curSeat = state.currentTurnSeat
        val temp = state.copy(diceValue = clamped)
        val (targetSeat, movable) = getMovableTokens(temp, curSeat, clamped)
        return temp.copy(
            phase = if (movable.isEmpty()) TurnPhase.WAITING_FOR_ROLL else TurnPhase.WAITING_FOR_MOVE,
            controllingSeatForMove = targetSeat,
            movableTokenIds = movable,
            bannerText = "🛡️ Admin set Dice = $clamped (${state.players.getOrNull(curSeat)?.name ?: "Player"})"
        )
    }

    /**
     * Super Admin Live Override: Teleport ANY player's token (goti) to ANY exact progress (-1 = Yard, 0..finishProgress)!
     */
    fun adminTeleportToken(state: MatchState, seatIndex: Int, tokenId: Int, newProgress: Int): MatchState {
        if (seatIndex !in state.players.indices) return state
        val clampedProg = newProgress.coerceIn(-1, state.finishProgress)
        var updatedPlayers = state.players.map { p ->
            if (p.seatIndex == seatIndex) {
                val newTokens = p.tokens.map { t ->
                    if (t.id == tokenId) t.copy(progress = clampedProg) else t
                }
                p.copy(tokens = newTokens)
            } else p
        }

        // Recalculate finish status for that player
        val targetPlayer = updatedPlayers[seatIndex]
        val finCount = targetPlayer.tokens.count { it.progress >= state.finishProgress }
        var winners = state.winnersOrder
        var winningTeamId = state.winningTeamId
        var phase = state.phase

        if (finCount >= state.tokensNeededToWin && targetPlayer.finishedRank == 0) {
            val rank = winners.size + 1
            winners = winners + seatIndex
            updatedPlayers = updatedPlayers.map { p ->
                if (p.seatIndex == seatIndex) p.copy(finishedRank = rank) else p
            }
            if (state.config.isTeamUp) {
                val t0 = updatedPlayers.filter { it.teamId == 0 }.all { it.finishedRank > 0 }
                val t1 = updatedPlayers.filter { it.teamId == 1 }.all { it.finishedRank > 0 }
                if (t0 || t1) {
                    winningTeamId = if (t0) 0 else 1
                    phase = TurnPhase.MATCH_OVER
                    updatedPlayers = updatedPlayers.map { p ->
                        p.copy(finishedRank = if (p.teamId == winningTeamId) 1 else 2)
                    }
                }
            } else {
                val rem = updatedPlayers.filter { it.finishedRank == 0 }
                if (rem.size <= 1 || state.config.variant != LudoRuleVariant.CLASSIC) {
                    phase = TurnPhase.MATCH_OVER
                    var nextRank = winners.size + 1
                    for (r in rem) {
                        winners = winners + r.seatIndex
                        val assign = nextRank++
                        updatedPlayers = updatedPlayers.map { p ->
                            if (p.seatIndex == r.seatIndex) p.copy(finishedRank = assign) else p
                        }
                    }
                }
            }
        } else if (finCount < state.tokensNeededToWin && targetPlayer.finishedRank > 0) {
            winners = winners - seatIndex
            updatedPlayers = updatedPlayers.map { p ->
                if (p.seatIndex == seatIndex) p.copy(finishedRank = 0) else p
            }
        }

        val temp = state.copy(
            players = updatedPlayers,
            winnersOrder = winners,
            winningTeamId = winningTeamId,
            phase = phase,
            bannerText = "🛡️ Admin moved ${targetPlayer.color.displayName} Goti #${tokenId + 1} → ${if (clampedProg == -1) "Yard" else if (clampedProg >= state.finishProgress) "HOME" else "Step $clampedProg"}"
        )

        // Refresh movable tokens if waiting for move; advance turn cleanly if teleport eliminated all legal moves!
        return if (temp.phase == TurnPhase.WAITING_FOR_MOVE) {
            val (ctrlSeat, mov) = getMovableTokens(temp, temp.currentTurnSeat, temp.diceValue)
            if (mov.isEmpty()) {
                val nextSeat = findNextActiveSeat(temp, temp.currentTurnSeat)
                temp.copy(
                    currentTurnSeat = nextSeat,
                    phase = TurnPhase.WAITING_FOR_ROLL,
                    movableTokenIds = emptyList(),
                    consecutiveSixes = 0
                )
            } else {
                temp.copy(controllingSeatForMove = ctrlSeat, movableTokenIds = mov)
            }
        } else temp
    }

    /**
     * Super Admin Live Override: Force turn to any seat immediately!
     */
    fun adminForceTurnSeat(state: MatchState, targetSeat: Int): MatchState {
        if (targetSeat !in state.players.indices) return state
        return state.copy(
            currentTurnSeat = targetSeat,
            phase = TurnPhase.WAITING_FOR_ROLL,
            movableTokenIds = emptyList(),
            consecutiveSixes = 0,
            bannerText = "🛡️ Admin switched turn → ${state.players[targetSeat].name}"
        )
    }

    /**
     * Super Admin Live Override: Declare instant match winner!
     */
    fun adminDeclareWinner(state: MatchState, winnerSeat: Int): MatchState {
        if (winnerSeat !in state.players.indices) return state
        val others = state.players.indices.filter { it != winnerSeat }
        val order = listOf(winnerSeat) + others
        val winnerTeam = state.players[winnerSeat].teamId
        val updated = state.players.map { p ->
            val rank = if (state.config.isTeamUp && winnerTeam >= 0) {
                if (p.teamId == winnerTeam) 1 else 2
            } else {
                order.indexOf(p.seatIndex) + 1
            }
            if (p.seatIndex == winnerSeat) {
                p.copy(
                    finishedRank = 1,
                    tokens = p.tokens.map { it.copy(progress = state.finishProgress) }
                )
            } else {
                p.copy(finishedRank = rank)
            }
        }
        return state.copy(
            players = updated,
            winnersOrder = order,
            winningTeamId = winnerTeam,
            phase = TurnPhase.MATCH_OVER,
            bannerText = "🛡️ Admin declared ${state.players[winnerSeat].name} Winner!"
        )
    }

    private fun findNextActiveSeat(state: MatchState, fromSeat: Int): Int {
        val n = state.players.size
        if (n == 0) return 0
        val isTurbo = state.config.variant == LudoRuleVariant.TURBO
        for (offset in 1..n) {
            val cand = (fromSeat + offset) % n
            val p = state.players[cand]
            if (isTurbo && p.movesLeft <= 0) continue
            if (p.finishedRank == 0) return cand
            if (state.config.isTeamUp) {
                val hasUnfinishedPartner = state.players.any { it.teamId == p.teamId && it.finishedRank == 0 }
                if (hasUnfinishedPartner) return cand
            }
        }
        return fromSeat
    }

    /**
     * Strategic AI: Evaluates every legal move for capture, home finish, safe star landing,
     * escaping enemy threat, exiting yard, and advancing lead pawn.
     */
    fun chooseBestAIMove(state: MatchState): Int {
        val seat = state.controllingSeatForMove
        val player = state.players.getOrNull(seat) ?: return 0
        val movable = state.movableTokenIds
        if (movable.size <= 1) return movable.firstOrNull() ?: 0

        val dice = state.diceValue
        var bestId = movable.first()
        var bestScore = Int.MIN_VALUE

        for (tId in movable) {
            val token = player.tokens.firstOrNull { it.id == tId } ?: continue
            var score = 0
            val nextProg = if (token.progress == -1) 0 else token.progress + dice

            // 1. Exact reach Home
            if (nextProg == state.finishProgress) score += 1200

            // 2. Entering safe Home Stretch
            if (token.progress <= state.maxOuterProgress && nextProg > state.maxOuterProgress) score += 450

            // 3. Check Capture opportunity
            val nextGlobal = state.globalTrackIndex(player.armIndex, nextProg)
            val isNextSafe = nextGlobal != null && state.isSafeGlobalCell(nextGlobal)
            if (nextGlobal != null && !isNextSafe) {
                val canCapture = state.players.any { op ->
                    op.seatIndex != seat &&
                        op.seatIndex !in state.shieldedSeats &&
                        !(state.config.isTeamUp && op.teamId == player.teamId) &&
                        op.tokens.any { ot -> state.globalTrackIndex(op.armIndex, ot.progress) == nextGlobal }
                }
                if (canCapture) score += 950
            }

            // 4. Landing on Safe Star / Start
            if (isNextSafe) score += 320

            // 5. Exiting Home Yard on 6
            if (token.progress == -1) score += 380

            // 6. Escaping danger (enemy within 1..6 steps behind current pos)
            val curGlobal = state.globalTrackIndex(player.armIndex, token.progress)
            if (curGlobal != null && !state.isSafeGlobalCell(curGlobal)) {
                val threatened = isThreatenedAt(state, player, curGlobal)
                if (threatened) score += 420
            }

            // 7. Avoid stepping directly in front of enemy if avoidable
            if (nextGlobal != null && !isNextSafe && isThreatenedAt(state, player, nextGlobal)) {
                score -= 220
            }

            // 8. Prefer advancing lead token slightly
            score += nextProg * 4

            if (score > bestScore) {
                bestScore = score
                bestId = tId
            }
        }
        return bestId
    }

    private fun isThreatenedAt(state: MatchState, self: PlayerInMatch, globalPos: Int): Boolean {
        val len = state.outerTrackLen
        return state.players.any { op ->
            op.seatIndex != self.seatIndex &&
                !(state.config.isTeamUp && op.teamId == self.teamId) &&
                op.tokens.any { ot ->
                    val og = state.globalTrackIndex(op.armIndex, ot.progress) ?: return@any false
                    val dist = (globalPos - og + len) % len
                    dist in 1..6
                }
        }
    }
}
