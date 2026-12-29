package com.aaalarm.ui.screens.lights

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aaalarm.light.LightSchedule
import com.aaalarm.light.LightScheduleRepository
import com.aaalarm.light.YeelightBulb
import com.aaalarm.light.YeelightBulbState
import com.aaalarm.light.YeelightDiscoveryRecord
import com.aaalarm.light.YeelightLanClient
import com.aaalarm.light.YeelightProtocol
import com.aaalarm.light.YeelightSeedRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LightsViewModel @Inject constructor(
    private val seedRepository: YeelightSeedRepository,
    private val lanClient: YeelightLanClient,
    private val scheduleRepository: LightScheduleRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        LightsUiState(bulbs = seedRepository.bulbsFlow.value),
    )
    val uiState: StateFlow<LightsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            seedRepository.bulbsFlow.collect { bulbs ->
                _uiState.update { state ->
                    state.copy(
                        bulbs = bulbs,
                        activeControlBulbId = state.activeControlBulbId?.takeIf { id ->
                            bulbs.any { it.id == id }
                        },
                    )
                }
            }
        }
        viewModelScope.launch {
            scheduleRepository.observeAll().collect { list ->
                _uiState.update { it.copy(schedules = list) }
            }
        }
        refreshAllBulbs(autoRediscover = false)
    }

    override fun onCleared() {
        lanClient.closeAllConnections()
        super.onCleared()
    }

    fun clearBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }

    fun refreshAllBulbs(autoRediscover: Boolean = true) {
        if (_uiState.value.isRefreshing) return
        val currentBulbs = _uiState.value.bulbs
        if (currentBulbs.isEmpty()) {
            _uiState.update {
                it.copy(isRefreshing = false, statusBanner = "Eşli ampul yok — Eşleştir ile ekleyin")
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { state ->
                val checkingMap = state.statuses.toMutableMap()
                currentBulbs.forEach { bulb ->
                    checkingMap[bulb.id] = (checkingMap[bulb.id] ?: BulbLiveStatus()).copy(checking = true)
                }
                state.copy(isRefreshing = true, statuses = checkingMap)
            }

            if (autoRediscover) {
                lanClient.refreshBulbIps(timeoutMs = 1_800L)
            }
            val latestBulbs = seedRepository.loadBulbs()
            val results = coroutineScope {
                latestBulbs.map { bulb ->
                    async {
                        val prev = _uiState.value.statuses[bulb.id]
                        val (updatedBulb, res) = lanClient.getProp(bulb)
                        val parsedState = res.rawResponse?.let { YeelightProtocol.parseGetPropResponse(it) }
                        val isOnline = (res.ok && parsedState != null) || res.udpAlive
                        updatedBulb.id to BulbLiveStatus(
                            online = isOnline,
                            checking = false,
                            state = parsedState ?: prev?.state,
                            latencyMs = res.latencyMs.takeIf { res.ok } ?: prev?.latencyMs,
                            error = if (isOnline) null else (res.errorMessage ?: "Yanıt yok"),
                        )
                    }
                }.awaitAll().toMap()
            }
            val onlineCount = results.values.count { it.online }
            val avgLatency = results.values.mapNotNull { it.latencyMs }.takeIf { it.isNotEmpty() }?.average()?.toInt()
            val suffix = avgLatency?.let { " · ort. ${it} ms" }.orEmpty()
            _uiState.update {
                it.copy(
                    isRefreshing = false,
                    statuses = results,
                    statusBanner = "$onlineCount/${latestBulbs.size} ampul çevrimiçi$suffix",
                )
            }
        }
    }

    fun refreshSingleBulb(bulb: YeelightBulb) {
        viewModelScope.launch {
            markChecking(bulb.id)
            val prev = _uiState.value.statuses[bulb.id]
            val (updatedBulb, res) = lanClient.getProp(bulb)
            val parsed = res.rawResponse?.let { YeelightProtocol.parseGetPropResponse(it) }
            val isOnline = (res.ok && parsed != null) || res.udpAlive
            updateBulbStatus(
                updatedBulb.id,
                BulbLiveStatus(
                    online = isOnline,
                    checking = false,
                    state = parsed ?: prev?.state,
                    latencyMs = res.latencyMs.takeIf { res.ok } ?: prev?.latencyMs,
                    error = if (isOnline) null else (res.errorMessage ?: "Yanıt yok"),
                ),
            )
        }
    }

    fun setBulbPower(bulb: YeelightBulb, on: Boolean) {
        optimisticUpdateState(bulb.id) { current ->
            (current ?: YeelightBulbState(powerOn = on, brightness = 100, colorTemp = 4000, rgb = 0xFFFFFF))
                .copy(powerOn = on)
        }
        viewModelScope.launch {
            val res = lanClient.setPower(bulb, on = on, durationMs = 300)
            if (res.ok) {
                markOnlineLatency(bulb.id, res.latencyMs)
            } else if (res.udpAlive) {
                markOnlineAlive(bulb.id)
            } else {
                _uiState.update { state ->
                    val prev = state.statuses[bulb.id] ?: BulbLiveStatus()
                    state.copy(
                        statuses = state.statuses + (
                            bulb.id to prev.copy(online = false, checking = false, error = res.errorMessage)
                        ),
                        statusBanner = "${bulb.ad}: ${res.errorMessage ?: "bağlantı hatası"}",
                    )
                }
            }
        }
    }

    fun setAllPower(on: Boolean) {
        val bulbs = _uiState.value.bulbs
        if (bulbs.isEmpty()) return
        bulbs.forEach { bulb ->
            optimisticUpdateState(bulb.id) { current ->
                (current ?: YeelightBulbState(powerOn = on, brightness = 100, colorTemp = 4000, rgb = 0xFFFFFF))
                    .copy(powerOn = on)
            }
        }
        viewModelScope.launch {
            val outcomes = coroutineScope {
                bulbs.map { bulb ->
                    async { bulb to lanClient.setPower(bulb, on = on, durationMs = 300) }
                }.awaitAll()
            }
            var okCount = 0
            val latencies = ArrayList<Long>()
            outcomes.forEach { (bulb, res) ->
                if (res.ok) {
                    okCount++
                    latencies.add(res.latencyMs)
                    markOnlineLatency(bulb.id, res.latencyMs)
                } else if (res.udpAlive) {
                    markOnlineAlive(bulb.id)
                }
            }
            val avg = latencies.takeIf { it.isNotEmpty() }?.average()?.toInt()
            val latLabel = avg?.let { " (${it} ms)" }.orEmpty()
            _uiState.update {
                it.copy(statusBanner = "${if (on) "Açıldı" else "Kapatıldı"}: $okCount/${bulbs.size}$latLabel")
            }
        }
    }

    fun applyQuickScene(label: String, brightness: Int, colorTemp: Int) {
        val bulbs = _uiState.value.bulbs
        if (bulbs.isEmpty()) return
        bulbs.forEach { bulb ->
            optimisticUpdateState(bulb.id) { current ->
                (current ?: YeelightBulbState(powerOn = true, brightness = brightness, colorTemp = colorTemp, rgb = 0xFFFFFF))
                    .copy(powerOn = true, brightness = brightness, colorTemp = colorTemp)
            }
        }
        viewModelScope.launch {
            val outcomes = coroutineScope {
                bulbs.map { bulb ->
                    async { bulb to lanClient.applyScene(bulb, brightness, colorTemp) }
                }.awaitAll()
            }
            var okCount = 0
            val latencies = ArrayList<Long>()
            outcomes.forEach { (bulb, res) ->
                if (res.ok) {
                    okCount++
                    latencies.add(res.latencyMs)
                    markOnlineLatency(bulb.id, res.latencyMs)
                } else if (res.udpAlive) {
                    markOnlineAlive(bulb.id)
                }
            }
            val avg = latencies.takeIf { it.isNotEmpty() }?.average()?.toInt()
            val latLabel = avg?.let { " (${it} ms)" }.orEmpty()
            _uiState.update {
                it.copy(statusBanner = "$label uygulandı: $okCount/${bulbs.size}$latLabel")
            }
        }
    }

    fun setBulbBrightness(bulb: YeelightBulb, brightness: Int) {
        optimisticUpdateState(bulb.id) { current ->
            (current ?: YeelightBulbState(powerOn = true, brightness = brightness, colorTemp = 4000, rgb = 0xFFFFFF))
                .copy(powerOn = true, brightness = brightness)
        }
        viewModelScope.launch {
            val res = lanClient.setBrightness(bulb, brightness, durationMs = 250)
            if (res.ok) {
                markOnlineLatency(bulb.id, res.latencyMs)
            } else if (res.udpAlive) {
                markOnlineAlive(bulb.id)
            } else {
                _uiState.update { it.copy(statusBanner = "${bulb.ad}: ${res.errorMessage ?: "parlaklık hatası"}") }
            }
        }
    }

    fun setBulbColorTemp(bulb: YeelightBulb, colorTemp: Int) {
        optimisticUpdateState(bulb.id) { current ->
            (current ?: YeelightBulbState(powerOn = true, brightness = 100, colorTemp = colorTemp, rgb = 0xFFFFFF))
                .copy(powerOn = true, colorTemp = colorTemp)
        }
        viewModelScope.launch {
            val res = lanClient.setColorTemp(bulb, colorTemp, durationMs = 250)
            if (res.ok) {
                markOnlineLatency(bulb.id, res.latencyMs)
            } else if (res.udpAlive) {
                markOnlineAlive(bulb.id)
            } else {
                _uiState.update { it.copy(statusBanner = "${bulb.ad}: ${res.errorMessage ?: "renk sıcaklığı hatası"}") }
            }
        }
    }

    fun setBulbRgb(bulb: YeelightBulb, rgb: Int, label: String) {
        val currentBright = _uiState.value.statuses[bulb.id]?.state?.brightness ?: 100
        optimisticUpdateState(bulb.id) { current ->
            (current ?: YeelightBulbState(powerOn = true, brightness = currentBright, colorTemp = 4000, rgb = rgb))
                .copy(powerOn = true, rgb = rgb)
        }
        viewModelScope.launch {
            val res = lanClient.setRgb(bulb, rgb = rgb, brightness = currentBright)
            if (res.ok) {
                markOnlineLatency(bulb.id, res.latencyMs)
                _uiState.update { it.copy(statusBanner = "${bulb.ad}: $label (${res.latencyMs} ms)") }
            } else if (res.udpAlive) {
                markOnlineAlive(bulb.id)
            } else {
                _uiState.update { it.copy(statusBanner = "${bulb.ad}: ${res.errorMessage ?: "renk hatası"}") }
            }
        }
    }

    // --- Pairing & Device Management ---

    fun openPairingSheet() {
        _uiState.update { it.copy(showPairingSheet = true) }
        if (_uiState.value.discoveredItems.isEmpty()) {
            scanSsdp()
        }
    }

    fun closePairingSheet() {
        _uiState.update { it.copy(showPairingSheet = false) }
    }

    fun scanSsdp() {
        viewModelScope.launch {
            _uiState.update { it.copy(isScanning = true, statusBanner = "SSDP ile ağ taranıyor...") }
            val records = lanClient.discoverBulbs(timeoutMs = 2_200L)
            val mapped = mapDiscovered(records)
            val updates = YeelightProtocol.resolveIpUpdates(_uiState.value.bulbs, records)
            seedRepository.updateResolvedIps(updates)
            // Immediately hydrate live online status from SSDP records too
            records.forEach { rec ->
                val matchedBulb = _uiState.value.bulbs.firstOrNull {
                    YeelightProtocol.normalizeHexId(it.id) == YeelightProtocol.normalizeHexId(rec.id)
                }
                if (matchedBulb != null) {
                    val prev = _uiState.value.statuses[matchedBulb.id]
                    updateBulbStatus(
                        matchedBulb.id,
                        BulbLiveStatus(
                            online = true,
                            checking = false,
                            state = rec.state ?: prev?.state,
                            latencyMs = prev?.latencyMs,
                            error = null,
                        ),
                    )
                }
            }
            _uiState.update {
                it.copy(
                    isScanning = false,
                    discoveredItems = mapped,
                    statusBanner = if (records.isEmpty()) {
                        "SSDP yanıtı yok — /24 taraması veya manuel IP deneyin"
                    } else {
                        "${records.size} Yeelight ampul bulundu"
                    },
                )
            }
        }
    }

    fun scanSubnetFallback() {
        viewModelScope.launch {
            _uiState.update { it.copy(isSubnetScanning = true, statusBanner = "Yerel alt ağ taranıyor (TCP 55443)...") }
            val records = lanClient.scanSubnetForBulbs()
            val mapped = mapDiscovered(records)
            _uiState.update {
                it.copy(
                    isSubnetScanning = false,
                    discoveredItems = mapped,
                    statusBanner = if (records.isEmpty()) {
                        "TCP 55443 açık ampul bulunamadı"
                    } else {
                        "Alt ağda ${records.size} ampul bulundu"
                    },
                )
            }
        }
    }

    fun pairDiscoveredBulb(record: YeelightDiscoveryRecord, customName: String = "") {
        val existingCount = _uiState.value.bulbs.size + 1
        val name = customName.trim().ifEmpty { "Ampul $existingCount (${record.ip.substringAfterLast('.')})" }
        val bulb = YeelightBulb(
            ad = name,
            xiaomiAd = name,
            ip = record.ip,
            port = record.port,
            id = record.id,
            mac = "",
            model = if (record.model == "colorc") "yeelink.light.colorc" else record.model,
            ssdpModel = record.model,
            fwVer = record.fwVer,
            ssdpFwVer = record.fwVer,
        )
        seedRepository.upsertBulb(bulb)
        _uiState.update { state ->
            state.copy(
                discoveredItems = mapDiscovered(state.discoveredItems.map { it.record }),
                statusBanner = "$name eşleştirildi",
            )
        }
        refreshSingleBulb(bulb)
    }

    fun pairManualIp(ipInput: String, portInput: String, nameInput: String) {
        val ip = ipInput.trim()
        val port = portInput.trim().toIntOrNull() ?: YeelightProtocol.DEFAULT_PORT
        if (ip.isEmpty()) {
            _uiState.update { it.copy(statusBanner = "Geçerli bir IP adresi girin") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isManualPairing = true) }
            val wakeId = lanClient.wakeViaUdp(ip)
            val probe = lanClient.sendCommand(ip, port, YeelightProtocol.buildGetPropCommand())
            if (!probe.ok) {
                _uiState.update {
                    it.copy(
                        isManualPairing = false,
                        statusBanner = "$ip:$port bağlantısı başarısız — LAN Kontrolü açık mı?",
                    )
                }
                return@launch
            }
            val ssdpMatch = if (wakeId == null) {
                lanClient.discoverBulbs(timeoutMs = 1_500L).firstOrNull { it.ip == ip }
            } else {
                null
            }
            val id = wakeId ?: ssdpMatch?.id ?: YeelightProtocol.normalizeHexId(ip.replace(".", ""))
            val name = nameInput.trim().ifEmpty { "Ampul ${ip.substringAfterLast('.')}" }
            val bulb = YeelightBulb(
                ad = name,
                xiaomiAd = name,
                ip = ip,
                port = port,
                id = id,
                mac = "",
                model = ssdpMatch?.model?.let { if (it == "colorc") "yeelink.light.colorc" else it } ?: "yeelight_lan",
                ssdpModel = ssdpMatch?.model.orEmpty(),
                fwVer = ssdpMatch?.fwVer.orEmpty(),
                ssdpFwVer = ssdpMatch?.fwVer.orEmpty(),
            )
            seedRepository.upsertBulb(bulb)
            val parsed = probe.rawResponse?.let { YeelightProtocol.parseGetPropResponse(it) }
            updateBulbStatus(
                bulb.id,
                BulbLiveStatus(online = true, checking = false, state = parsed, latencyMs = probe.latencyMs),
            )
            _uiState.update {
                it.copy(
                    isManualPairing = false,
                    statusBanner = "$name ($ip) eşleştirildi",
                )
            }
        }
    }

    fun restoreDefaultBulbs() {
        seedRepository.restoreDefaultSeeds()
        _uiState.update { it.copy(statusBanner = "Varsayılan 3 ampul geri yüklendi") }
        refreshAllBulbs(autoRediscover = false)
    }

    fun openBulbControl(bulb: YeelightBulb) {
        _uiState.update { it.copy(activeControlBulbId = bulb.id) }
        refreshSingleBulb(bulb)
    }

    fun closeBulbControl() {
        _uiState.update { it.copy(activeControlBulbId = null) }
    }

    fun renameBulb(bulbId: String, newName: String) {
        seedRepository.renameBulb(bulbId, newName)
        _uiState.update { it.copy(statusBanner = "Ampul adı güncellendi: ${newName.trim()}") }
    }

    fun removeBulb(bulbId: String) {
        val name = _uiState.value.bulbs.firstOrNull { it.id == bulbId }?.ad ?: "Ampul"
        seedRepository.removeBulb(bulbId)
        _uiState.update { state ->
            state.copy(
                activeControlBulbId = null,
                statuses = state.statuses - bulbId,
                statusBanner = "$name kaldırıldı",
            )
        }
    }

    // --- Scheduled Tasks ---

    fun openNewScheduleSheet() {
        _uiState.update {
            it.copy(
                editingSchedule = LightSchedule(),
                showScheduleSheet = true,
            )
        }
    }

    fun openEditScheduleSheet(schedule: LightSchedule) {
        _uiState.update {
            it.copy(
                editingSchedule = schedule,
                showScheduleSheet = true,
            )
        }
    }

    fun closeScheduleSheet() {
        _uiState.update {
            it.copy(
                editingSchedule = null,
                showScheduleSheet = false,
            )
        }
    }

    fun saveSchedule(schedule: LightSchedule) {
        viewModelScope.launch {
            scheduleRepository.save(schedule)
            _uiState.update {
                it.copy(
                    editingSchedule = null,
                    showScheduleSheet = false,
                    statusBanner = "Görev kaydedildi: ${schedule.label}",
                )
            }
        }
    }

    fun toggleScheduleEnabled(schedule: LightSchedule, enabled: Boolean) {
        viewModelScope.launch {
            scheduleRepository.setEnabled(schedule.id, enabled)
        }
    }

    fun deleteSchedule(scheduleId: Long) {
        viewModelScope.launch {
            scheduleRepository.delete(scheduleId)
            _uiState.update {
                it.copy(
                    editingSchedule = null,
                    showScheduleSheet = false,
                    statusBanner = "Görev silindi",
                )
            }
        }
    }

    fun runScheduleNow(schedule: LightSchedule) {
        viewModelScope.launch {
            _uiState.update { it.copy(runningScheduleId = schedule.id) }
            val report = scheduleRepository.executeSchedule(schedule, triggeredByAlarm = false)
            _uiState.update {
                it.copy(
                    runningScheduleId = null,
                    statusBanner = "${schedule.label}: ${report.statusText}",
                )
            }
        }
    }

    private fun mapDiscovered(records: List<YeelightDiscoveryRecord>): List<DiscoveredBulbItem> {
        val pairedById = _uiState.value.bulbs.associateBy { YeelightProtocol.normalizeHexId(it.id) }
        val pairedByIp = _uiState.value.bulbs.associateBy { it.ip }
        return records.map { rec ->
            val match = pairedById[YeelightProtocol.normalizeHexId(rec.id)] ?: pairedByIp[rec.ip]
            DiscoveredBulbItem(
                record = rec,
                alreadyPaired = match != null,
                pairedName = match?.ad,
            )
        }
    }

    private fun markChecking(bulbId: String) {
        _uiState.update { state ->
            val prev = state.statuses[bulbId] ?: BulbLiveStatus()
            state.copy(statuses = state.statuses + (bulbId to prev.copy(checking = true)))
        }
    }

    private fun updateBulbStatus(bulbId: String, status: BulbLiveStatus) {
        _uiState.update { state ->
            state.copy(statuses = state.statuses + (bulbId to status))
        }
    }

    private fun markOnlineLatency(bulbId: String, latencyMs: Long) {
        _uiState.update { state ->
            val prev = state.statuses[bulbId] ?: BulbLiveStatus()
            state.copy(
                statuses = state.statuses + (
                    bulbId to prev.copy(online = true, checking = false, latencyMs = latencyMs, error = null)
                ),
            )
        }
    }

    private fun markOnlineAlive(bulbId: String) {
        _uiState.update { state ->
            val prev = state.statuses[bulbId] ?: BulbLiveStatus()
            state.copy(
                statuses = state.statuses + (
                    bulbId to prev.copy(online = true, checking = false, error = null)
                ),
            )
        }
    }

    private fun optimisticUpdateState(
        bulbId: String,
        transform: (YeelightBulbState?) -> YeelightBulbState,
    ) {
        _uiState.update { state ->
            val prev = state.statuses[bulbId] ?: BulbLiveStatus()
            state.copy(
                statuses = state.statuses + (
                    bulbId to prev.copy(state = transform(prev.state))
                ),
            )
        }
    }
}
