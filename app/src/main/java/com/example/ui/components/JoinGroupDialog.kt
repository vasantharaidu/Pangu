package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.util.PanguDeepLink

@Composable
fun JoinGroupDialog(
    onDismiss: () -> Unit,
    onJoin: (PanguDeepLink.GroupInvite) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var rawInput by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Join a Group") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Paste a Pangu invite link, the shared WhatsApp invite message, or a Group ID to join or rejoin with your verified Google email.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = rawInput,
                    onValueChange = {
                        rawInput = it
                        if (errorText != null) errorText = null
                    },
                    label = { Text("Invite link or Group ID") },
                    placeholder = { Text("https://.../join?groupId=...") },
                    maxLines = 3,
                    isError = errorText != null,
                    supportingText = errorText?.let { msg -> { Text(msg) } },
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                val pasted = clipboard.getText()?.text.orEmpty()
                                if (pasted.isNotBlank()) {
                                    rawInput = pasted
                                    errorText = null
                                }
                            },
                            modifier = Modifier.testTag("join_group_paste_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentPaste,
                                contentDescription = "Paste invite link"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("join_group_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val invite = PanguDeepLink.parseJoinInput(rawInput)
                    if (invite == null) {
                        errorText = "Enter a valid Pangu invite link or Group ID."
                    } else {
                        onJoin(invite)
                    }
                },
                modifier = Modifier.testTag("join_group_confirm_button")
            ) {
                Text("Join")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
