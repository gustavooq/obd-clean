package com.obdclean.app

import android.app.Application
import com.obdclean.app.data.preferences.ObdSettingsRepository
import com.obdclean.app.domain.dtc.OfflineDtcRepository
import com.obdclean.app.service.AlertOverlayController
import com.obdclean.app.service.ObdRuntimeCoordinator

class ObdCleanApplication : Application() {

    lateinit var settingsRepository: ObdSettingsRepository
        private set

    lateinit var dtcRepository: OfflineDtcRepository
        private set

    lateinit var alertOverlayController: AlertOverlayController
        private set

    lateinit var coordinator: ObdRuntimeCoordinator
        private set

    override fun onCreate() {
        super.onCreate()
        settingsRepository = ObdSettingsRepository(this)
        dtcRepository = OfflineDtcRepository.fromAssets(this)
        alertOverlayController = AlertOverlayController(this)
        coordinator = ObdRuntimeCoordinator(
            context = this,
            settingsRepository = settingsRepository,
            dtcRepository = dtcRepository,
            alertOverlayController = alertOverlayController
        )
    }
}
