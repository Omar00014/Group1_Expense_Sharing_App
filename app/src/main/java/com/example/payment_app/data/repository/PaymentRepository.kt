package com.example.payment_app.data.repository

import com.example.payment_app.data.remote.SupabaseClientProvider
import com.example.payment_app.data.remote.dto.GroupMemberBalanceDto
import com.example.payment_app.data.remote.dto.NotificationInsertDto
import com.example.payment_app.data.remote.dto.PaymentCardDto
import com.example.payment_app.data.remote.dto.PaymentCardInsertDto
import com.example.payment_app.data.remote.dto.ReminderInsertDto
import com.example.payment_app.data.remote.dto.SettlementDto
import com.example.payment_app.data.remote.dto.SettlementInsertDto
import com.example.payment_app.data.remote.dto.UserDto
import com.example.payment_app.ui.components.formatMoney
import com.example.payment_app.ui.screens.payment.CardBrand
import com.example.payment_app.ui.screens.payment.PaymentCard
import com.example.payment_app.ui.screens.payment.PaymentReceipt
import com.example.payment_app.ui.screens.payment.PaymentShareContext
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.math.abs

@Serializable
private data class PaymentCardUpdateDto(
    @SerialName("cardholder_name") val cardholderName: String,
    val brand: String,
    val last4: String,
    @SerialName("expiry_date") val expiryDate: String,
    @SerialName("is_default") val isDefault: Boolean,
    @SerialName("is_backup") val isBackup: Boolean,
)

@Serializable
private data class ClearDefaultCardDto(
    @SerialName("is_default") val isDefault: Boolean = false,
)

interface PaymentRepository {
    suspend fun getCards(): Result<List<PaymentCard>>
    suspend fun saveCard(card: PaymentCard, isNew: Boolean): Result<PaymentCard>
    suspend fun deleteCard(cardId: String): Result<Unit>
    suspend fun recordSettlement(
        context: PaymentShareContext,
        card: PaymentCard?,
        currencyCode: String,
    ): Result<PaymentReceipt>
    suspend fun sendReminder(
        groupId: String,
        groupName: String,
        toUserId: String,
        amountCents: Long,
        message: String,
    ): Result<Unit>
}

class SupabasePaymentRepository(
    private val client: SupabaseClient = SupabaseClientProvider.client,
) : PaymentRepository {

    private fun currentUserId(): String =
        client.auth.currentUserOrNull()?.id ?: error("User not authenticated")

    override suspend fun getCards(): Result<List<PaymentCard>> = runCatching {
        val uid = currentUserId()
        client.from("payment_cards")
            .select {
                filter { eq("user_id", uid) }
                order("is_default", Order.DESCENDING)
                order("created_at", Order.ASCENDING)
            }
            .decodeList<PaymentCardDto>()
            .map { it.toDomain() }
    }

    override suspend fun saveCard(card: PaymentCard, isNew: Boolean): Result<PaymentCard> = runCatching {
        val uid = currentUserId()
        if (card.isDefault) {
            client.from("payment_cards").update(ClearDefaultCardDto(false)) {
                filter {
                    eq("user_id", uid)
                    eq("is_default", true)
                }
            }
        }
        val saved = if (isNew) {
            client.from("payment_cards")
                .insert(
                    PaymentCardInsertDto(
                        userId = uid,
                        cardholderName = card.cardholderName.trim(),
                        brand = card.brand.name,
                        last4 = card.last4,
                        expiryDate = card.expiryDate,
                        isDefault = card.isDefault,
                        isBackup = card.isBackup,
                    )
                ) { select() }
                .decodeSingle<PaymentCardDto>()
        } else {
            client.from("payment_cards")
                .update(
                    PaymentCardUpdateDto(
                        cardholderName = card.cardholderName.trim(),
                        brand = card.brand.name,
                        last4 = card.last4,
                        expiryDate = card.expiryDate,
                        isDefault = card.isDefault,
                        isBackup = card.isBackup,
                    )
                ) {
                    filter { eq("id", card.id) }
                    select()
                }
                .decodeSingle<PaymentCardDto>()
        }
        saved.toDomain()
    }

    override suspend fun deleteCard(cardId: String): Result<Unit> = runCatching {
        client.from("payment_cards").delete {
            filter { eq("id", cardId) }
        }
    }

    override suspend fun recordSettlement(
        context: PaymentShareContext,
        card: PaymentCard?,
        currencyCode: String,
    ): Result<PaymentReceipt> = runCatching {
        val uid = currentUserId()
        val refId = "REF-${System.currentTimeMillis().toString().takeLast(8)}"
        val settlement = client.from("settlements")
            .insert(
                SettlementInsertDto(
                    groupId = context.groupId,
                    fromUserId = uid,
                    toUserId = context.recipientId,
                    amountCents = context.amountCents,
                    currency = currencyCode,
                    paymentCardId = card?.id,
                    referenceId = refId,
                    status = "PAID",
                    note = context.note,
                )
            ) { select() }
            .decodeSingle<SettlementDto>()

        val me = client.from("users")
            .select { filter { eq("id", uid) } }
            .decodeSingleOrNull<UserDto>()
        val myName = me?.fullName?.ifBlank { me.username } ?: "You"

        runCatching {
            client.from("notifications").insert(
                NotificationInsertDto(
                    userId = context.recipientId,
                    kind = "SETTLEMENT",
                    title = "$myName settled with you",
                    subtitle = "${context.groupName} · ${formatMoney(context.amountCents)}",
                    amountCents = context.amountCents,
                    referenceType = "SETTLEMENT",
                    referenceId = settlement.id,
                )
            )
        }

        val updatedBalance = client.from("group_member_balances")
            .select {
                filter {
                    eq("group_id", context.groupId)
                    eq("user_id", uid)
                }
            }
            .decodeSingleOrNull<GroupMemberBalanceDto>()
            ?.netBalanceCents ?: 0L

        val remainingDebtCents = if (updatedBalance < 0L) abs(updatedBalance) else 0L

        PaymentReceipt(
            referenceId = settlement.referenceId,
            formattedDate = settlement.settledAt.take(16).replace("T", " · "),
            fromUser = myName,
            toUser = context.fullRecipient,
            groupName = context.groupName,
            status = "Paid",
            amountCents = settlement.amountCents,
            cardMethod = card?.displayCompact ?: "Card",
            remainingDebtCents = remainingDebtCents,
        )
    }

    override suspend fun sendReminder(
        groupId: String,
        groupName: String,
        toUserId: String,
        amountCents: Long,
        message: String,
    ): Result<Unit> = runCatching {
        val uid = currentUserId()
        client.from("reminders").insert(
            ReminderInsertDto(
                groupId = groupId,
                fromUserId = uid,
                toUserId = toUserId,
                amountCents = amountCents,
                message = message.trim(),
            )
        )
        client.from("notifications").insert(
            NotificationInsertDto(
                userId = toUserId,
                kind = "PAYMENT_DUE",
                title = "Payment reminder · $groupName",
                subtitle = "$groupName · ${formatMoney(amountCents)}",
                amountCents = amountCents,
                referenceType = "GROUP",
                referenceId = groupId,
            )
        )
    }

    private fun PaymentCardDto.toDomain(): PaymentCard = PaymentCard(
        id = id,
        cardholderName = cardholderName,
        cardNumberMasked = "•••• •••• •••• $last4",
        last4 = last4,
        expiryDate = expiryDate,
        brand = runCatching { CardBrand.valueOf(brand) }.getOrDefault(CardBrand.VISA),
        isDefault = isDefault,
        isBackup = isBackup,
    )
}
