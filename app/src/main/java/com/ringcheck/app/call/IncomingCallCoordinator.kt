package com.ringcheck.app.call

import com.ringcheck.app.data.CallerLookupEngine
import com.ringcheck.app.data.ContactsHelper
import com.ringcheck.app.data.SettingsRepository
import com.ringcheck.app.data.db.CallLogDao
import com.ringcheck.app.data.db.CallLogEntity
import com.ringcheck.app.domain.LookupResult
import com.ringcheck.app.domain.PhoneNumberAnalyzer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Coordinates incoming call screening (both real calls from CallScreeningService
 * and in-app simulated test calls), managing fast local lookup, parallel online API
 * update, overlay/fallback notification presentation, and instant dismissal on call end.
 */
class IncomingCallCoordinator(
    private val settingsRepository: SettingsRepository,
    private val contactsHelper: ContactsHelper,
    private val lookupEngine: CallerLookupEngine,
    private val callLogDao: CallLogDao,
    private val overlayController: OverlayDisplayController,
    private val notificationHelper: RingCheckNotificationHelper,
    private val callStateMonitor: CallStateMonitor
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeLookupJob: Job? = null

    private val _lastActiveResult = MutableStateFlow<LookupResult?>(null)
    val lastActiveResult: StateFlow<LookupResult?> = _lastActiveResult.asStateFlow()

    val isOverlayShowing: StateFlow<Boolean> = overlayController.isShowing

    fun onRealIncomingCall(rawNumber: String?, isRestrictedPresentation: Boolean) {
        startIncomingFlow(
            rawNumber = rawNumber,
            isRestrictedPresentation = isRestrictedPresentation,
            isSimulated = false
        )
    }

    fun simulateIncomingCall(rawNumber: String?, isRestrictedPresentation: Boolean = false) {
        startIncomingFlow(
            rawNumber = rawNumber,
            isRestrictedPresentation = isRestrictedPresentation,
            isSimulated = true
        )
    }

    fun dismissActiveAlert() {
        activeLookupJob?.cancel()
        activeLookupJob = null
        callStateMonitor.stopMonitoring()
        overlayController.dismiss()
        notificationHelper.cancelFallbackAlert()
    }

    private fun startIncomingFlow(
        rawNumber: String?,
        isRestrictedPresentation: Boolean,
        isSimulated: Boolean
    ) {
        activeLookupJob?.cancel()

        activeLookupJob = scope.launch {
            val settings = settingsRepository.getCurrentSettings()
            if (!isSimulated && !settings.detectionEnabled) return@launch

            val isHidden = PhoneNumberAnalyzer.isHiddenNumber(rawNumber, isRestrictedPresentation)
            if (isHidden && !settings.warnHiddenNumber) {
                return@launch
            }

            // Skip saved contacts automatically on real incoming calls
            if (!isSimulated && !isHidden && settings.skipContacts && contactsHelper.isInContacts(rawNumber)) {
                return@launch
            }

            if (!isSimulated) {
                callStateMonitor.startMonitoring {
                    dismissActiveAlert()
                }
            }

            var insertedLogId: Long? = null

            lookupEngine.lookupFlow(
                rawNumber = rawNumber,
                settings = settings,
                isRestrictedPresentation = isRestrictedPresentation
            ).collect { result ->
                _lastActiveResult.value = result

                // Display floating overlay card if authorized; otherwise fall back to heads-up notification
                if (overlayController.canDrawOverlays()) {
                    overlayController.showOrUpdate(result, isSimulated = isSimulated)
                } else if (settings.fallbackNotification) {
                    notificationHelper.showFallbackAlert(result)
                }

                // Persist or update call log record
                if (insertedLogId == null) {
                    insertedLogId = callLogDao.insert(
                        CallLogEntity(
                            phoneNumber = result.displayNumber,
                            normalizedNumber = result.normalizedNumber,
                            label = result.label,
                            category = result.category.name,
                            riskLevel = result.riskLevel.name,
                            source = result.source.name,
                            regionInfo = result.regionInfo,
                            detailNote = result.detailNote,
                            timestamp = result.timestamp,
                            isSimulated = isSimulated
                        )
                    )
                } else {
                    callLogDao.updateLogClassification(
                        id = insertedLogId!!,
                        label = result.label,
                        category = result.category.name,
                        riskLevel = result.riskLevel.name,
                        source = result.source.name,
                        detailNote = result.detailNote
                    )
                }
            }
        }
    }
}
