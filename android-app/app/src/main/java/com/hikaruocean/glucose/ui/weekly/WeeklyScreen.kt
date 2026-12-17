package com.hikaruocean.glucose.ui.weekly

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.hikaruocean.glucose.GlucoseApp
import com.hikaruocean.glucose.data.GlucoseStore
import com.hikaruocean.glucose.data.MealCatalog
import com.hikaruocean.glucose.data.Record
import com.hikaruocean.glucose.ui.common.PhotoLightbox
import com.hikaruocean.glucose.ui.common.RecordEditorDialog
import com.hikaruocean.glucose.ui.ticket.formatDisplay
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DOW = listOf("一", "二", "三", "四", "五", "六", "日")
private val WEEK_FMT = DateTimeFormatter.ofPattern("M/d")

/** 週報：上／下週切換、選日期、看四時段、補登、編輯、刪除、照片放大、統計。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeeklyScreen(
    viewModel: WeeklyViewModel,
    onBack: () -> Unit,
    onBackfill: (meal: String, date: String) -> Unit,
) {
    val records by viewModel.records.collectAsState()
    val weekStart by viewModel.weekStart.collectAsState()
    val selectedDate by viewModel.selectedDate.collectAsState()
    val context = LocalContext.current
    val store = remember { (context.applicationContext as GlucoseApp).store }

    var editingRecord by remember { mutableStateOf<Record?>(null) }
    var deletingRecord by remember { mutableStateOf<Record?>(null) }
    var lightbox by remember { mutableStateOf<Pair<Record, Int>?>(null) }

    val today = remember { LocalDate.now() }
    val weekEnd = weekStart.plusDays(6)
    val isCurrentWeek = weekStart == viewModel.mondayOf(today)
    val weekRecords = remember(records, weekStart) { viewModel.weekRecords() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("📊 這一週的血糖", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    TextButton(onClick = onBack) { Text("‹ 記錄", fontSize = 16.sp) }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            // ---- 週切換 ----
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = viewModel::prevWeek,
                    shape = RoundedCornerShape(50),
                ) { Text("‹ 上一週") }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "${weekStart.format(WEEK_FMT)} – ${weekEnd.format(WEEK_FMT)}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                    )
                    if (isCurrentWeek) {
                        Text(
                            "本週",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                OutlinedButton(
                    onClick = viewModel::nextWeek,
                    enabled = weekStart < viewModel.mondayOf(today),
                    shape = RoundedCornerShape(50),
                ) { Text("下一週 ›") }
            }
            if (!isCurrentWeek) {
                TextButton(
                    onClick = viewModel::goToThisWeek,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("回到本週") }
            }

            Spacer(Modifier.height(8.dp))

            // ---- 日期列 ----
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(7) { i ->
                    val date = weekStart.plusDays(i.toLong())
                    val isFuture = date > today
                    val isSelected = date == selectedDate
                    val isToday = date == today
                    val count = MealCatalog.all.count { meal ->
                        weekRecords.any {
                            it.meal == meal && it.mealTime.startsWith(date.toString())
                        }
                    }
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                when {
                                    isSelected -> MaterialTheme.colorScheme.primary
                                    isToday -> MaterialTheme.colorScheme.primaryContainer
                                    else -> MaterialTheme.colorScheme.surface
                                }
                            )
                            .clickable(enabled = !isFuture) { viewModel.selectDate(date) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            "週${DOW[date.dayOfWeek.value - 1]}",
                            fontSize = 12.sp,
                            color = if (isSelected || isToday)
                                if (isSelected) Color.White else MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            date.format(WEEK_FMT),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isSelected) Color.White
                            else if (isFuture) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            if (count > 0) "$count 筆" else if (isFuture) "" else "—",
                            fontSize = 11.sp,
                            color = if (isSelected) Color.White.copy(alpha = 0.85f)
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // ---- 所選日期的四時段 ----
            MealCatalog.all.forEach { meal ->
                val record = remember(records, selectedDate, meal) {
                    viewModel.recordFor(selectedDate, meal)
                }
                MealCard(
                    meal = meal,
                    record = record,
                    store = store,
                    canBackfill = selectedDate <= today,
                    onBackfill = { onBackfill(meal, selectedDate.toString()) },
                    onEdit = { record?.let { editingRecord = it } },
                    onDelete = { record?.let { deletingRecord = it } },
                    onPhoto = { record, index -> lightbox = record to index },
                )
                Spacer(Modifier.height(10.dp))
            }

            Spacer(Modifier.height(8.dp))

            // ---- 本週統計 ----
            Text("本週統計", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MealCatalog.all.forEach { meal ->
                    val list = weekRecords.filter { it.meal == meal }
                    StatCard(
                        meal = meal,
                        values = list.map { it.glucose },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    // ---- 編輯（完整編輯器：時段／時間／血糖／照片／刪除） ----
    editingRecord?.let { record ->
        key(record.id) {
            RecordEditorDialog(
                record = record,
                store = store,
                onDismiss = { editingRecord = null },
                onSaved = {
                    viewModel.reload()
                    editingRecord = null
                },
            )
        }
    }

    // ---- 刪除確認 ----
    deletingRecord?.let { record ->
        AlertDialog(
            onDismissRequest = { deletingRecord = null },
            title = { Text("刪除這筆記錄？") },
            text = {
                Text(
                    "${MealCatalog.emoji(record.meal)} ${MealCatalog.label(record.meal)}" +
                        " ${record.glucose} mg/dL（${formatDisplay(record.mealTime)}）\n" +
                        "照片會一併刪除，無法復原。"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteRecord(record.id)
                    deletingRecord = null
                }) { Text("刪除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deletingRecord = null }) { Text("取消") }
            },
        )
    }

    // ---- 照片放大 ----
    lightbox?.let { (record, startIndex) ->
        PhotoLightbox(
            photos = record.photos,
            startIndex = startIndex,
            caption = "${formatDisplay(record.mealTime)} ${MealCatalog.label(record.meal)} · ${record.glucose} mg/dL",
            store = store,
            onDismiss = { lightbox = null },
        )
    }
}

/** 單一時段的格子：有記錄显示內容，空白可補登。 */
@Composable
private fun MealCard(
    meal: String,
    record: Record?,
    store: GlucoseStore,
    canBackfill: Boolean,
    onBackfill: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onPhoto: (Record, Int) -> Unit,
) {
    Card(
        onClick = { if (record != null) onEdit() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (record != null)
                MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 時段標題
            Column(Modifier.width(72.dp)) {
                Text(MealCatalog.emoji(meal), fontSize = 22.sp)
                Text(
                    MealCatalog.label(meal),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (record != null) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "${record.glucose} mg/dL",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    val timeWord = MealCatalog.timeWord(meal)
                    Text(
                        buildString {
                            append("${timeWord} ${shortTime(record.mealTime)}")
                            append(" · 測 ${shortTime(record.measurementTime)}")
                            if (meal != "fasting") {
                                interval(record.mealTime, record.measurementTime)?.let {
                                    append(" · 餐後 $it")
                                }
                            }
                        },
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (record.photos.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            record.photos.forEachIndexed { index, photo ->
                                AsyncImage(
                                    model = store.photoFile(photo.id, full = false),
                                    contentDescription = "餐點照片",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .clickable { onPhoto(record, index) },
                                )
                            }
                        }
                    }
                }
                // 刪除
                TextButton(onClick = onDelete) {
                    Text("🗑", fontSize = 18.sp)
                }
            } else {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (canBackfill) {
                        TextButton(onClick = onBackfill) {
                            Text("＋ 補登", color = MaterialTheme.colorScheme.primary)
                        }
                    } else {
                        Text("—", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/** 統計卡：平均／最高／最低／筆數。 */
@Composable
private fun StatCard(meal: String, values: List<Int>, modifier: Modifier = Modifier) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("${MealCatalog.emoji(meal)}", fontSize = 16.sp)
            if (values.isEmpty()) {
                Text(
                    "尚無",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                val avg = values.average().toInt()
                Text(
                    "$avg",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    "高${values.max()} 低${values.min()}",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "${values.size} 筆",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private val fullFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

private fun shortTime(raw: String): String =
    if (raw.length >= 16) raw.substring(11, 16) else raw

/** "餐後 1小時23分" 的紧凑版。 */
private fun interval(mealTime: String, measurementTime: String): String? {
    return try {
        val a = fullFmt.parse(mealTime)?.time ?: return null
        val b = fullFmt.parse(measurementTime)?.time ?: return null
        val minutes = ((b - a) / 60000).toInt()
        if (minutes < 0) return null
        val h = minutes / 60
        val m = minutes % 60
        if (h > 0) "${h}小時${m}分" else "${m}分"
    } catch (e: Exception) {
        null
    }
}
