package com.example.payment_app.ui.screens.payment

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.mapSaver
import com.example.payment_app.ui.components.formatMoney

enum class CardBrand(val displayName: String) {
    VISA("Visa"),
    MASTERCARD("Mastercard"),
    AMEX("American Express"),
    OTHER("Card")
}

data class PaymentCard(
    val id: String,
    val cardholderName: String,
    val cardNumberMasked: String,
    val last4: String,
    val expiryDate: String,
    val brand: CardBrand = CardBrand.VISA,
    val isDefault: Boolean = false,
    val isBackup: Boolean = false
) {
    val displayTitle: String
        get() = "${brand.displayName} ending •••• $last4"

    val displayCompact: String
        get() = "${brand.displayName} •••• $last4"
}

val PaymentCardSaver: Saver<PaymentCard, Any> = mapSaver(
    save = {
        mapOf(
            "id" to it.id,
            "cardholderName" to it.cardholderName,
            "cardNumberMasked" to it.cardNumberMasked,
            "last4" to it.last4,
            "expiryDate" to it.expiryDate,
            "brand" to it.brand.name,
            "isDefault" to it.isDefault,
            "isBackup" to it.isBackup
        )
    },
    restore = { map ->
        PaymentCard(
            id = map["id"] as String,
            cardholderName = map["cardholderName"] as String,
            cardNumberMasked = map["cardNumberMasked"] as String,
            last4 = map["last4"] as String,
            expiryDate = map["expiryDate"] as String,
            brand = CardBrand.valueOf(map["brand"] as String),
            isDefault = map["isDefault"] as Boolean,
            isBackup = map["isBackup"] as Boolean
        )
    }
)

data class PaymentShareContext(
    val groupId: String = "",
    val groupName: String = "",
    val membersCount: Int = 0,
    val expensesCount: Int = 0,
    val recipientId: String = "",
    val recipientName: String = "",
    val recipientHandle: String = "",
    val amountCents: Long = 0L,
    val note: String = ""
) {
    val formattedAmount: String
        get() = formatMoney(amountCents)

    val groupSubtitle: String
        get() = "$membersCount members · $expensesCount expenses"

    val contextSummary: String
        get() = "You owe $recipientName $formattedAmount for $groupName."

    val fullRecipient: String
        get() = "$recipientName $recipientHandle"
}

val PaymentShareContextSaver: Saver<PaymentShareContext, Any> = mapSaver(
    save = {
        mapOf(
            "groupId" to it.groupId,
            "groupName" to it.groupName,
            "membersCount" to it.membersCount,
            "expensesCount" to it.expensesCount,
            "recipientId" to it.recipientId,
            "recipientName" to it.recipientName,
            "recipientHandle" to it.recipientHandle,
            "amountCents" to it.amountCents,
            "note" to it.note
        )
    },
    restore = { map ->
        PaymentShareContext(
            groupId = (map["groupId"] as? String).orEmpty(),
            groupName = (map["groupName"] as? String).orEmpty(),
            membersCount = (map["membersCount"] as? Int) ?: 0,
            expensesCount = (map["expensesCount"] as? Int) ?: 0,
            recipientId = (map["recipientId"] as? String).orEmpty(),
            recipientName = (map["recipientName"] as? String).orEmpty(),
            recipientHandle = (map["recipientHandle"] as? String).orEmpty(),
            amountCents = (map["amountCents"] as? Number)?.toLong() ?: 0L,
            note = (map["note"] as? String).orEmpty()
        )
    }
)

data class PaymentReceipt(
    val referenceId: String = "",
    val formattedDate: String = "",
    val fromUser: String = "",
    val toUser: String = "",
    val groupName: String = "",
    val status: String = "Paid",
    val amountCents: Long = 0L,
    val cardMethod: String = "",
    val remainingDebtCents: Long = 0L
) {
    val formattedAmount: String
        get() = formatMoney(amountCents)

    val formattedRemainingDebt: String
        get() = formatMoney(remainingDebtCents)
}
