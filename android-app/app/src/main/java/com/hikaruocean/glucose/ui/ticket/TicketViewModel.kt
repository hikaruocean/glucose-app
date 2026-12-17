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
    val duplicateRecord: Record? = null,
    val busy: Boolean = false,
    val glucoseInput: String = "",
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
        }
    }

    fun setMeal(meal: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { store.setMeal(meal) }
            syncFromStore()
        }
    }

    fun setMealTime(date: String, time: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { store.setMealTime("$date $time:00") }
            syncFromStore()
        }
    }

    fun addPhotos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                for (uri in uris) {
                    if (_state.value.photos.size >= GlucoseStore.MAX_PHOTOS) break
                    store.addPhoto(uri)
                }
            }
            _state.update { it.copy(busy = false) }
            syncFromStore()
        }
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
            val result = withContext(Dispatchers.IO) { store.submit(glucose) }
            when (result) {
                is GlucoseStore.SubmitResult.Success ->
                    _state.update { it.copy(submitted = result.record) }
                is GlucoseStore.SubmitResult.Duplicate ->
                    _state.update { it.copy(duplicateRecord = result.record) }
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
                )
            }
        }
    }

    fun dismissDuplicate() {
        _state.update { it.copy(duplicateRecord = null) }
    }

    /** 週報補登：開一張預選時段＋日期的單。 */
    fun prepareBackfill(meal: String, date: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { store.startBackfill(meal, date) }
            _state.update {
                it.copy(submitted = null, glucoseInput = "", oldTicketDate = null)
            }
            syncFromStore()
        }
    }

    fun startNewTicket() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { store.ensurePending() }
            _state.update { it.copy(submitted = null, glucoseInput = "") }
            syncFromStore()
        }
    }
}