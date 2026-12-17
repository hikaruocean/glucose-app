package com.hikaruocean.glucose.ui.ticket

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hikaruocean.glucose.data.GlucoseStore
import com.hikaruocean.glucose.data.Photo
import com.hikaruocean.glucose.data.Record
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class TicketUiState(
    val loading: Boolean = true,
    val meal: String? = null,
    val mealTime: String? = null,
    val mealTimeManual: Boolean = false,
    val photos: List<Photo> = emptyList(),
    /** 非 null 時表示這張單是舊日期建立的，要問使用者繼續還是作廢。 */
    val oldTicketDate: String? = null,
    val submitted: Record? = null,
    /** 即時偵測：所选時段＋日期已有紀錄（banner＋停用送出）。 */
    val duplicateRecord: Record? = null,
    /** 送出時才撞到的重複（banner＋toast，最後防線）。 */
    val submitDuplicateRecord: Record? = null,
    /** 今天四時段的紀錄（打卡列用）。 */
    val todayRecords: List<Record> = emptyList(),
    /** 今天是哪一天（yyyy-MM-dd）。 */
    val today: String = "",
    val busy: Boolean = false,
    val glucoseInput: String = "",
    /** 照片匯入中（對應 web uploading：送出鍵顯示「照片上傳中…」）。 */
    val uploading: Boolean = false,
)

class TicketViewModel(private val store: GlucoseStore) : ViewModel() {

    private val _state = MutableStateFlow(TicketUiState())
    val state: StateFlow<TicketUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val pending = withContext(Dispatchers.IO) { store.ensurePending() }
            val today = withContext(Dispatchers.IO) { store.today() }
            val createdDate = pending.createdAt.substring(0, 10)
            _state.update {
                it.copy(
                    loading = false,
                    meal = pending.meal,
                    mealTime = pending.mealTime,
                    mealTimeManual = pending.mealTimeManual,
                    photos = pending.photos,
                    oldTicketDate = if (createdDate != today && createdDate.isNotEmpty()) createdDate else null,
                )
            }
            refreshDerived()
        }
    }

    private fun syncFromStore() {
        viewModelScope.launch {
            val pending = withContext(Dispatchers.IO) { store.load().pending } ?: return@launch
            _state.update {
                it.copy(
                    meal = pending.meal,
                    mealTime = pending.mealTime,
                    mealTimeManual = pending.mealTimeManual,
                    photos = pending.photos,
                )
            }
            refreshDerived()
        }
    }

    /** 重算今天打卡列與即時重複偵測。 */
    private suspend fun refreshDerived() {
        val s = _state.value
        val today = withContext(Dispatchers.IO) { store.today() }
        val todayRecords = withContext(Dispatchers.IO) { store.recordsForDate(today) }
        val mealDate = s.mealTime?.takeIf { it.length >= 10 }?.substring(0, 10) ?: today
        val duplicate = s.meal?.let { meal ->
            withContext(Dispatchers.IO) { store.findDuplicate(meal, mealDate) }
        }
        _state.update {
            it.copy(today = today, todayRecords = todayRecords, duplicateRecord = duplicate)
        }
    }

    /** 編輯／刪除紀錄後呼叫，刷新打卡列與重複偵測。 */
    fun refreshAfterEdit() {
        viewModelScope.launch { refreshDerived() }
    }

    fun setMeal(meal: String) {
        if (_state.value.meal == meal) return // web selectTicketMeal：同時段不重存
        viewModelScope.launch {
            withContext(Dispatchers.IO) { store.setMeal(meal) }
            // web：換時段會清掉送出時撞到的重複（duplicateError = null）
            _state.update { it.copy(submitDuplicateRecord = null) }
            syncFromStore()
        }
    }

    fun setMealTime(date: String, time: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { store.setMealTime("$date $time:00") }
            _state.update { it.copy(submitDuplicateRecord = null) }
            syncFromStore()
        }
    }

    /**
     * 匯入照片，回傳實際新增張數。
     * suspend：呼叫端（TicketScreen）可以 await 結果再決定 toast／刪暫存檔，
     * 且上限以 IO 執行緒內讀到的 pending 為準，不會和 state 競態。
     */
    suspend fun addPhotos(uris: List<Uri>): Int {
        if (uris.isEmpty()) return 0
        _state.update { it.copy(uploading = true) }
        val added = try {
            withContext(Dispatchers.IO) {
                val existing = store.load().pending?.photos?.size ?: 0
                val remaining = (GlucoseStore.MAX_PHOTOS - existing).coerceAtLeast(0)
                var count = 0
                for (uri in uris.take(remaining)) {
                    if (store.addPhoto(uri) != null) count++
                }
                count
            }
        } finally {
            _state.update { it.copy(uploading = false) }
        }
        syncFromStore()
        return added
    }

    fun setGlucoseInput(value: String) {
        _state.update { it.copy(glucoseInput = value) }
    }

    fun removePhoto(id: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { store.removePhoto(id) }
            syncFromStore()
        }
    }

    fun submit(glucose: Int) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true) } // web：送出中禁止再按
            val result = withContext(Dispatchers.IO) { store.submit(glucose) }
            _state.update { it.copy(busy = false) }
            when (result) {
                is GlucoseStore.SubmitResult.Success -> {
                    _state.update { it.copy(submitted = result.record) }
                    refreshDerived() // 成功畫面也要显示今天的打卡列
                }
                is GlucoseStore.SubmitResult.Duplicate ->
                    _state.update { it.copy(submitDuplicateRecord = result.record) }
                GlucoseStore.SubmitResult.NoPending -> Unit
            }
        }
    }

    fun continueOldTicket() {
        _state.update { it.copy(oldTicketDate = null) }
    }

    fun discardOldTicket() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                store.discardPending()
                store.ensurePending()
            }
            _state.update {
                it.copy(
                    oldTicketDate = null,
                    meal = null,
                    mealTime = null,
                    mealTimeManual = false,
                    photos = emptyList(),
                    glucoseInput = "",
                    submitDuplicateRecord = null,
                )
            }
            refreshDerived()
        }
    }

    /** 关闭「送出时撞到重复」的 dialog（即时 banner 不受影响）。 */
    fun dismissDuplicate() {
        _state.update { it.copy(submitDuplicateRecord = null) }
    }

    /** 丟棄這張單：照片一併刪除，重新開始。 */
    fun discardTicket() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                store.discardPending()
                store.ensurePending()
            }
            _state.update {
                it.copy(
                    meal = null,
                    mealTime = null,
                    mealTimeManual = false,
                    photos = emptyList(),
                    glucoseInput = "",
                    duplicateRecord = null,
                    submitDuplicateRecord = null,
                    oldTicketDate = null,
                )
            }
            refreshDerived()
        }
    }

    /** 週報補登：開一張預選時段＋日期的單。 */
    fun prepareBackfill(meal: String, date: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { store.startBackfill(meal, date) }
            _state.update {
                it.copy(
                    submitted = null,
                    glucoseInput = "",
                    oldTicketDate = null,
                    submitDuplicateRecord = null,
                )
            }
            syncFromStore()
        }
    }

    fun startNewTicket() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { store.ensurePending() }
            _state.update {
                it.copy(
                    submitted = null,
                    glucoseInput = "",
                    submitDuplicateRecord = null,
                )
            }
            syncFromStore()
        }
    }
}