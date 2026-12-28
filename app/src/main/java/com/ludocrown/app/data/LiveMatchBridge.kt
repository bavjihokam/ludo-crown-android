package com.ludocrown.app.data

import com.ludocrown.app.engine.MatchState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Collections

/**
 * Commands issued by either the In-App Android Super Admin OR the Remote Next.js Web Super Admin!
 * IMPORTANT: Dice result setting NEVER auto-rolls the dice — the player rolls themselves!
 */
sealed class AdminMatchCommand {
    /** Pre-sets next dice roll (1..6) for a SPECIFIC player seat/color. 0 = clear back to Fair RNG. */
    data class SetPlayerDice(val seatIndex: Int, val value: Int, val repeatLock: Boolean = false) : AdminMatchCommand()
    data object ClearAllDice : AdminMatchCommand()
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
    val queuedDiceBySeat: Map<String, Int> = emptyMap(), // "0" -> 6, "1" -> 2, etc.
    val repeatLockSeats: List<Int> = emptyList(),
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
 * Process-wide live match state & command bus:
 * - Instant push to both In-App Android Super Admin AND Remote Next.js Web Super Admin
 * - Per-Player-Color rigged dice queue (Zero automatic rolling — player rolls their own dice!)
 * - Shared cmdId deduplication between MQTT and MongoDB poller
 */
object LiveMatchBridge {
    private val _liveMatch = MutableStateFlow<MatchState?>(null)
    val liveMatch: StateFlow<MatchState?> = _liveMatch.asStateFlow()

    private val _paused = MutableStateFlow(false)
    val paused: StateFlow<Boolean> = _paused.asStateFlow()

    private val _queuedDiceBySeat = MutableStateFlow<Map<Int, Int>>(emptyMap())
    val queuedDiceBySeat: StateFlow<Map<Int, Int>> = _queuedDiceBySeat.asStateFlow()

    private val _repeatLockSeats = MutableStateFlow<Set<Int>>(emptySet())
    val repeatLockSeats: StateFlow<Set<Int>> = _repeatLockSeats.asStateFlow()

    @Volatile private var lastActiveRoomCode: String = ""
    private val handledCmdIds = Collections.synchronizedSet(LinkedHashSet<String>())
    private val recentlyConsumedSeats = Collections.synchronizedMap(HashMap<Int, Long>())

    var onExecuteCommand: ((AdminMatchCommand) -> Unit)? = null
    var onSnapshotUpdated: ((LiveMatchSnapshot) -> Unit)? = null

    fun currentRoomCode(): String {
        val st = _liveMatch.value ?: return ""
        return st.config.roomCode ?: "LOCAL_${st.config.matchType.name}"
    }

    /** Returns true if this cmdId has NOT been processed yet (and marks it handled). */
    fun tryMarkCommandHandled(cmdId: String): Boolean {
        if (cmdId.isBlank()) return true
        synchronized(handledCmdIds) {
            if (cmdId in handledCmdIds) return false
            handledCmdIds.add(cmdId)
            if (handledCmdIds.size > 200) {
                val it = handledCmdIds.iterator()
                if (it.hasNext()) {
                    it.next()
                    it.remove()
                }
            }
            return true
        }
    }

    fun publishState(
        state: MatchState?,
        isPaused: Boolean = _paused.value,
        diceMap: Map<Int, Int> = _queuedDiceBySeat.value,
        repeatSeats: Set<Int> = _repeatLockSeats.value
    ) {
        _liveMatch.value = state
        _paused.value = isPaused
        if (state == null) {
            _queuedDiceBySeat.value = emptyMap()
            _repeatLockSeats.value = emptySet()
            recentlyConsumedSeats.clear()
        }

        val snap = if (state == null) {
            val prevRoom = lastActiveRoomCode
            lastActiveRoomCode = ""
            LiveMatchSnapshot(active = false, roomCode = prevRoom)
        } else {
            val rc = state.config.roomCode ?: "LOCAL_${state.config.matchType.name}"
            lastActiveRoomCode = rc
            LiveMatchSnapshot(
                active = true,
                roomCode = rc,
                matchType = state.config.matchType.name,
                variant = state.config.variant.label,
                arms = state.arms,
                finishProgress = state.finishProgress,
                currentTurnSeat = state.currentTurnSeat,
                diceValue = state.diceValue,
                phase = state.phase.name,
                paused = isPaused,
                queuedDiceBySeat = diceMap.mapKeys { it.key.toString() },
                repeatLockSeats = repeatSeats.toList(),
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

    /** Immediately rebroadcasts current live match state when Web Admin connects or opens Live Control! */
    fun republishCurrentState() {
        val st = _liveMatch.value ?: return
        publishState(st, _paused.value, _queuedDiceBySeat.value, _repeatLockSeats.value)
    }

    fun dispatchCommand(cmd: AdminMatchCommand) {
        when (cmd) {
            is AdminMatchCommand.SetPlayerDice -> {
                recentlyConsumedSeats.remove(cmd.seatIndex)
                val cur = _queuedDiceBySeat.value.toMutableMap()
                val reps = _repeatLockSeats.value.toMutableSet()
                if (cmd.value in 1..6) {
                    cur[cmd.seatIndex] = cmd.value
                    if (cmd.repeatLock) reps.add(cmd.seatIndex) else reps.remove(cmd.seatIndex)
                } else {
                    cur.remove(cmd.seatIndex)
                    reps.remove(cmd.seatIndex)
                }
                _queuedDiceBySeat.value = cur
                _repeatLockSeats.value = reps
                republishCurrentState()
                return
            }
            is AdminMatchCommand.ClearAllDice -> {
                recentlyConsumedSeats.clear()
                _queuedDiceBySeat.value = emptyMap()
                _repeatLockSeats.value = emptySet()
                republishCurrentState()
                return
            }
            is AdminMatchCommand.SetPaused -> _paused.value = cmd.paused
            else -> {}
        }
        onExecuteCommand?.invoke(cmd)
    }

    /** Sync authoritative per-seat dice overrides from MongoDB `/api/match/live` without resurrecting recently consumed single-use rolls! */
    fun syncFromServerDice(serverDiceBySeat: Map<Int, Int>, serverRepeatSeats: Set<Int>) {
        val now = System.currentTimeMillis()
        val filtered = serverDiceBySeat.filter { (seat, _) ->
            if (seat in serverRepeatSeats) true
            else {
                val consumedAt = recentlyConsumedSeats[seat] ?: 0L
                (now - consumedAt) > 2500L
            }
        }
        if (_queuedDiceBySeat.value != filtered || _repeatLockSeats.value != serverRepeatSeats) {
            _queuedDiceBySeat.value = filtered
            _repeatLockSeats.value = serverRepeatSeats
        }
    }

    /** Called ONLY when a player (or bot) rolls their own dice! */
    fun consumeQueuedDiceForSeat(seatIndex: Int): Int? {
        val cur = _queuedDiceBySeat.value
        val v = cur[seatIndex] ?: return null
        if (v !in 1..6) return null
        if (seatIndex !in _repeatLockSeats.value) {
            recentlyConsumedSeats[seatIndex] = System.currentTimeMillis()
            _queuedDiceBySeat.value = cur - seatIndex
        }
        return v
    }
}
