package com.example.payment_app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.payment_app.ui.screens.profile.Currency
import com.example.payment_app.ui.screens.profile.NotificationSettings
import com.example.payment_app.ui.screens.profile.UserProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.userPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "fairshare_user_prefs"
)

/**
 * Local DataStore persistence for [UserProfile] and [NotificationSettings].
 */
class UserPreferencesDataStore(private val context: Context) {

    private object Keys {
        val FULL_NAME = stringPreferencesKey("full_name")
        val USERNAME = stringPreferencesKey("username")
        val EMAIL = stringPreferencesKey("email")
        val CURRENCY = stringPreferencesKey("currency")

        val NEW_EXPENSE_POSTED = booleanPreferencesKey("new_expense_posted")
        val EXPENSE_UPDATES = booleanPreferencesKey("expense_updates")
        val PAYMENT_REMINDERS = booleanPreferencesKey("payment_reminders")
        val PUSH_NOTIFICATIONS = booleanPreferencesKey("push_notifications")
        val EMAIL_SUMMARIES = booleanPreferencesKey("email_summaries")
        val BACKGROUND_SYNC = booleanPreferencesKey("background_sync")
    }

    val userProfile: Flow<UserProfile> = context.userPreferencesDataStore.data.map { prefs ->
        val currencyName = prefs[Keys.CURRENCY] ?: Currency.USD.name
        val currency = runCatching { Currency.valueOf(currencyName) }.getOrDefault(Currency.USD)
        UserProfile(
            fullName = prefs[Keys.FULL_NAME].orEmpty(),
            username = prefs[Keys.USERNAME].orEmpty(),
            email = prefs[Keys.EMAIL].orEmpty(),
            currency = currency,
        )
    }

    val notificationSettings: Flow<NotificationSettings> = context.userPreferencesDataStore.data.map { prefs ->
        NotificationSettings(
            newExpensePosted = prefs[Keys.NEW_EXPENSE_POSTED] ?: true,
            expenseUpdates = prefs[Keys.EXPENSE_UPDATES] ?: true,
            paymentReminders = prefs[Keys.PAYMENT_REMINDERS] ?: true,
            pushNotifications = prefs[Keys.PUSH_NOTIFICATIONS] ?: true,
            emailSummaries = prefs[Keys.EMAIL_SUMMARIES] ?: false,
            backgroundSync = prefs[Keys.BACKGROUND_SYNC] ?: true,
        )
    }

    suspend fun saveUserProfile(profile: UserProfile) {
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.FULL_NAME] = profile.fullName
            prefs[Keys.USERNAME] = profile.username
            prefs[Keys.EMAIL] = profile.email
            prefs[Keys.CURRENCY] = profile.currency.name
        }
    }

    suspend fun saveNotificationSettings(settings: NotificationSettings) {
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.NEW_EXPENSE_POSTED] = settings.newExpensePosted
            prefs[Keys.EXPENSE_UPDATES] = settings.expenseUpdates
            prefs[Keys.PAYMENT_REMINDERS] = settings.paymentReminders
            prefs[Keys.PUSH_NOTIFICATIONS] = settings.pushNotifications
            prefs[Keys.EMAIL_SUMMARIES] = settings.emailSummaries
            prefs[Keys.BACKGROUND_SYNC] = settings.backgroundSync
        }
    }

    suspend fun clear() {
        context.userPreferencesDataStore.edit { it.clear() }
    }
}
