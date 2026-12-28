package com.ringcheck.app.call

import com.ringcheck.app.data.CallerLookupEngine
import com.ringcheck.app.data.ContactsHelper
import com.ringcheck.app.data.SettingsRepository
import com.ringcheck.app.data.db.CallLogDao
import com.ringcheck.app.data.db.CallLogEntity
import com.ringcheck.app.domain.PhoneNumberAnalyzer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Coordinates real incoming call screening from RingCheckCallScreeningService:
 * fast local lookup, optional parallel online API update, floating overlay or
 * heads-up notification presentation, and instant dismissal on answer/hangup.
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

    fun onRealIncomingCall(rawNumber: String?, isRestrictedPresentation: Boolean) {
        activeLookupJob?.cancel()

        activeLookupJob = scope.launch {
            val settings = settingsRepository.getCurrentSettings()
            if (!settings.detectionEnabled) return@launch

            val isHidden = PhoneNumberAnalyzer.isHiddenNumber(rawNumber, isRestrictedPresentation)
            if (isHidden && !settings.warnHiddenNumber) {
                return@launch
            }

            if (!isHidden && settings.skipContacts && contactsHelper.isInContacts(rawNumber)) {
                return@launch
            }

            callStateMonitor.startMonitoring {
                dismissActiveAlert()
            }

            var insertedLogId: Long? = null

            lookupEngine.lookupFlow(
                rawNumber = rawNumber,
                settings = settings,
                isRestrictedPresentation = isRestrictedPresentation
            ).collect { result ->
                if (overlayController.canDrawOverlays()) {
                    overlayController.showOrUpdate(result)
                } else if (settings.fallbackNotification) {
                    notificationHelper.showFallbackAlert(result)
                }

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
                            timestamp = result.timestamp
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

    fun dismissActiveAlert() {
        activeLookupJob?.cancel()
        activeLookupJob = null
        callStateMonitor.stopMonitoring()
        overlayController.dismiss()
        notificationHelper.cancelFallbackAlert()
    }
}
