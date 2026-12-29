package com.aaalarm.ui.screens.lights

import com.aaalarm.light.LightSchedule
import com.aaalarm.light.YeelightBulb
import com.aaalarm.light.YeelightBulbState
import com.aaalarm.light.YeelightDiscoveryRecord

data class BulbLiveStatus(
    val online: Boolean = false,
    val checking: Boolean = false,
    val state: YeelightBulbState? = null,
    val latencyMs: Long? = null,
    val error: String? = null,
)

data class DiscoveredBulbItem(
    val record: YeelightDiscoveryRecord,
    val alreadyPaired: Boolean,
    val pairedName: String? = null,
)

data class LightsUiState(
    val bulbs: List<YeelightBulb> = emptyList(),
    val statuses: Map<String, BulbLiveStatus> = emptyMap(),
    val schedules: List<LightSchedule> = emptyList(),
    val isRefreshing: Boolean = false,
    val isScanning: Boolean = false,
    val isSubnetScanning: Boolean = false,
    val isManualPairing: Boolean = false,
    val discoveredItems: List<DiscoveredBulbItem> = emptyList(),
    val statusBanner: String? = null,
    val activeControlBulbId: String? = null,
    val showPairingSheet: Boolean = false,
    val editingSchedule: LightSchedule? = null,
    val showScheduleSheet: Boolean = false,
    val runningScheduleId: Long? = null,
) {
    val activeBulbCount: Int
        get() = bulbs.count { bulb -> statuses[bulb.id]?.state?.powerOn == true }

    val onlineBulbCount: Int
        get() = bulbs.count { bulb -> statuses[bulb.id]?.online == true }

    val activeControlBulb: YeelightBulb?
        get() = activeControlBulbId?.let { target -> bulbs.firstOrNull { it.id == target } }
}
