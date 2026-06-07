package com.nimons360.app.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Calendar

fun getDefaultGreeting(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when (hour) {
        in 0..11 -> "Good Morning!"
        in 12..17 -> "Good Afternoon!"
        else -> "Good Night!"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SendNotificationBottomSheet(
    isBroadcast: Boolean,
    onDismiss: () -> Unit,
    message: String,
    onMessageChange: (String) -> Unit,
    onSend: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 36.dp)
        ) {
            Text(
                text = if (isBroadcast) "Broadcast Message" else "Send Greeting",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 16.dp)
            )

            val quickGreeting = getDefaultGreeting()

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Quick Greeting (Time-based)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = {
                        onMessageChange(quickGreeting)
                        onSend()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                ) {
                    Text(quickGreeting)
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "Custom Message",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp)
            )

            OutlinedTextField(
                value = message,
                onValueChange = onMessageChange,
                placeholder = { Text("Type your message here...") },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = onSend,
                modifier = Modifier.fillMaxWidth(),
                enabled = true // Allow sending even if custom message is blank (will use default)
            ) {
                Text(if (message.isBlank()) "Send Default Greeting" else "Send Custom Message")
            }
        }
    }
}
