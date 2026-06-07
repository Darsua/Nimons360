package com.nimons360.app.ui.map

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.dp
import androidx.fragment.app.viewModels
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.nimons360.app.ui.components.NotificationSheetContent
import com.nimons360.app.ui.theme.Nimons360Theme
import com.nimons360.app.util.expandForLandscape
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class SendNotificationBottomSheetFragment : BottomSheetDialogFragment() {

    private val viewModel: MapViewModel by viewModels(
        ownerProducer = { requireParentFragment() },
    )

    private val isBroadcast: Boolean
        get() = requireArguments().getBoolean(ARG_IS_BROADCAST)

    private val familyId: Int
        get() = requireArguments().getInt(ARG_FAMILY_ID)

    private val targetUserId: Int?
        get() = requireArguments()
            .getInt(ARG_TARGET_USER_ID, NO_TARGET_USER_ID)
            .takeIf { it != NO_TARGET_USER_ID }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = ComposeView(requireContext()).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setContent {
            Nimons360Theme {
                var message by rememberSaveable { mutableStateOf("") }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                ) {
                    NotificationSheetContent(
                        isBroadcast = isBroadcast,
                        message = message,
                        onMessageChange = { message = it },
                        onSend = { finalMessage ->
                            if (isBroadcast) {
                                viewModel.sendBroadcast(familyId, finalMessage)
                            } else {
                                targetUserId?.let { userId ->
                                    viewModel.sendGreeting(familyId, userId, finalMessage)
                                }
                            }
                            dismiss()
                        },
                        onDismiss = { dismiss() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 36.dp),
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        (dialog as? BottomSheetDialog)?.expandForLandscape()
    }

    companion object {
        const val TAG = "SendNotificationBottomSheetFragment"

        private const val ARG_IS_BROADCAST = "is_broadcast"
        private const val ARG_FAMILY_ID = "family_id"
        private const val ARG_TARGET_USER_ID = "target_user_id"
        private const val NO_TARGET_USER_ID = -1

        fun newBroadcastInstance(familyId: Int) =
            SendNotificationBottomSheetFragment().apply {
                arguments = Bundle().apply {
                    putBoolean(ARG_IS_BROADCAST, true)
                    putInt(ARG_FAMILY_ID, familyId)
                }
            }

        fun newGreetingInstance(
            familyId: Int,
            targetUserId: Int,
        ) = SendNotificationBottomSheetFragment().apply {
            arguments = Bundle().apply {
                putBoolean(ARG_IS_BROADCAST, false)
                putInt(ARG_FAMILY_ID, familyId)
                putInt(ARG_TARGET_USER_ID, targetUserId)
            }
        }
    }
}
