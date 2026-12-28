package com.ringcheck.app

import android.app.Application
import com.ringcheck.app.call.CallStateMonitor
import com.ringcheck.app.call.IncomingCallCoordinator
import com.ringcheck.app.call.OverlayDisplayController
import com.ringcheck.app.call.RingCheckNotificationHelper
import com.ringcheck.app.data.CallerLookupEngine
import com.ringcheck.app.data.ContactsHelper
import com.ringcheck.app.data.DataSyncManager
import com.ringcheck.app.data.HttpOnlineLookupClient
import com.ringcheck.app.data.SettingsRepository
import com.ringcheck.app.data.db.RingCheckDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(application: Application) {
    val database: RingCheckDatabase = RingCheckDatabase.getInstance(application)
    val phoneEntryDao = database.phoneEntryDao()
    val callLogDao = database.callLogDao()

    val settingsRepository = SettingsRepository(application)
    val contactsHelper = ContactsHelper(application)
    val onlineLookupClient = HttpOnlineLookupClient()
    val lookupEngine = CallerLookupEngine(phoneEntryDao, onlineLookupClient)
    val dataSyncManager = DataSyncManager(application, phoneEntryDao, settingsRepository)

    val notificationHelper = RingCheckNotificationHelper(application)
    val overlayController = OverlayDisplayController(application)
    val callStateMonitor = CallStateMonitor(application)

    val incomingCallCoordinator = IncomingCallCoordinator(
        settingsRepository = settingsRepository,
        contactsHelper = contactsHelper,
        lookupEngine = lookupEngine,
        callLogDao = callLogDao,
        overlayController = overlayController,
        notificationHelper = notificationHelper,
        callStateMonitor = callStateMonitor
    )
}

class RingCheckApplication : Application() {

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)

        appScope.launch {
            container.dataSyncManager.ensureSeedDataLoaded()
            val settings = container.settingsRepository.getCurrentSettings()
            container.dataSyncManager.schedulePeriodicSync(
                enabled = settings.autoSyncEnabled,
                intervalHours = settings.syncIntervalHours,
                wifiOnly = settings.syncWifiOnly
            )
        }
    }
}
