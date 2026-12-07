package com.example.payment_app.ui.screens.expense

import androidx.compose.runtime.Immutable
import com.example.payment_app.ui.components.formatMoney

@Immutable
data class ExpenseMember(
    val id: String,
    val fullName: String,
    val username: String,
    val avatarInitials: String = fullName.take(1).uppercase()
)

@Immutable
data class ExpenseGroup(
    val id: String,
    val name: String,
    val memberCount: Int,
    val expenseCount: Int,
    val netBalanceCents: Long = 0L
) {
    val netBalanceFormatted: String
        get() = when {
            netBalanceCents > 0 -> "${formatMoney(netBalanceCents, showPlusSign = true)} owed to you"
            netBalanceCents < 0 -> "${formatMoney(netBalanceCents)} you owe"
            else -> "Settled up"
        }

    val isOwed: Boolean get() = netBalanceCents >= 0L
}

@Immutable
data class ExpenseSplit(
    val member: ExpenseMember,
    val amountCents: Long,
    val isSelected: Boolean = true
)

@Immutable
data class ExpenseItem(
    val id: String,
    val title: String,
    val amountCents: Long,
    val currency: String = "USD",
    val payer: ExpenseMember,
    val group: ExpenseGroup,
    val date: String,
    val splitType: String = "Equal split",
    val splits: List<ExpenseSplit>,
    val receiptName: String? = null
) {
    val amountFormatted: String
        get() = formatMoney(amountCents)
}

fun calculateNetBalanceCentsForMember(memberId: String, expenses: List<ExpenseItem>): Long {
    var total = 0L
    for (expense in expenses) {
        if (expense.payer.id == memberId) {
            total += expense.splits.filter { it.isSelected && it.member.id != memberId }.sumOf { it.amountCents }
        } else {
            val mySplit = expense.splits.firstOrNull { it.isSelected && it.member.id == memberId }
            if (mySplit != null) {
                total -= mySplit.amountCents
            }
        }
    }
    return total
}
