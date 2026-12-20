package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun SecureInviteClaimDialog(
    onDismiss: () -> Unit,
    onVerified: (name: String, phone: String, upiId: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var upiId by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }

    fun normalizedPhone(): String {
        val digits = phone.filter(Char::isDigit)
        return when {
            digits.length == 10 -> digits
            digits.length == 12 && digits.startsWith("91") -> digits.drop(2)
            digits.length == 11 && digits.startsWith("0") -> digits.drop(1)
            else -> ""
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Accept Pangu invitation") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Your verified sign-in email is captured automatically. Enter your name and mobile number to join. " +
                        "No mobile OTP is required. UPI ID is optional. If this email already belongs to a member, " +
                        "Pangu will reuse that Member ID."
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    label = { Text("Your name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it.filter { c -> c.isDigit() || c == '+' || c == ' ' || c == '-' }.take(18) },
                    label = { Text("Mobile number") },
                    placeholder = { Text("+91 98765 43210") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = upiId,
                    onValueChange = { upiId = it.trim().take(80) },
                    label = { Text("UPI ID (optional)") },
                    placeholder = { Text("name@bank") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (message.isNotBlank()) {
                    Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && normalizedPhone().length == 10 &&
                    normalizedPhone().firstOrNull()?.let { it in '6'..'9' } == true,
                onClick = {
                    val mobile = normalizedPhone()
                    if (name.isBlank() || mobile.length != 10 || mobile.firstOrNull()?.let { it !in '6'..'9' } != false) {
                        message = "Enter your name and a valid Indian mobile number."
                    } else {
                        onVerified(name.trim(), mobile, upiId.trim())
                    }
                }
            ) { Text("Join group") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
