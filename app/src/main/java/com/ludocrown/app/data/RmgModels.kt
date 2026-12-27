package com.ludocrown.app.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min
import kotlin.math.round

data class CashSplitResult(
    val ok: Boolean,
    val usedBonus: Double = 0.0,
    val usedDeposit: Double = 0.0,
    val usedWinnings: Double = 0.0,
    val error: String = ""
)

data class CashTxnItem(
    val txnId: String,
    val type: String, // DEPOSIT | WITHDRAW | WITHDRAW_REFUND | MATCH_ENTRY | MATCH_WIN | SIDE_BET_ENTRY | SIDE_BET_WIN | TOURNAMENT_ENTRY | TOURNAMENT_WIN | REFERRAL_BONUS | ADMIN_ADJUST
    val amountInr: Double,
    val bucket: String, // DEPOSIT | WINNINGS | BONUS | MIXED
    val rakeInr: Double = 0.0,
    val note: String,
    val status: String = "SUCCESS",
    val timeLabel: String = ""
)

data class DepositReqItem(
    val reqId: String,
    val playerId: String,
    val playerName: String,
    val amountInr: Double,
    val utrNumber: String,
    val upiApp: String,
    val status: String,
    val adminNote: String = "",
    val createdAt: String = ""
)

data class WithdrawReqItem(
    val reqId: String,
    val playerId: String,
    val playerName: String,
    val amountInr: Double,
    val method: String,
    val upiId: String = "",
    val bankAccount: String = "",
    val bankIfsc: String = "",
    val accountHolder: String = "",
    val status: String,
    val payoutUtr: String = "",
    val adminNote: String = "",
    val createdAt: String = ""
)

data class KycReqItem(
    val playerId: String,
    val playerName: String,
    val fullName: String,
    val panNumber: String,
    val aadhaarLast4: String,
    val upiId: String,
    val bankAccount: String,
    val ifscCode: String,
    val status: String,
    val adminNote: String = ""
)

data class RmgKpis(
    val totalDepositsInr: Int = 0,
    val totalWithdrawalsInr: Int = 0,
    val totalRakeInr: Double = 0.0,
    val totalBetVolumeInr: Int = 0,
    val pendingDeposits: Int = 0,
    val pendingWithdrawals: Int = 0,
    val pendingKyc: Int = 0
)

data class SideBetTicket(
    val id: String,
    val color: LudoColor,
    val playerName: String,
    val stakeInr: Double,
    val odds: Double,
    val potentialPayout: Double,
    val settled: Boolean = false,
    val won: Boolean = false
)

object RmgWalletMath {
    val cashTableEntries = listOf(10, 25, 50, 100, 250, 500, 1000, 2500, 5000)
    val cashTournamentEntries = listOf(25, 100, 500, 1000)

    fun formatInr(amount: Double): String {
        val rounded = round(amount * 100.0) / 100.0
        return if (rounded % 1.0 == 0.0) "₹${rounded.toInt()}" else "₹${"%.2f".format(Locale.US, rounded)}"
    }

    /**
     * Standard Indian RMG 3-bucket entry deduction:
     * 1. Up to `bonusUsablePercent`% of entry from Bonus Cash
     * 2. Remainder from Deposit Balance
     * 3. Any remaining from Withdrawable Winnings Balance
     */
    fun computeEntrySplit(
        profile: PlayerProfile,
        entryInr: Double,
        bonusUsablePercent: Int
    ): CashSplitResult {
        if (entryInr <= 0.0) return CashSplitResult(ok = true)
        val maxBonus = round(entryInr * (bonusUsablePercent.coerceIn(0, 50) / 100.0) * 100.0) / 100.0
        val useBonus = min(profile.cashBonus.coerceAtLeast(0.0), maxBonus)
        var rem = round((entryInr - useBonus) * 100.0) / 100.0

        val useDeposit = min(profile.cashDeposit.coerceAtLeast(0.0), rem)
        rem = round((rem - useDeposit) * 100.0) / 100.0

        val useWinnings = min(profile.cashWinnings.coerceAtLeast(0.0), rem)
        rem = round((rem - useWinnings) * 100.0) / 100.0

        if (rem > 0.01) {
            return CashSplitResult(
                ok = false,
                error = "Need ${formatInr(rem)} more! Add Cash in ₹ Wallet (Bonus usable max $bonusUsablePercent%)."
            )
        }
        return CashSplitResult(
            ok = true,
            usedBonus = useBonus,
            usedDeposit = useDeposit,
            usedWinnings = useWinnings
        )
    }

    fun computePrizeAndRake(entryInr: Double, playerCount: Int, rakePercent: Int): Pair<Double, Double> {
        val gross = entryInr * playerCount
        val rake = round(gross * (rakePercent.coerceIn(0, 35) / 100.0) * 100.0) / 100.0
        val netPrize = round((gross - rake) * 100.0) / 100.0
        return netPrize to rake
    }
}

/**
 * Local persistent passbook & RMG request cache — stays in lockstep with MongoDB Atlas!
 */
class RmgRepository(context: Context) {
    private val prefs = context.getSharedPreferences("ludo_crown_rmg_v5", Context.MODE_PRIVATE)
    private val gson = Gson()
    private val timeFmt = SimpleDateFormat("dd MMM HH:mm", Locale.US)

    private val _passbook = MutableStateFlow(loadPassbook())
    val passbook: StateFlow<List<CashTxnItem>> = _passbook.asStateFlow()

    private val _myDeposits = MutableStateFlow<List<DepositReqItem>>(emptyList())
    val myDeposits: StateFlow<List<DepositReqItem>> = _myDeposits.asStateFlow()

    private val _myWithdrawals = MutableStateFlow<List<WithdrawReqItem>>(emptyList())
    val myWithdrawals: StateFlow<List<WithdrawReqItem>> = _myWithdrawals.asStateFlow()

    // Admin queues (fetched live from MongoDB when Super Admin RMG tab opens)
    private val _allDeposits = MutableStateFlow<List<DepositReqItem>>(emptyList())
    val allDeposits: StateFlow<List<DepositReqItem>> = _allDeposits.asStateFlow()

    private val _allWithdrawals = MutableStateFlow<List<WithdrawReqItem>>(emptyList())
    val allWithdrawals: StateFlow<List<WithdrawReqItem>> = _allWithdrawals.asStateFlow()

    private val _allKycs = MutableStateFlow<List<KycReqItem>>(emptyList())
    val allKycs: StateFlow<List<KycReqItem>> = _allKycs.asStateFlow()

    private val _kpis = MutableStateFlow(RmgKpis())
    val kpis: StateFlow<RmgKpis> = _kpis.asStateFlow()

    private fun loadPassbook(): List<CashTxnItem> {
        val raw = prefs.getString("passbook_json", null) ?: return listOf(
            CashTxnItem(
                txnId = "WELCOME50",
                type = "REFERRAL_BONUS",
                amountInr = 50.0,
                bucket = "BONUS",
                note = "🎁 Welcome Bonus Cash (Usable on Cash Tables!)",
                status = "SUCCESS",
                timeLabel = "Welcome"
            )
        )
        return try {
            val type = object : TypeToken<List<CashTxnItem>>() {}.type
            gson.fromJson(raw, type) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun savePassbook(list: List<CashTxnItem>) {
        prefs.edit().putString("passbook_json", gson.toJson(list.take(80))).apply()
    }

    fun appendLocalTxn(
        type: String,
        amountInr: Double,
        bucket: String,
        note: String,
        rakeInr: Double = 0.0,
        status: String = "SUCCESS"
    ) {
        val item = CashTxnItem(
            txnId = "TXN${System.currentTimeMillis()}",
            type = type,
            amountInr = amountInr,
            bucket = bucket,
            rakeInr = rakeInr,
            note = note,
            status = status,
            timeLabel = timeFmt.format(Date())
        )
        val updated = (listOf(item) + _passbook.value).take(80)
        _passbook.value = updated
        savePassbook(updated)
    }

    fun replacePassbookFromMongo(list: List<CashTxnItem>) {
        if (list.isNotEmpty()) {
            _passbook.value = list.take(80)
            savePassbook(_passbook.value)
        }
    }

    fun updateMyDeposits(list: List<DepositReqItem>) { _myDeposits.value = list }
    fun updateMyWithdrawals(list: List<WithdrawReqItem>) { _myWithdrawals.value = list }
    fun updateAdminQueues(
        deposits: List<DepositReqItem>,
        withdrawals: List<WithdrawReqItem>,
        kycs: List<KycReqItem>,
        kpis: RmgKpis
    ) {
        _allDeposits.value = deposits
        _allWithdrawals.value = withdrawals
        _allKycs.value = kycs
        _kpis.value = kpis
    }
}
