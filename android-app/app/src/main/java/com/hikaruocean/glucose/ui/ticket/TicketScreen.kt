package com.hikaruocean.glucose.ui.ticket

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.hikaruocean.glucose.data.GlucoseStore
import com.hikaruocean.glucose.data.MealCatalog
import com.hikaruocean.glucose.data.Record
import com.hikaruocean.glucose.ui.common.PhotoLightbox
import com.hikaruocean.glucose.ui.common.RecordEditorDialog
import com.hikaruocean.glucose.ui.common.TodayStrip
import com.hikaruocean.glucose.ui.common.formatDateLabel
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

/** 記錄頁：選時段 → 拍照片 → 填血糖 → 送出。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TicketScreen(viewModel: TicketViewModel, onOpenWeekly: () -> Unit) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val store = remember { (context.applicationContext as com.hikaruocean.glucose.GlucoseApp).store }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showTimeDialog by remember { mutableStateOf(false) }
    var showGlucoseWarning by remember { mutableStateOf(false) }
    var showNoPhotoConfirm by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var editingRecord by remember { mutableStateOf<Record?>(null) }
    var lightboxIndex by remember { mutableStateOf<Int?>(null) }

    // 系統相機：拍完寫進 inbox，再 compress 進 store
    var cameraFile by remember { mutableStateOf<File?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val file = cameraFile
        if (success && file != null) {
            val uri = FileProvider.getUriForFile(
                context, "${context.packageName}.fileprovider", file
            )
            viewModel.addPhotos(listOf(uri))
            file.delete()
        }
        cameraFile = null
    }

    // 相簿多選
    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(GlucoseStore.MAX_PHOTOS)
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.addPhotos(uris)
    }

    if (state.loading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("載入中…", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }

    // ---- 編輯紀錄（打卡列／重複 banner 點進來；成功畫面共用） ----
    editingRecord?.let { record ->
        key(record.id) {
            RecordEditorDialog(
                record = record,
                store = store,
                onDismiss = { editingRecord = null },
                onSaved = {
                    editingRecord = null
                    viewModel.refreshAfterEdit()
                },
            )
        }
    }

    // 成功畫面
    state.submitted?.let { record ->
        SuccessScreen(
            record = record,
            today = state.today,
            todayRecords = state.todayRecords,
            store = store,
            onEditRecord = { editingRecord = it },
            onViewWeekly = onOpenWeekly,
            onNewTicket = viewModel::startNewTicket,
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("🍓 血糖小日記", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            // ---- 今天打卡列 ----
            TodayStrip(
                today = state.today,
                records = state.todayRecords,
                onEdit = { editingRecord = it },
            )

            Spacer(Modifier.height(20.dp))

            // ---- 時段選擇 ----
            Text("現在是哪一餐？", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MealCatalog.all.forEach { meal ->
                    val selected = state.meal == meal
                    FilterChip(
                        selected = selected,
                        onClick = { viewModel.setMeal(meal) },
                        label = {
                            Text("${MealCatalog.emoji(meal)} ${MealCatalog.label(meal)}")
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        ),
                        shape = RoundedCornerShape(50),
                    )
                }
            }

            // ---- 即時重複偵測 banner ----
            state.duplicateRecord?.let { dup ->
                val mealDate = state.mealTime?.takeIf { it.length >= 10 }?.substring(0, 10)
                    ?: state.today
                val dateText = if (mealDate == state.today) "今天" else formatDateLabel(mealDate)
                Spacer(Modifier.height(12.dp))
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${dateText}的${MealCatalog.label(dup.meal)}已經有紀錄（${dup.glucose} mg/dL）。",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { editingRecord = dup }) {
                            Text(
                                "去編輯那一筆 →",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            // ---- 用餐／起床時間 ----
            val timeWord = MealCatalog.timeWord(state.meal)
            Card(
                onClick = { showTimeDialog = true },
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("${timeWord}時間", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = state.mealTime?.let { formatDisplay(it) }
                                ?: "拍第一張照片時自動記錄",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (state.mealTime == null)
                                MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Text("✏️", fontSize = 18.sp)
                }
            }

            Spacer(Modifier.height(20.dp))

            // ---- 血糖 ----
            Text("血糖值（mg/dL）", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = state.glucoseInput,
                onValueChange = { input ->
                    if (input.length <= 4 && input.all { it.isDigit() }) {
                        viewModel.setGlucoseInput(input)
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                placeholder = { Text("例如 105") },
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 24.sp),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
            )

            Spacer(Modifier.height(20.dp))

            // ---- 照片 ----
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("餐點照片", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Spacer(Modifier.width(8.dp))
                Text(
                    "${state.photos.size}/${GlucoseStore.MAX_PHOTOS}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(state.photos.size) { index ->
                    val photo = state.photos[index]
                    Box {
                        AsyncImage(
                            model = store.photoFile(photo.id, full = false),
                            contentDescription = "餐點照片",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(88.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { lightboxIndex = index },
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.55f))
                                .clickable { viewModel.removePhoto(photo.id) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("✕", color = Color.White, fontSize = 12.sp)
                        }
                    }
                }
                if (state.photos.size < GlucoseStore.MAX_PHOTOS) {
                    item {
                        Column(
                            modifier = Modifier.size(88.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val file = File(store.inboxDir, "camera-${store.newId()}.jpg")
                                    cameraFile = file
                                    val uri = FileProvider.getUriForFile(
                                        context, "${context.packageName}.fileprovider", file
                                    )
                                    cameraLauncher.launch(uri)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                                shape = RoundedCornerShape(12.dp),
                            ) { Text("📷", fontSize = 18.sp) }
                            OutlinedButton(
                                onClick = {
                                    galleryLauncher.launch(
                                        PickVisualMediaRequest(
                                            ActivityResultContracts.PickVisualMedia.ImageOnly
                                        )
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                                shape = RoundedCornerShape(12.dp),
                            ) { Text("🖼️", fontSize = 18.sp) }
                        }
                    }
                }
            }

            Spacer(Modifier.height(28.dp))

            // ---- 送出 ----
            val glucoseNum = state.glucoseInput.toIntOrNull()
            val glucoseValid = glucoseNum != null && glucoseNum in 1..9999
            Button(
                onClick = {
                    val g = glucoseNum ?: return@Button
                    when {
                        g < 20 || g > 600 -> showGlucoseWarning = true
                        state.photos.isEmpty() && state.mealTime == null ->
                            showNoPhotoConfirm = true
                        else -> viewModel.submit(g)
                    }
                },
                enabled = state.meal != null && glucoseValid &&
                    state.duplicateRecord == null && !state.busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                ),
            ) {
                Text(
                    if (state.busy) "處理中…" else "記下這餐 ♡",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            when {
                state.meal == null -> Text(
                    "先選一個時段",
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                !glucoseValid -> Text(
                    "請填血糖值（1～9999）",
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // ---- 丟棄這張單 ----
            TextButton(
                onClick = { confirmDiscard = true },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    "丟棄這張單",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(32.dp))
        }
    }

    // ---- 時間編輯 dialog ----
    if (showTimeDialog) {
        MealTimeDialog(
            initial = state.mealTime,
            onDismiss = { showTimeDialog = false },
            onConfirm = { date, time ->
                viewModel.setMealTime(date, time)
                showTimeDialog = false
            },
        )
    }

    // ---- 血糖超出合理範圍確認 ----
    if (showGlucoseWarning) {
        val glucose = state.glucoseInput.toIntOrNull() ?: 0
        AlertDialog(
            onDismissRequest = { showGlucoseWarning = false },
            title = { Text("血糖值超出合理範圍") },
            text = {
                Text("你填的是 $glucose mg/dL，一般合理範圍是 20–600。\n確定要照原值記錄嗎？")
            },
            confirmButton = {
                TextButton(onClick = {
                    showGlucoseWarning = false
                    viewModel.submit(glucose)
                }) { Text("仍然記錄") }
            },
            dismissButton = {
                TextButton(onClick = { showGlucoseWarning = false }) { Text("回去修改") }
            },
        )
    }

    // ---- 沒有照片確認（時間會用現在時間） ----
    if (showNoPhotoConfirm) {
        val glucose = state.glucoseInput.toIntOrNull() ?: 0
        AlertDialog(
            onDismissRequest = { showNoPhotoConfirm = false },
            title = { Text("確定送出嗎？") },
            text = { Text("這次沒有照片，時間會用現在時間，確定送出嗎？") },
            confirmButton = {
                TextButton(onClick = {
                    showNoPhotoConfirm = false
                    viewModel.submit(glucose)
                }) { Text("確定送出") }
            },
            dismissButton = {
                TextButton(onClick = { showNoPhotoConfirm = false }) { Text("回去加照片") }
            },
        )
    }

    // ---- 丟棄確認 ----
    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("丟棄這張單？") },
            text = { Text("已填的內容和照片都會一起刪除，無法復原。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    viewModel.discardTicket()
                    scope.launch {
                        snackbarHostState.showSnackbar("已重新開始，可以記下一餐了")
                    }
                }) { Text("丟棄") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) { Text("取消") }
            },
        )
    }

    // ---- 舊單確認 ----
    state.oldTicketDate?.let { date ->
        AlertDialog(
            onDismissRequest = { /* 不給關，一定要選 */ },
            title = { Text("有一張未完成的紀錄") },
            text = {
                Text(
                    "這是 ${formatDateLabel(date)} 留下的單子，還沒送出。\n" +
                        if (state.photos.isNotEmpty())
                            "已經有 ${state.photos.size} 張照片。要繼續填，還是丟棄重開一張？"
                        else "要繼續填，還是丟棄重開一張？"
                )
            },
            confirmButton = {
                TextButton(onClick = viewModel::continueOldTicket) { Text("繼續填") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::discardOldTicket) { Text("丟棄，重新開始") }
            },
        )
    }

    // ---- 送出時才撞到的重複（最後防線） ----
    state.submitDuplicateRecord?.let { record ->
        AlertDialog(
            onDismissRequest = viewModel::dismissDuplicate,
            title = { Text("這個時段今天已經記過了") },
            text = {
                Text(
                    "${MealCatalog.emoji(record.meal)} ${MealCatalog.label(record.meal)}" +
                        "（${formatDisplay(record.mealTime)}）已有記錄：${record.glucose} mg/dL。\n" +
                        "同一天同一時段只能有一筆，要修正請到週報編輯。"
                )
            },
            confirmButton = {
                TextButton(onClick = viewModel::dismissDuplicate) { Text("知道了") }
            },
        )
    }

    // ---- 單子照片放大 ----
    lightboxIndex?.let { index ->
        if (index < state.photos.size) {
            PhotoLightbox(
                photos = state.photos,
                startIndex = index,
                caption = "餐點照片",
                store = store,
                onDismiss = { lightboxIndex = null },
            )
        }
    }
}

/** 成功畫面：打卡列＋摘要＋看本週／再記一餐。 */
@Composable
private fun SuccessScreen(
    record: Record,
    today: String,
    todayRecords: List<Record>,
    store: GlucoseStore,
    onEditRecord: (Record) -> Unit,
    onViewWeekly: () -> Unit,
    onNewTicket: () -> Unit,
) {
    var lightboxIndex by remember { mutableStateOf<Int?>(null) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TodayStrip(
            today = today,
            records = todayRecords,
            onEdit = onEditRecord,
        )
        Spacer(Modifier.height(28.dp))
        Text("🎉", fontSize = 56.sp)
        Spacer(Modifier.height(12.dp))
        Text("記錄完成！", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(
            "今天也辛苦了，記得喝水。",
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    "${record.glucose} mg/dL",
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(12.dp))
                SummaryRow("時段", "${MealCatalog.emoji(record.meal)} ${MealCatalog.label(record.meal)}")
                SummaryRow("${MealCatalog.timeWord(record.meal)}時間", formatDisplay(record.mealTime))
                SummaryRow("測量時間", formatDisplay(record.measurementTime))
                SummaryRow("照片", "${record.photos.size} 張")
                if (record.photos.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(record.photos.size) { index ->
                            AsyncImage(
                                model = store.photoFile(record.photos[index].id, full = false),
                                contentDescription = "餐點照片",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable { lightboxIndex = index },
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(28.dp))
        Button(
            onClick = onViewWeekly,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(26.dp),
        ) { Text("看本週 📊", fontSize = 16.sp) }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onNewTicket,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(26.dp),
        ) { Text("再記一餐 ✏️", fontSize = 16.sp) }
    }

    lightboxIndex?.let { index ->
        if (index < record.photos.size) {
            PhotoLightbox(
                photos = record.photos,
                startIndex = index,
                caption = "${formatDisplay(record.mealTime)} ${MealCatalog.label(record.meal)} · ${record.glucose} mg/dL",
                store = store,
                onDismiss = { lightboxIndex = null },
            )
        }
    }
}

/** 成功畫面的摘要列：左標籤、右內容。 */
@Composable
private fun SummaryRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
    ) {
        Text(
            label,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(80.dp),
        )
        Text(
            value,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
    }
}

/** 日期＋時間选择，回傳 yyyy-MM-dd 與 HH:mm。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MealTimeDialog(
    initial: String?,
    onDismiss: () -> Unit,
    onConfirm: (date: String, time: String) -> Unit,
) {
    val parse = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US) }
    val now = remember { parse.format(java.util.Date()) }
    var pickedDate by remember {
        mutableStateOf(
            initial?.takeIf { it.length >= 10 }?.substring(0, 10) ?: now.substring(0, 10)
        )
    }
    var pickedTime by remember {
        mutableStateOf(initial?.drop(11)?.take(5) ?: now.drop(11).take(5))
    }
    var showDatePicker by remember { mutableStateOf(false) }

    val dateFmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = try {
                dateFmt.parse(pickedDate)?.time
            } catch (e: Exception) { null },
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        pickedDate = dateFmt.format(java.util.Date(millis))
                    }
                    showDatePicker = false
                }) { Text("確定") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("取消") }
            },
        ) { DatePicker(state = pickerState) }
        return
    }

    val timeParts = pickedTime.split(":")
    val timeState = rememberTimePickerState(
        initialHour = timeParts.getOrNull(0)?.toIntOrNull() ?: 12,
        initialMinute = timeParts.getOrNull(1)?.toIntOrNull() ?: 0,
        is24Hour = true,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("設置時間") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                OutlinedButton(onClick = { showDatePicker = true }) {
                    Text("📅 $pickedDate")
                }
                Spacer(Modifier.height(12.dp))
                TimePicker(state = timeState)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val h = timeState.hour.toString().padStart(2, '0')
                val m = timeState.minute.toString().padStart(2, '0')
                onConfirm(pickedDate, "$h:$m")
            }) { Text("確定") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

/** "2026-12-17 08:30:00" → "12/17 08:30"。 */
internal fun formatDisplay(raw: String): String {
    return try {
        val parts = raw.split(" ")
        val d = parts[0].split("-")
        val t = parts.getOrNull(1)?.split(":") ?: return raw
        "${d[1]}/${d[2]} ${t[0]}:${t.getOrNull(1) ?: "00"}"
    } catch (e: Exception) {
        raw
    }
}