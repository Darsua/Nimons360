package com.nimons360.app.ui.map

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.*
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.nimons360.app.ui.components.SendNotificationBottomSheet
import com.nimons360.app.ui.components.getDefaultGreeting
import com.nimons360.app.ui.theme.Nimons360Theme

class SendNotificationBottomSheetFragment : BottomSheetDialogFragment() {

    private var onSend: ((String) -> Unit)? = null
    private var isBroadcast: Boolean = true

    companion object {
        const val TAG = "SendNotificationBottomSheetFragment"
        private const val ARG_IS_BROADCAST = "is_broadcast"

        fun newInstance(isBroadcast: Boolean): SendNotificationBottomSheetFragment {
            return SendNotificationBottomSheetFragment().apply {
                arguments = Bundle().apply {
                    putBoolean(ARG_IS_BROADCAST, isBroadcast)
                }
            }
        }
    }

    fun setOnSendListener(listener: (String) -> Unit) {
        onSend = listener
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        isBroadcast = arguments?.getBoolean(ARG_IS_BROADCAST) ?: true
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = ComposeView(requireContext()).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setContent {
            Nimons360Theme {
                var message by remember { mutableStateOf("") }

                SendNotificationBottomSheet(
                    isBroadcast = isBroadcast,
                    onDismiss = { dismiss() },
                    message = message,
                    onMessageChange = { message = it },
                    onSend = {
                        val finalMsg = message.takeIf { it.isNotBlank() } ?: getDefaultGreeting()
                        onSend?.invoke(finalMsg)
                        dismiss()
                    }
                )
            }
        }
    }
}
