package com.nimons360.app.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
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
    onSend: (String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val configuration = LocalConfiguration.current
    val minimumSheetHeight = if (
        configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    ) {
        configuration.screenHeightDp.dp * 0.72f
    } else {
        0.dp
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        NotificationSheetContent(
            isBroadcast = isBroadcast,
            message = message,
            onMessageChange = onMessageChange,
            onSend = onSend,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = minimumSheetHeight)
                .padding(start = 20.dp, end = 20.dp, bottom = 36.dp),
        )
    }
}

@Composable
fun NotificationSheetContent(
    isBroadcast: Boolean,
    message: String,
    onMessageChange: (String) -> Unit,
    onSend: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val quickGreeting = getDefaultGreeting()

    Column(modifier = modifier) {
        Text(
            text = if (isBroadcast) "Broadcast Message" else "Send Greeting",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(bottom = 16.dp),
        )

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "Quick Greeting (Time-based)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = {
                    onMessageChange(quickGreeting)
                    onSend(quickGreeting)
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ),
            ) {
                Text(quickGreeting)
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = "Custom Message",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 4.dp),
        )

        OutlinedTextField(
            value = message,
            onValueChange = onMessageChange,
            placeholder = { Text("Type your message here...") },
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = {
                onSend(message.takeIf { it.isNotBlank() } ?: quickGreeting)
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (message.isBlank()) "Send Default Greeting" else "Send Custom Message")
        }
    }
}
