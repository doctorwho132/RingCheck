package com.ringcheck.app.call

import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.TelecomManager
import com.ringcheck.app.RingCheckApplication

/**
 * Android 10+ official CallScreeningService.
 * Strictly notify-only (never blocks, rejects, or silences calls): immediately responds
 * with allowCall and dispatches number identification to IncomingCallCoordinator.
 */
class RingCheckCallScreeningService : CallScreeningService() {

    override fun onScreenCall(callDetails: Call.Details) {
        // Always allow the call to ring normally (提示不攔截)
        val allowResponse = CallResponse.Builder()
            .setDisallowCall(false)
            .setRejectCall(false)
            .setSkipCallLog(false)
            .setSkipNotification(false)
            .build()
        respondToCall(callDetails, allowResponse)

        if (callDetails.callDirection != Call.Details.DIRECTION_INCOMING) {
            return
        }

        val presentation = callDetails.handlePresentation
        val isRestricted = presentation == TelecomManager.PRESENTATION_RESTRICTED ||
            presentation == TelecomManager.PRESENTATION_UNKNOWN ||
            presentation == TelecomManager.PRESENTATION_PAYPHONE

        val rawNumber = callDetails.handle?.schemeSpecificPart

        val app = application as? RingCheckApplication ?: return
        app.container.incomingCallCoordinator.onRealIncomingCall(
            rawNumber = rawNumber,
            isRestrictedPresentation = isRestricted
        )
    }
}
