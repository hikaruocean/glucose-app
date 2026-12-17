package com.hikaruocean.glucose.ui.weekly

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hikaruocean.glucose.data.GlucoseStore
import com.hikaruocean.glucose.data.Record
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

class WeeklyViewModel(private val store: GlucoseStore) : ViewModel() {

    companion object {
        private val DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd")
        private val LABEL_FMT = DateTimeFormatter.ofPattern("M/d")
    }

    private val _records = MutableStateFlow<List<Record>>(emptyList())
    val records: StateFlow<List<Record>> = _records.asStateFlow()

    private val _weekStart = MutableStateFlow(mondayOf(LocalDate.now()))
    val weekStart: StateFlow<LocalDate> = _weekStart.asStateFlow()

    private val _selectedDate = MutableStateFlow(LocalDate.now())
    val selectedDate: StateFlow<LocalDate> = _selectedDate.asStateFlow()

    init {
        reload()
    }

    fun mondayOf(date: LocalDate): LocalDate =
        date.with(TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))

    fun reload() {
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) { store.load().records }
            _records.value = list
        }
    }

    fun prevWeek() {
        val next = _weekStart.value.minusWeeks(1)
        _weekStart.value = next
        _selectedDate.value = next
    }

    fun nextWeek() {
        val currentMonday = mondayOf(LocalDate.now())
        if (_weekStart.value >= currentMonday) return // 不能看未來
        val next = _weekStart.value.plusWeeks(1)
        _weekStart.value = next
        _selectedDate.value = if (next == currentMonday) LocalDate.now() else next
    }

    fun goToThisWeek() {
        _weekStart.value = mondayOf(LocalDate.now())
        _selectedDate.value = LocalDate.now()
    }

    fun selectDate(date: LocalDate) {
        if (date > LocalDate.now()) return // 不能選未來
        _selectedDate.value = date
    }

    fun updateRecord(id: String, glucose: Int, mealTime: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { store.updateRecord(id, glucose, mealTime) }
            reload()
        }
    }

    fun deleteRecord(id: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { store.deleteRecord(id) }
            reload()
        }
    }

    fun recordFor(date: LocalDate, meal: String): Record? =
        _records.value.find {
            it.meal == meal && it.mealTime.startsWith(date.format(DATE_FMT))
        }

    fun weekRecords(): List<Record> {
        val start = _weekStart.value
        val end = start.plusDays(6).format(DATE_FMT)
        val startStr = start.format(DATE_FMT)
        return _records.value.filter {
            it.mealTime.length >= 10 && it.mealTime.substring(0, 10) in startStr..end
        }
    }

    fun dateLabel(date: LocalDate): String = date.format(LABEL_FMT)

    fun isToday(date: LocalDate): Boolean = date == LocalDate.now()
}
