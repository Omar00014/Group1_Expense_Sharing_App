package com.example.payment_app

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.payment_app.data.model.ReceiptExpense
import com.example.payment_app.data.preferences.UserPreferencesDataStore
import com.example.payment_app.data.repository.SupabaseExpensesRepository
import com.example.payment_app.data.repository.SupabasePaymentRepository
import com.example.payment_app.data.repository.SupabaseProfileRepository
import com.example.payment_app.ui.components.netBalanceCents
import com.example.payment_app.ui.screens.ActivityScreen
import com.example.payment_app.ui.screens.HomeScreen
import com.example.payment_app.ui.screens.NotificationsScreen
import com.example.payment_app.ui.screens.ProfileScreen
import com.example.payment_app.ui.screens.auth.LoginScreen
import com.example.payment_app.ui.screens.auth.SignUpScreen
import com.example.payment_app.ui.screens.auth.SplashScreen
import com.example.payment_app.ui.screens.expense.AddExpenseScreen
import com.example.payment_app.ui.screens.expense.ChooseGroupSheet
import com.example.payment_app.ui.screens.expense.EditExpenseScreen
import com.example.payment_app.ui.screens.expense.ExpenseDetailsScreen
import com.example.payment_app.ui.screens.expense.ExpenseGroup
import com.example.payment_app.ui.screens.expense.ExpenseItem
import com.example.payment_app.ui.screens.expense.ExpenseMember
import com.example.payment_app.ui.screens.expense.SplitExpenseScreen
import com.example.payment_app.ui.screens.groups.GroupsState
import com.example.payment_app.ui.screens.payment.AddEditCardScreen
import com.example.payment_app.ui.screens.payment.ConfirmPaymentScreen
import com.example.payment_app.ui.screens.payment.PayMyShareScreen
import com.example.payment_app.ui.screens.payment.PaymentCard
import com.example.payment_app.ui.screens.payment.PaymentMethodsScreen
import com.example.payment_app.ui.screens.payment.PaymentReceipt
import com.example.payment_app.ui.screens.payment.PaymentResultScreen
import com.example.payment_app.ui.screens.payment.PaymentShareContext
import com.example.payment_app.ui.screens.profile.Currency
import com.example.payment_app.ui.screens.profile.EditProfileScreen
import com.example.payment_app.ui.screens.profile.NotificationSettings
import com.example.payment_app.ui.screens.profile.NotificationSettingsScreen
import com.example.payment_app.ui.screens.profile.UserProfile
import com.example.payment_app.ui.screens.receipt.ReceiptRoutes
import com.example.payment_app.ui.screens.receipt.navigateToReceipt
import com.example.payment_app.ui.screens.receipt.receiptScreen
import com.example.payment_app.ui.viewmodel.AuthState
import com.example.payment_app.ui.viewmodel.AuthViewModel
import kotlinx.coroutines.launch

private object ActivityRoutes {
    const val HISTORY = "activity/history"
    const val NOTIFICATIONS = "activity/notifications"
}

private object AuthRoutes {
    const val SPLASH = "auth/splash"
    const val LOGIN = "auth/login"
    const val SIGN_UP = "auth/signup"
}

private fun NavHostController.navigateToTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
fun ExpenseApp(
    authViewModel: AuthViewModel = viewModel(),
) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val prefsStore = remember(context) { UserPreferencesDataStore(context) }
    val profileRepository = remember(prefsStore) { SupabaseProfileRepository(prefs = prefsStore) }
    val expensesRepository = remember { SupabaseExpensesRepository() }
    val paymentRepository = remember { SupabasePaymentRepository() }
    val groupsState = remember(profileRepository, scope) {
        GroupsState(profileRepository = profileRepository, scope = scope)
    }

    val authState by authViewModel.authState.collectAsStateWithLifecycle()
    val authFormState by authViewModel.formState.collectAsStateWithLifecycle()

    val cachedProfile by prefsStore.userProfile.collectAsStateWithLifecycle(
        initialValue = UserProfile("", "", "", Currency.USD)
    )
    val cachedSettings by prefsStore.notificationSettings.collectAsStateWithLifecycle(
        initialValue = NotificationSettings()
    )

    var profile by remember(cachedProfile) { mutableStateOf(cachedProfile) }
    var notificationSettings by remember(cachedSettings) { mutableStateOf(cachedSettings) }

    var expenseGroups by remember { mutableStateOf<List<ExpenseGroup>>(emptyList()) }
    var expenses by remember { mutableStateOf<List<ExpenseItem>>(emptyList()) }
    var groupMembers by remember { mutableStateOf<List<ExpenseMember>>(emptyList()) }
    var selectedGroup by remember { mutableStateOf<ExpenseGroup?>(null) }
    var activeExpenseItem by remember { mutableStateOf<ExpenseItem?>(null) }
    var showChooseGroupSheet by remember { mutableStateOf(false) }

    var savedCards by remember { mutableStateOf<List<PaymentCard>>(emptyList()) }
    var activeShareContext by remember { mutableStateOf(PaymentShareContext()) }
    var selectedPaymentCard by remember { mutableStateOf<PaymentCard?>(null) }
    var activeReceipt by remember { mutableStateOf<PaymentReceipt?>(null) }

    fun refreshAllData() {
        groupsState.refresh()
        scope.launch {
            profileRepository.getProfile().onSuccess { profile = it }
            profileRepository.getNotificationSettings().onSuccess { notificationSettings = it }
            expensesRepository.getExpenseGroups().onSuccess { expenseGroups = it }
            expensesRepository.getExpenses().onSuccess { expenses = it }
            paymentRepository.getCards().onSuccess { cards ->
                savedCards = cards
                if (selectedPaymentCard == null) {
                    selectedPaymentCard = cards.firstOrNull { it.isDefault } ?: cards.firstOrNull()
                }
            }
        }
    }

    // Navigate automatically when Supabase Auth session changes
    LaunchedEffect(authState) {
        when (authState) {
            is AuthState.Authenticated -> {
                refreshAllData()
                val route = navController.currentBackStackEntry?.destination?.route
                if (route in setOf(AuthRoutes.SPLASH, AuthRoutes.LOGIN, AuthRoutes.SIGN_UP)) {
                    navController.navigate(Screen.Home.route) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            }
            is AuthState.Unauthenticated -> {
                val route = navController.currentBackStackEntry?.destination?.route
                if (route != null && route !in setOf(AuthRoutes.SPLASH, AuthRoutes.LOGIN, AuthRoutes.SIGN_UP)) {
                    navController.navigate(AuthRoutes.LOGIN) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            }
            AuthState.Initializing -> Unit
        }
    }

    val currentRoute = currentDestination?.route
    val isFullScreen = (ProfileRoutes.fullScreenRoutes + ExpenseRoutes.fullScreenRoutes + PaymentRoutes.fullScreenRoutes + GroupsRoutes.fullScreenRoutes + ReceiptRoutes.ROUTE).any { route ->
        currentRoute == route || (route.contains("?") && currentRoute?.startsWith(route.substringBefore("?")) == true)
    }

    val isAuthScreen = currentRoute in setOf(
        AuthRoutes.SPLASH,
        AuthRoutes.LOGIN,
        AuthRoutes.SIGN_UP
    )

    val showBottomBar = !isFullScreen && !isAuthScreen

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    Screen.bottomNavItems.forEach { screen ->
                        NavigationBarItem(
                            icon = { Icon(screen.icon, contentDescription = screen.label) },
                            label = { Text(screen.label) },
                            selected = currentDestination?.hierarchy?.any {
                                it.route == screen.route
                            } == true,
                            onClick = {
                                navController.navigate(screen.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = AuthRoutes.SPLASH,
            modifier = Modifier.padding(innerPadding)
        ) {
            // Authentication Flow
            composable(AuthRoutes.SPLASH) {
                SplashScreen(
                    onFinished = {
                        when (authState) {
                            is AuthState.Authenticated -> {
                                navController.navigate(Screen.Home.route) {
                                    popUpTo(AuthRoutes.SPLASH) { inclusive = true }
                                }
                            }
                            else -> {
                                navController.navigate(AuthRoutes.LOGIN) {
                                    popUpTo(AuthRoutes.SPLASH) { inclusive = true }
                                }
                            }
                        }
                    }
                )
            }

            composable(AuthRoutes.LOGIN) {
                LoginScreen(
                    isLoading = authFormState.isLoading,
                    errorMessage = authFormState.errorMessage,
                    onLogin = { email, password ->
                        authViewModel.signIn(email, password)
                    },
                    onSignUp = {
                        authViewModel.clearMessages()
                        navController.navigate(AuthRoutes.SIGN_UP)
                    },
                    onForgotPassword = {
                        // TODO: Add Forgot Password Screen
                    }
                )
            }

            composable(AuthRoutes.SIGN_UP) {
                SignUpScreen(
                    isLoading = authFormState.isLoading,
                    errorMessage = authFormState.errorMessage,
                    infoMessage = authFormState.infoMessage,
                    onBack = {
                        authViewModel.clearMessages()
                        navController.popBackStack()
                    },
                    onSignUp = { fullName, username, email, password, currency ->
                        authViewModel.signUp(fullName, username, email, password, currency)
                    }
                )
            }

            composable(Screen.Home.route) {
                HomeScreen(
                    groups = groupsState.groups,
                    onAddExpense = { showChooseGroupSheet = true },
                    onPayShare = { navController.navigate(PaymentRoutes.PAY_MY_SHARE) },
                    onSeeAllGroups = { navController.navigateToTab(Screen.Groups.route) },
                    onGroupClick = { groupId -> navController.navigate(GroupsRoutes.overview(groupId)) },
                    onSeeAllActivity = { navController.navigateToTab(Screen.Activity.route) },
                    onProfileClick = { navController.navigateToTab(Screen.Profile.route) },
                )
                if (showChooseGroupSheet) {
                    ChooseGroupSheet(
                        groups = expenseGroups,
                        onGroupSelected = { grp ->
                            showChooseGroupSheet = false
                            selectedGroup = grp
                            scope.launch {
                                expensesRepository.getGroupMembers(grp.id)
                                    .onSuccess { groupMembers = it }
                                navController.navigate(ExpenseRoutes.ADD)
                            }
                        },
                        onDismiss = { showChooseGroupSheet = false }
                    )
                }
            }

            groupsGraph(navController, groupsState)

            navigation(startDestination = ActivityRoutes.HISTORY, route = Screen.Activity.route) {
                composable(ActivityRoutes.HISTORY) {
                    ActivityScreen(
                        groups = groupsState.groups,
                        onOpenNotifications = { navController.navigate(ActivityRoutes.NOTIFICATIONS) },
                        onEntryClick = { entryId -> navController.navigateToReceipt(entryId) },
                    )
                }
                composable(ActivityRoutes.NOTIFICATIONS) {
                    NotificationsScreen(
                        onBack = { navController.popBackStack() },
                        onOpenSettings = { navController.navigate(ProfileRoutes.NOTIFICATIONS) },
                        onNotificationClick = {},
                    )
                }
            }

            receiptScreen(
                onBack = { navController.popBackStack() },
                findExpense = { id ->
                    expenses.firstOrNull { it.id == id }?.let { item ->
                        ReceiptExpense(
                            expenseId = item.id,
                            title = item.title,
                            groupName = item.group.name,
                            amountCents = item.amountCents,
                            paidByName = item.payer.fullName,
                            splitCount = item.splits.count { it.isSelected },
                        )
                    }
                },
            )

            // Expense Flow Screens
            composable(ExpenseRoutes.ADD) {
                val initial = selectedGroup ?: expenseGroups.firstOrNull()
                    ?: ExpenseGroup(id = "", name = "Group", memberCount = 0, expenseCount = 0)
                AddExpenseScreen(
                    initialGroup = initial,
                    groups = expenseGroups,
                    members = groupMembers,
                    onContinueToSplit = { item ->
                        activeExpenseItem = item
                        navController.navigate(ExpenseRoutes.SPLIT)
                    },
                    onSaveDraft = { item ->
                        scope.launch {
                            expensesRepository.createExpense(
                                groupId = item.group.id,
                                groupName = item.group.name,
                                paidByUserId = item.payer.id,
                                title = item.title,
                                amountCents = item.amountCents,
                                currency = item.currency,
                                splitType = "EQUAL",
                                splits = item.splits.filter { it.isSelected }.map { it.member.id to it.amountCents },
                            ).onSuccess { created ->
                                expenses = listOf(created) + expenses
                                groupsState.refresh()
                            }
                            navController.popBackStack(Screen.Home.route, inclusive = false)
                        }
                    },
                    onDismiss = { navController.popBackStack() }
                )
            }

            composable(ExpenseRoutes.SPLIT) {
                val item = activeExpenseItem
                if (item != null) {
                    SplitExpenseScreen(
                        expenseItem = item,
                        onConfirmSplit = { confirmed ->
                            scope.launch {
                                expensesRepository.createExpense(
                                    groupId = confirmed.group.id,
                                    groupName = confirmed.group.name,
                                    paidByUserId = confirmed.payer.id,
                                    title = confirmed.title,
                                    amountCents = confirmed.amountCents,
                                    currency = confirmed.currency,
                                    splitType = "EQUAL",
                                    splits = confirmed.splits.filter { it.isSelected }.map { it.member.id to it.amountCents },
                                ).onSuccess { created ->
                                    expenses = listOf(created) + expenses.filter { it.id != created.id }
                                    activeExpenseItem = created
                                    groupsState.refresh()
                                    navController.navigate(ExpenseRoutes.DETAILS) {
                                        popUpTo(Screen.Home.route)
                                    }
                                }
                            }
                        },
                        onBack = { navController.popBackStack() }
                    )
                }
            }

            composable(ExpenseRoutes.DETAILS) {
                val item = activeExpenseItem
                if (item != null) {
                    ExpenseDetailsScreen(
                        expenseItem = item,
                        onEditExpense = { navController.navigate(ExpenseRoutes.EDIT) },
                        onBack = { navController.popBackStack() },
                        onOpenReceipt = { navController.navigateToReceipt(item.id) }
                    )
                }
            }

            composable(ExpenseRoutes.EDIT) {
                val item = activeExpenseItem
                if (item != null) {
                    EditExpenseScreen(
                        expenseItem = item,
                        groups = expenseGroups,
                        members = groupMembers,
                        onSave = { updated ->
                            scope.launch {
                                expensesRepository.updateExpense(
                                    expenseId = updated.id,
                                    title = updated.title,
                                    amountCents = updated.amountCents,
                                    paidByUserId = updated.payer.id,
                                    splitType = "EQUAL",
                                    splits = updated.splits.filter { it.isSelected }.map { it.member.id to it.amountCents },
                                ).onSuccess {
                                    expenses = expenses.map { if (it.id == updated.id) updated else it }
                                    activeExpenseItem = updated
                                    groupsState.refresh()
                                }
                                navController.popBackStack()
                            }
                        },
                        onCancel = { navController.popBackStack() }
                    )
                }
            }

            // Payment Routes
            composable(PaymentRoutes.PAYMENT_METHODS) {
                PaymentMethodsScreen(
                    cards = savedCards,
                    onAddCard = { navController.navigate(PaymentRoutes.addEditCardRoute()) },
                    onManageCard = { cardId -> navController.navigate(PaymentRoutes.addEditCardRoute(cardId)) },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = PaymentRoutes.ADD_EDIT_CARD,
                arguments = listOf(
                    navArgument("cardId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                )
            ) { backStackEntry ->
                val cardId = backStackEntry.arguments?.getString("cardId")
                val cardToEdit = savedCards.firstOrNull { it.id == cardId }
                AddEditCardScreen(
                    cardToEdit = cardToEdit,
                    onSaveCard = { updatedCard ->
                        scope.launch {
                            paymentRepository.saveCard(updatedCard, isNew = cardToEdit == null)
                                .onSuccess { saved ->
                                    paymentRepository.getCards().onSuccess { savedCards = it }
                                    if (saved.isDefault || selectedPaymentCard == null) {
                                        selectedPaymentCard = saved
                                    }
                                }
                            navController.popBackStack()
                        }
                    },
                    onCancel = { navController.popBackStack() }
                )
            }

            composable(PaymentRoutes.PAY_MY_SHARE) {
                PayMyShareScreen(
                    context = activeShareContext,
                    savedCards = savedCards,
                    onBack = { navController.popBackStack() },
                    onClose = { navController.popBackStack() },
                    onProceedToConfirm = { card, note ->
                        selectedPaymentCard = card
                        activeShareContext = activeShareContext.copy(note = note)
                        navController.navigate(PaymentRoutes.CONFIRM_PAYMENT)
                    },
                    onAddNewCard = {
                        navController.navigate(PaymentRoutes.addEditCardRoute())
                    }
                )
            }

            composable(PaymentRoutes.CONFIRM_PAYMENT) {
                val card = selectedPaymentCard ?: savedCards.firstOrNull { it.isDefault } ?: savedCards.firstOrNull()
                if (card != null) {
                    ConfirmPaymentScreen(
                        context = activeShareContext,
                        card = card,
                        senderName = profile.fullName,
                        onConfirm = {
                            scope.launch {
                                paymentRepository.recordSettlement(
                                    context = activeShareContext,
                                    card = card,
                                    currencyCode = profile.currency.code,
                                ).onSuccess { receipt ->
                                    activeReceipt = receipt
                                    groupsState.refresh()
                                    navController.navigate(PaymentRoutes.PAYMENT_RESULT)
                                }
                            }
                        },
                        onBack = { navController.popBackStack() },
                        onEditDetails = { navController.popBackStack() }
                    )
                }
            }

            composable(PaymentRoutes.PAYMENT_RESULT) {
                PaymentResultScreen(
                    receipt = activeReceipt ?: PaymentReceipt(),
                    onDone = {
                        navController.navigate(Screen.Home.route) {
                            popUpTo(Screen.Home.route) { inclusive = true }
                        }
                    },
                    onViewDetails = {
                        navController.navigate(Screen.Home.route) {
                            popUpTo(Screen.Home.route) { inclusive = true }
                        }
                    }
                )
            }

            // Profile tab
            navigation(startDestination = ProfileRoutes.HOME, route = Screen.Profile.route) {
                composable(ProfileRoutes.HOME) {
                    val netCents = netBalanceCents(groupsState.groups)
                    ProfileScreen(
                        profile = profile,
                        netOwedBalance = netCents / 100.0,
                        onCurrencyChange = { newCurrency ->
                            val updated = profile.copy(currency = newCurrency)
                            profile = updated
                            scope.launch { profileRepository.updateProfile(updated) }
                        },
                        onEditProfile = { navController.navigate(ProfileRoutes.EDIT) },
                        onNotificationSettings = { navController.navigate(ProfileRoutes.NOTIFICATIONS) },
                        onPaymentMethods = { navController.navigate(PaymentRoutes.PAYMENT_METHODS) },
                        onLogout = {
                            scope.launch {
                                prefsStore.clear()
                                authViewModel.signOut()
                            }
                            navController.navigate(AuthRoutes.LOGIN) {
                                popUpTo(navController.graph.id) { inclusive = true }
                            }
                        }
                    )
                }
                composable(ProfileRoutes.EDIT) {
                    EditProfileScreen(
                        profile = profile,
                        onSave = { updated ->
                            profile = updated
                            scope.launch { profileRepository.updateProfile(updated) }
                            navController.popBackStack()
                        },
                        onBack = { navController.popBackStack() }
                    )
                }
                composable(ProfileRoutes.NOTIFICATIONS) {
                    NotificationSettingsScreen(
                        settings = notificationSettings,
                        onSave = { updated ->
                            notificationSettings = updated
                            scope.launch { profileRepository.updateNotificationSettings(updated) }
                            navController.popBackStack()
                        },
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }
    }
}
