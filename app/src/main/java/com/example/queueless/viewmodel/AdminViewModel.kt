package com.example.queueless.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import com.example.queueless.model.Queue
import com.example.queueless.model.Service
import com.example.queueless.model.User
import com.example.queueless.repository.AuthRepository
import com.example.queueless.repository.QueueRepository
import com.google.firebase.firestore.ListenerRegistration

class AdminViewModel : ViewModel() {

    private val queueRepository = QueueRepository()
    private val authRepository = AuthRepository()

    private var servicesListener: ListenerRegistration? = null
    private var queuesListener: ListenerRegistration? = null

    private var allServicesCache: List<Service> = emptyList()
    private var todayQueuesCache: List<Queue> = emptyList()
    private var currentSearchQuery: String = ""

    private val _filteredServices = MutableLiveData<List<Service>>(emptyList())
    val filteredServices: LiveData<List<Service>> = _filteredServices

    // Menampung antrean aktif di loket (baik berstatus "Dipanggil" maupun "Dilayani")
    private val _currentlyServing = MutableLiveData<Queue?>(null)
    val currentlyServing: LiveData<Queue?> = _currentlyServing

    private val _waitingQueues = MutableLiveData<List<Queue>>(emptyList())
    val waitingQueues: LiveData<List<Queue>> = _waitingQueues

    private val _historyQueues = MutableLiveData<List<Queue>>(emptyList())
    val historyQueues: LiveData<List<Queue>> = _historyQueues

    // Triple(Total Hari Ini, Menunggu, Selesai)
    private val _dailyStats = MutableLiveData(Triple(0, 0, 0))
    val dailyStats: LiveData<Triple<Int, Int, Int>> = _dailyStats

    private val _adminProfile = MutableLiveData<User?>()
    val adminProfile: LiveData<User?> = _adminProfile

    private val _isLoading = MutableLiveData(false)
    val isLoading: LiveData<Boolean> = _isLoading

    // Pair(Queue terdeteksi, true jika konfirmasi hadir -> Dilayani / false jika selesai -> Selesai)
    private val _qrConfirmEvent = MutableLiveData<Pair<Queue, Boolean>?>()
    val qrConfirmEvent: LiveData<Pair<Queue, Boolean>?> = _qrConfirmEvent

    private val _toastEvent = MutableLiveData<Pair<String, String?>?>()
    val toastEvent: LiveData<Pair<String, String?>?> = _toastEvent

    init {
        startObserving()
        loadAdminProfile()
    }

    private fun startObserving() {
        _isLoading.value = true

        servicesListener = queueRepository.observeAllServices(
            onUpdate = { list ->
                _isLoading.value = false
                allServicesCache = list
                applySearchFilter()
            },
            onError = { e ->
                _isLoading.value = false
                _toastEvent.value = Pair("ERROR_GENERAL", e.localizedMessage)
            }
        )

        queuesListener = queueRepository.observeTodayQueues(
            onUpdate = { todayList ->
                _isLoading.value = false
                todayQueuesCache = todayList
                val waiting = todayList.filter { it.status == "Menunggu" }
                val doneCount = todayList.count { it.status == "Selesai" }

                _currentlyServing.value = todayList.firstOrNull {
                    it.status == "Dilayani" || it.status == "Dipanggil"
                }
                _waitingQueues.value = waiting
                _historyQueues.value = todayList.filter {
                    it.status == "Selesai" || it.status == "Dibatalkan"
                }.sortedByDescending { it.nomorUrut }
                _dailyStats.value = Triple(todayList.size, waiting.size, doneCount)
            },
            onError = { e ->
                _isLoading.value = false
                _toastEvent.value = Pair("ERROR_GENERAL", e.localizedMessage)
            }
        )
    }

    private fun loadAdminProfile() {
        val uid = authRepository.getCurrentUserUid() ?: return
        authRepository.fetchUserProfile(uid) { result ->
            result.onSuccess { _adminProfile.value = it }
        }
    }

    fun getAllServicesSnapshot(): List<Service> = allServicesCache

    fun getTodayQueuesSnapshot(): List<Queue> = todayQueuesCache

    fun getTodayDateString(): String = queueRepository.getTodayDateString()

    fun setSearchQuery(query: String) {
        currentSearchQuery = query
        applySearchFilter()
    }

    fun getCurrentSearchQuery(): String = currentSearchQuery

    private fun applySearchFilter() {
        val q = currentSearchQuery.trim().lowercase()
        _filteredServices.value = if (q.isEmpty()) {
            allServicesCache
        } else {
            allServicesCache.filter {
                it.namaLayanan.lowercase().contains(q) || it.kodePrefix.lowercase().contains(q)
            }
        }
    }

    fun saveService(service: Service) {
        _isLoading.value = true
        queueRepository.saveService(service) { result ->
            _isLoading.value = false
            result.onSuccess {
                _toastEvent.value = Pair("SERVICE_SAVED", null)
            }.onFailure { e ->
                _toastEvent.value = Pair("ERROR_GENERAL", e.localizedMessage)
            }
        }
    }

    fun deleteService(serviceId: String) {
        _isLoading.value = true
        queueRepository.deleteService(serviceId) { result ->
            _isLoading.value = false
            result.onSuccess {
                _toastEvent.value = Pair("SERVICE_DELETED", null)
            }.onFailure { e ->
                _toastEvent.value = Pair("ERROR_GENERAL", e.localizedMessage)
            }
        }
    }

    fun callNextQueue() {
        val current = _currentlyServing.value
        if (current != null) {
            _toastEvent.value = Pair("FINISH_CURRENT_FIRST", current.nomorAntrean)
            return
        }
        val nextQueue = _waitingQueues.value?.firstOrNull()
        if (nextQueue == null) {
            _toastEvent.value = Pair("NO_WAITING_QUEUE", null)
            return
        }
        queueRepository.updateQueueStatus(nextQueue.id, "Dipanggil") { result ->
            result.onSuccess {
                _toastEvent.value = Pair("QUEUE_CALLED", nextQueue.nomorAntrean)
            }.onFailure { e ->
                _toastEvent.value = Pair("ERROR_GENERAL", e.localizedMessage)
            }
        }
    }

    fun recallCurrentQueue() {
        val current = _currentlyServing.value
        if (current == null) {
            _toastEvent.value = Pair("NO_SERVING_TO_FINISH", null)
            return
        }
        _toastEvent.value = Pair("QUEUE_CALLED", current.nomorAntrean)
    }

    fun startServingCurrentQueue() {
        val current = _currentlyServing.value
        if (current == null) {
            _toastEvent.value = Pair("NO_SERVING_TO_FINISH", null)
            return
        }
        if (current.status == "Dilayani") {
            return
        }
        queueRepository.updateQueueStatus(current.id, "Dilayani") { result ->
            result.onSuccess {
                _toastEvent.value = Pair("QUEUE_SERVING_STARTED", current.nomorAntrean)
            }.onFailure { e ->
                _toastEvent.value = Pair("ERROR_GENERAL", e.localizedMessage)
            }
        }
    }

    fun skipCurrentQueue(requeueToBack: Boolean) {
        val current = _currentlyServing.value
        if (current == null) {
            _toastEvent.value = Pair("NO_SERVING_TO_FINISH", null)
            return
        }
        queueRepository.skipQueue(current.id, requeueToBack) { result ->
            result.onSuccess {
                val eventCode = if (requeueToBack) {
                    "QUEUE_SKIPPED_REQUEUE"
                } else {
                    "QUEUE_SKIPPED_CANCELLED"
                }
                _toastEvent.value = Pair(eventCode, current.nomorAntrean)
            }.onFailure { e ->
                _toastEvent.value = Pair("ERROR_GENERAL", e.localizedMessage)
            }
        }
    }

    fun finishCurrentQueue() {
        val current = _currentlyServing.value
        if (current == null) {
            _toastEvent.value = Pair("NO_SERVING_TO_FINISH", null)
            return
        }
        queueRepository.updateQueueStatus(current.id, "Selesai") { result ->
            result.onSuccess {
                _toastEvent.value = Pair("QUEUE_FINISHED", current.nomorAntrean)
            }.onFailure { e ->
                _toastEvent.value = Pair("ERROR_GENERAL", e.localizedMessage)
            }
        }
    }

    fun verifyQueueFromQrPayload(rawPayload: String) {
        val parts = rawPayload.trim().split("|")
        if (parts.size != 5 || parts[0] != "QUEUELESS") {
            _toastEvent.value = Pair("QR_INVALID", null)
            return
        }

        val queueId = parts[1].trim()
        val nomorAntrean = parts[2].trim()
        val tanggal = parts[4].trim()

        if (queueId.isEmpty() || nomorAntrean.isEmpty()) {
            _toastEvent.value = Pair("QR_INVALID", null)
            return
        }

        val today = queueRepository.getTodayDateString()
        if (tanggal != today) {
            _toastEvent.value = Pair("QR_EXPIRED", nomorAntrean)
            return
        }

        val activeServing = _currentlyServing.value
        if (activeServing != null && activeServing.id != queueId) {
            _toastEvent.value = Pair("QR_MISMATCH_SERVING", activeServing.nomorAntrean)
            return
        }

        _isLoading.value = true
        queueRepository.fetchQueueById(queueId) { result ->
            _isLoading.value = false
            result.onSuccess { queue ->
                if (queue.tanggal != today) {
                    _toastEvent.value = Pair("QR_EXPIRED", queue.nomorAntrean)
                    return@onSuccess
                }

                when (queue.status) {
                    "Dilayani" -> {
                        // Tahap akhir: sudah dilayani di loket -> selesaikan antrean
                        _qrConfirmEvent.value = Pair(queue, false)
                    }
                    "Dipanggil" -> {
                        // Mahasiswa baru tiba di loket -> konfirmasi hadir & mulai layani
                        _qrConfirmEvent.value = Pair(queue, true)
                    }
                    "Menunggu" -> {
                        val hasActiveServing = _currentlyServing.value != null
                        val isFirstInLine = _waitingQueues.value?.firstOrNull()?.id == queue.id
                        if (!hasActiveServing && isFirstInLine) {
                            _qrConfirmEvent.value = Pair(queue, true)
                        } else {
                            _toastEvent.value = Pair("QR_NOT_CALLED_YET", queue.nomorAntrean)
                        }
                    }
                    else -> {
                        _toastEvent.value = Pair("QR_ALREADY_DONE", queue.nomorAntrean)
                    }
                }
            }.onFailure { e ->
                val msg = e.message.orEmpty()
                if (msg.contains("QR_NOT_FOUND")) {
                    _toastEvent.value = Pair("QR_INVALID", null)
                } else {
                    _toastEvent.value = Pair("ERROR_GENERAL", e.localizedMessage)
                }
            }
        }
    }

    fun confirmQrAction(queue: Queue, isConfirmingArrival: Boolean) {
        _isLoading.value = true
        if (isConfirmingArrival) {
            queueRepository.confirmArrivalByQr(queue.id) { result ->
                _isLoading.value = false
                result.onSuccess {
                    _toastEvent.value = Pair("QUEUE_SERVING_STARTED", queue.nomorAntrean)
                }.onFailure { e ->
                    val msg = e.message.orEmpty()
                    when {
                        msg.contains("QR_NOT_FOUND") -> _toastEvent.value = Pair("QR_INVALID", null)
                        msg.contains("QR_EXPIRED") -> _toastEvent.value = Pair("QR_EXPIRED", queue.nomorAntrean)
                        msg.contains("QR_ALREADY_DONE") -> _toastEvent.value = Pair("QR_ALREADY_DONE", queue.nomorAntrean)
                        else -> _toastEvent.value = Pair("ERROR_GENERAL", e.localizedMessage)
                    }
                }
            }
        } else {
            queueRepository.verifyAndCompleteQueueByQr(queue.id) { result ->
                _isLoading.value = false
                result.onSuccess { verifiedInfo ->
                    _toastEvent.value = Pair("QR_VERIFIED", verifiedInfo)
                }.onFailure { e ->
                    val msg = e.message.orEmpty()
                    when {
                        msg.contains("QR_NOT_FOUND") -> _toastEvent.value = Pair("QR_INVALID", null)
                        msg.contains("QR_EXPIRED") -> _toastEvent.value = Pair("QR_EXPIRED", queue.nomorAntrean)
                        msg.contains("QR_NOT_CALLED_YET") -> _toastEvent.value = Pair("QR_NOT_CALLED_YET", queue.nomorAntrean)
                        msg.contains("QR_ALREADY_DONE") -> _toastEvent.value = Pair("QR_ALREADY_DONE", queue.nomorAntrean)
                        else -> _toastEvent.value = Pair("ERROR_GENERAL", e.localizedMessage)
                    }
                }
            }
        }
    }

    fun clearQrConfirmEvent() {
        _qrConfirmEvent.value = null
    }

    fun logout() {
        authRepository.logout()
    }

    fun clearToastEvent() {
        _toastEvent.value = null
    }

    override fun onCleared() {
        super.onCleared()
        servicesListener?.remove()
        queuesListener?.remove()
    }
}