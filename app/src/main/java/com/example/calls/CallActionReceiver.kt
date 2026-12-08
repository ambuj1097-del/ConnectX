package com.example.calls

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.firebase.FirestoreCallSignalingRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == CallNotificationHelper.ACTION_REJECT) {
            val callId = intent.getStringExtra(CallNotificationHelper.EXTRA_CALL_ID) ?: return
            CallNotificationHelper.dismissIncomingCallNotification(context)
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    FirestoreCallSignalingRepository(context).updateCallStatus(callId, "REJECTED")
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
