package com.ringcheck.app.call

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telephony.PhoneStateListener
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat

/**
 * Monitors active phone call state so that the incoming-call overlay or notification
 * is immediately dismissed as soon as the call is answered (OFFHOOK) or ends (IDLE).
 */
class CallStateMonitor(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val telephonyManager: TelephonyManager? =
        context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager

    private var activeCallback31: TelephonyCallback? = null
    @Suppress("DEPRECATION")
    private var legacyListener: PhoneStateListener? = null
    private var safetyTimeoutRunnable: Runnable? = null

    private var hasSeenRinging = false
    private var startedAtMs = 0L

    fun hasPhoneStatePermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun startMonitoring(onCallNoLongerRinging: () -> Unit) {
        stopMonitoring()
        hasSeenRinging = false
        startedAtMs = System.currentTimeMillis()

        // Safety fallback so overlay never remains stuck if READ_PHONE_STATE is not granted
        val timeout = Runnable {
            stopMonitoring()
            onCallNoLongerRinging()
        }
        safetyTimeoutRunnable = timeout
        mainHandler.postDelayed(timeout, SAFETY_TIMEOUT_MS)

        if (!hasPhoneStatePermission() || telephonyManager == null) {
            return
        }

        val handleState: (Int) -> Unit = { state ->
            when (state) {
                TelephonyManager.CALL_STATE_RINGING -> {
                    hasSeenRinging = true
                }
                TelephonyManager.CALL_STATE_OFFHOOK -> {
                    // User answered the call -> dismiss immediately
                    stopMonitoring()
                    onCallNoLongerRinging()
                }
                TelephonyManager.CALL_STATE_IDLE -> {
                    // Call hung up or missed -> dismiss once ringing was observed or grace elapsed
                    val elapsed = System.currentTimeMillis() - startedAtMs
                    if (hasSeenRinging || elapsed > IDLE_GRACE_MS) {
                        stopMonitoring()
                        onCallNoLongerRinging()
                    }
                }
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val callback = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                override fun onCallStateChanged(state: Int) {
                    handleState(state)
                }
            }
            activeCallback31 = callback
            try {
                telephonyManager.registerTelephonyCallback(context.mainExecutor, callback)
            } catch (_: SecurityException) {
                activeCallback31 = null
            }
        } else {
            @Suppress("DEPRECATION")
            val listener = object : PhoneStateListener() {
                @Deprecated("Deprecated in API 31")
                override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                    handleState(state)
                }
            }
            legacyListener = listener
            try {
                @Suppress("DEPRECATION")
                telephonyManager.listen(listener, PhoneStateListener.LISTEN_CALL_STATE)
            } catch (_: SecurityException) {
                legacyListener = null
            }
        }
    }

    fun stopMonitoring() {
        safetyTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        safetyTimeoutRunnable = null

        val tm = telephonyManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            activeCallback31?.let { cb ->
                try {
                    tm.unregisterTelephonyCallback(cb)
                } catch (_: Exception) {
                }
            }
            activeCallback31 = null
        } else {
            @Suppress("DEPRECATION")
            legacyListener?.let { listener ->
                try {
                    @Suppress("DEPRECATION")
                    tm.listen(listener, PhoneStateListener.LISTEN_NONE)
                } catch (_: Exception) {
                }
            }
            legacyListener = null
        }
    }

    companion object {
        private const val SAFETY_TIMEOUT_MS = 60_000L
        private const val IDLE_GRACE_MS = 1_500L
    }
}
