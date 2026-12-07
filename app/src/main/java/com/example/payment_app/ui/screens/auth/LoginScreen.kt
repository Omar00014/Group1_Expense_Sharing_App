
package com.example.payment_app.ui.screens.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Image
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.payment_app.R

// Colors shared by the authentication screens
val DarkBackground = Color(0xFF010516)
val PillLight = Color(0xFFEFEFF1)

// Additional authentication colors
val AuthBackground = Color(0xFF1A1D23)
val AuthFieldColor = Color(0xFFF0F0F0)
val AuthButtonColor = Color(0xFFD9D9D9)

// Actual FairShare logo
@Composable
fun LogoCircle(size: Dp, modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(id = R.drawable.fairshare_logo),
        contentDescription = "FairShare logo",
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(24.dp)),
        contentScale = ContentScale.Fit
    )
}

// Rounded, light-gray text input used on Login and Sign Up.
@Composable
fun AuthTextField(
    placeholder: String,
    value: String,
    isPassword: Boolean = false,
    onValueChange: (String) -> Unit
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(placeholder) },
        singleLine = true,
        visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
        shape = RoundedCornerShape(16.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = PillLight,
            unfocusedContainerColor = PillLight,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            focusedTextColor = Color.Black,
            unfocusedTextColor = Color.Black
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

// Light-gray button. The caller decides what happens on click.
@Composable
fun AuthButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit = {}
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(52.dp),
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = PillLight,
            contentColor = Color.Black
        )
    ) {
        Text(text, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

// Login screen with navigation callbacks
@Composable
fun LoginScreen(
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    errorMessage: String? = null,
    onLogin: (email: String, password: String) -> Unit = { _, _ -> },
    onSignUp: () -> Unit = {},
    onForgotPassword: () -> Unit = {}
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DarkBackground)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        LogoCircle(150.dp)

        Spacer(Modifier.height(40.dp))

        AuthTextField("Email Address", email) {
            email = it
        }

        Spacer(Modifier.height(16.dp))

        AuthTextField("Password", password, isPassword = true) {
            password = it
        }

        if (errorMessage != null) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = errorMessage,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        Spacer(Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AuthButton("Sign Up", Modifier.weight(1f), enabled = !isLoading, onClick = onSignUp)
            AuthButton("Forgot\nPassword?", Modifier.weight(1f), enabled = !isLoading, onClick = onForgotPassword)
        }

        Spacer(Modifier.height(12.dp))

        AuthButton(
            text = if (isLoading) "Logging in..." else "Log In",
            modifier = Modifier.fillMaxWidth(),
            enabled = !isLoading,
            onClick = { onLogin(email, password) }
        )
    }
}

@Preview(showBackground = true)
@Composable
fun LoginScreenPreview() {
    LoginScreen()
}
