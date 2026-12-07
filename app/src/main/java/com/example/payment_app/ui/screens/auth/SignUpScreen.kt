
package com.example.payment_app.ui.screens.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.example.payment_app.ui.screens.profile.Currency
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Figma 03 - Sign up / personal details.
// Navigation is passed in from ExpenseApp.kt through callbacks.
@Composable
fun SignUpScreen(
    isLoading: Boolean = false,
    errorMessage: String? = null,
    infoMessage: String? = null,
    onBack: () -> Unit = {},
    onSignUp: (fullName: String, username: String, email: String, password: String, currency: Currency) -> Unit = { _, _, _, _, _ -> }
) {
    var fullName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var selectedCurrency by remember { mutableStateOf(Currency.USD) }

    // Column stacks everything vertically.
    // verticalScroll allows the form to scroll on smaller screens.
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        LogoCircle(110.dp)

        Spacer(Modifier.height(24.dp))

        // Input fields are shared with LoginScreen.kt.
        AuthTextField("Full Name", fullName) {
            fullName = it
        }

        Spacer(Modifier.height(8.dp))

        AuthTextField("Email Address", email) {
            email = it
        }

        Spacer(Modifier.height(8.dp))

        AuthTextField("Password", password, isPassword = true) {
            password = it
        }

        Spacer(Modifier.height(8.dp))

        AuthTextField("Username", username) {
            username = it
        }

        Spacer(Modifier.height(8.dp))

        // Label above the currency box.
        Text(
            "Primary currency · USD or EUR",
            color = Color.White,
            fontSize = 12.sp,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(4.dp))

        // Currency toggle between USD and EUR.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(PillLight, RoundedCornerShape(16.dp))
                .clickable {
                    selectedCurrency = if (selectedCurrency == Currency.USD) Currency.EUR else Currency.USD
                }
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                selectedCurrency.code,
                color = Color.Black,
                modifier = Modifier.weight(1f)
            )

            Text("⇄", color = Color.Black)
        }

        if (errorMessage != null) {
            Spacer(Modifier.height(10.dp))
            Text(errorMessage, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
        }
        if (infoMessage != null) {
            Spacer(Modifier.height(10.dp))
            Text(infoMessage, color = Color(0xFF81C784), fontSize = 12.sp)
        }

        Spacer(Modifier.height(16.dp))

        // Back and Sign Up buttons.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AuthButton("Back", Modifier.weight(1f), enabled = !isLoading, onClick = onBack)
            AuthButton(
                text = if (isLoading) "Creating..." else "Sign Up",
                modifier = Modifier.weight(1f),
                enabled = !isLoading,
                onClick = { onSignUp(fullName, username, email, password, selectedCurrency) }
            )
        }
    }
}

// Android Studio preview
@Preview(showBackground = true)
@Composable
fun SignUpScreenPreview() {
    SignUpScreen()
}
