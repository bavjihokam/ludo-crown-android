package com.ludocrown.app.data

import com.ludocrown.app.engine.MatchState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Commands issued by either the In-App Android Super Admin OR the Remote Next.js Web Super Admin!
 */
sealed class AdminMatchCommand {
    data class SetCurrentDice(val value: Int) : AdminMatchCommand()
    data class QueueNextDice(val value: Int) : AdminMatchCommand() // 0 = clear / fair RNG
    data class TeleportToken(val seatIndex: Int, val tokenId: Int, val newProgress: Int) : AdminMatchCommand()
    data class ForceTurnSeat(val seatIndex: Int) : AdminMatchCommand()
    data class SetPaused(val paused: Boolean) : AdminMatchCommand()
    data class DeclareWinner(val seatIndex: Int) : AdminMatchCommand()
}

data class LiveMatchSnapshot(
    val active: Boolean = false,
    val roomCode: String = "",
    val matchType: String = "",
    val variant: String = "",
    val arms: Int = 4,
    val finishProgress: Int = 56,
    val currentTurnSeat: Int = 0,
    val diceValue: Int = 6,
    val phase: String = "",
    val paused: Boolean = false,
    val queuedNextDice: Int = 0,
    val bannerText: String = "",
    val isCashMatch: Boolean = false,
    val cashEntryInr: Double = 0.0,
    val cashPrizePoolInr: Double = 0.0,
    val cashRakeInr: Double = 0.0,
    val players: List<PlayerSnapshot> = emptyList()
)

data class PlayerSnapshot(
    val seatIndex: Int,
    val armIndex: Int,
    val colorName: String,
    val name: String,
    val isBot: Boolean,
    val score: Int,
    val captures: Int,
    val finishedRank: Int,
    val tokenProgress: List<Int> // 4 tokens: -1 = yard, 0..finishProgress
)

/**
 * Process-wide live match state & command bus so:
 * 1) In-App Super Admin & In-Game Director work 100% OFFLINE & ONLINE!
 * 2) CloudMultiplayerManager mirrors the exact same LiveMatchSnapshot to the Next.js Web Admin Dashboard!
 */
object LiveMatchBridge {
    private val _liveMatch = MutableStateFlow<MatchState?>(null)
    val liveMatch: StateFlow<MatchState?> = _liveMatch.asStateFlow()

    private val _paused = MutableStateFlow(false)
    val paused: StateFlow<Boolean> = _paused.asStateFlow()

    private val _queuedNextDice = MutableStateFlow(0)
    val queuedNextDice: StateFlow<Int> = _queuedNextDice.asStateFlow()

    var onExecuteCommand: ((AdminMatchCommand) -> Unit)? = null
    var onSnapshotUpdated: ((LiveMatchSnapshot) -> Unit)? = null

    fun publishState(state: MatchState?, isPaused: Boolean = _paused.value, nextDice: Int = _queuedNextDice.value) {
        _liveMatch.value = state
        _paused.value = isPaused
        _queuedNextDice.value = nextDice

        val snap = if (state == null) {
            LiveMatchSnapshot(active = false)
        } else {
            LiveMatchSnapshot(
                active = true,
                roomCode = state.config.roomCode ?: "LOCAL_${state.config.matchType.name}",
                matchType = state.config.matchType.name,
                variant = state.config.variant.label,
                arms = state.arms,
                finishProgress = state.finishProgress,
                currentTurnSeat = state.currentTurnSeat,
                diceValue = state.diceValue,
                phase = state.phase.name,
                paused = isPaused,
                queuedNextDice = nextDice,
                bannerText = state.bannerText,
                isCashMatch = state.config.isCashMatch,
                cashEntryInr = state.config.cashEntryInr,
                cashPrizePoolInr = state.config.cashPrizePoolInr,
                cashRakeInr = state.config.cashRakeInr,
                players = state.players.map { p ->
                    PlayerSnapshot(
                        seatIndex = p.seatIndex,
                        armIndex = p.armIndex,
                        colorName = p.color.name,
                        name = p.name,
                        isBot = p.isBot,
                        score = p.score,
                        captures = p.captures,
                        finishedRank = p.finishedRank,
                        tokenProgress = p.tokens.map { it.progress }
                    )
                }
            )
        }
        onSnapshotUpdated?.invoke(snap)
    }

    fun dispatchCommand(cmd: AdminMatchCommand) {
        when (cmd) {
            is AdminMatchCommand.QueueNextDice -> _queuedNextDice.value = cmd.value
            is AdminMatchCommand.SetPaused -> _paused.value = cmd.paused
            else -> {}
        }
        onExecuteCommand?.invoke(cmd)
    }

    fun consumeQueuedNextDice(): Int? {
        val v = _queuedNextDice.value
        if (v in 1..6) {
            _queuedNextDice.value = 0
            return v
        }
        return null
    }
}
