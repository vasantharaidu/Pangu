package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import java.util.concurrent.TimeUnit

@Composable
fun SecureInviteClaimDialog(
    onDismiss: () -> Unit,
    onVerified: (name: String, phone: String) -> Unit
) {
    val context = LocalContext.current
    val auth = remember { FirebaseAuth.getInstance() }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var otp by remember { mutableStateOf("") }
    var verificationId by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    fun e164Phone(): String? {
        val digits = phone.filter(Char::isDigit)
        val ten = when {
            digits.length == 10 -> digits
            digits.length == 12 && digits.startsWith("91") -> digits.drop(2)
            digits.length == 11 && digits.startsWith("0") -> digits.drop(1)
            else -> return null
        }
        return if (ten.length == 10 && ten.first() in '6'..'9') "+91$ten" else null
    }

    fun finishVerification(credential: com.google.firebase.auth.PhoneAuthCredential) {
        val user = auth.currentUser
        val e164 = e164Phone()
        if (user == null || e164 == null) {
            busy = false
            message = "Sign in again and enter a valid Indian mobile number."
            return
        }

        fun complete() {
            user.getIdToken(true)
                .addOnSuccessListener {
                    busy = false
                    onVerified(name.trim(), e164)
                }
                .addOnFailureListener { error ->
                    busy = false
                    message = error.localizedMessage ?: "Could not refresh account verification."
                }
        }

        when {
            user.phoneNumber == e164 -> complete()
            user.phoneNumber.isNullOrBlank() -> user.linkWithCredential(credential)
                .addOnSuccessListener { complete() }
                .addOnFailureListener { error ->
                    busy = false
                    message = error.localizedMessage ?: "Mobile verification failed."
                }
            else -> user.updatePhoneNumber(credential)
                .addOnSuccessListener { complete() }
                .addOnFailureListener { error ->
                    busy = false
                    message = error.localizedMessage ?: "Mobile verification failed."
                }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Accept Pangu invitation") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Verify your email by signing in, then verify your mobile number with an OTP. " +
                        "If your email already matches a member record, Pangu will link that existing Member ID. " +
                        "Otherwise, a new member record will be created."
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
                if (verificationId != null) {
                    OutlinedTextField(
                        value = otp,
                        onValueChange = { otp = it.filter(Char::isDigit).take(6) },
                        label = { Text("SMS verification code") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (message.isNotBlank()) {
                    Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                if (busy) {
                    Spacer(Modifier.height(4.dp))
                    CircularProgressIndicator()
                }
            }
        },
        confirmButton = {
            if (verificationId == null) {
                Button(
                    enabled = !busy && name.isNotBlank() && e164Phone() != null,
                    onClick = {
                        val activity = context.findActivity()
                        val e164 = e164Phone()
                        if (activity == null || e164 == null) {
                            message = "Enter a valid mobile number and try again."
                        } else {
                            busy = true
                            message = ""
                            val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
                                override fun onVerificationCompleted(credential: com.google.firebase.auth.PhoneAuthCredential) {
                                    finishVerification(credential)
                                }

                                override fun onVerificationFailed(error: com.google.firebase.FirebaseException) {
                                    busy = false
                                    message = error.localizedMessage ?: "Unable to send verification code."
                                }

                                override fun onCodeSent(
                                    id: String,
                                    token: PhoneAuthProvider.ForceResendingToken
                                ) {
                                    busy = false
                                    verificationId = id
                                    message = "Verification code sent. Enter the six-digit code."
                                }
                            }
                            val options = PhoneAuthOptions.newBuilder(auth)
                                .setPhoneNumber(e164)
                                .setTimeout(60L, TimeUnit.SECONDS)
                                .setActivity(activity)
                                .setCallbacks(callbacks)
                                .build()
                            PhoneAuthProvider.verifyPhoneNumber(options)
                        }
                    }
                ) { Text("Send OTP") }
            } else {
                Button(
                    enabled = !busy && otp.length == 6,
                    onClick = {
                        val id = verificationId ?: return@Button
                        busy = true
                        message = ""
                        finishVerification(PhoneAuthProvider.getCredential(id, otp))
                    }
                ) { Text("Verify & Continue") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") }
        }
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
