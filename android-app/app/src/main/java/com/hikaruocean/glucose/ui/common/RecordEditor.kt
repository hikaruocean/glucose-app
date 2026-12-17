package com.hikaruocean.glucose.ui.common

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.hikaruocean.glucose.data.GlucoseStore
import com.hikaruocean.glucose.data.MealCatalog
import com.hikaruocean.glucose.data.Record
import com.hikaruocean.glucose.ui.ticket.MealTimeDialog
import com.hikaruocean.glucose.ui.ticket.formatDisplay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 編輯一笔已送出的紀錄（對應 web 版 record.php）：
 * 改時段、用餐時間、測量時間、血糖值，加／刪照片，刪除整筆。
 * 血糖 20–600 外要確認、1–9999 外擋下；測量早於用餐要確認；
 * 改到已有紀錄的日期＋時段會顯示衝突訊息。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordEditorDialog(
    record: Record,
    store: GlucoseStore,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var current by remember { mutableStateOf(record) }
    var meal by remember { mutableStateOf(record.meal) }
    var glucoseInput by remember { mutableStateOf(record.glucose.toString()) }
    var mealTime by remember { mutableStateOf(record.mealTime) }
    var measureTime by remember { mutableStateOf(record.measurementTime) }
    var busy by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showMealPicker by remember { mutableStateOf(false) }
    var showMeasurePicker by remember { mutableStateOf(false) }
    var confirmGlucoseWarn by remember { mutableStateOf(false) }
    var confirmMeasureBeforeMeal by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var lightboxIndex by remember { mutableStateOf<Int?>(null) }
    var cameraFile by remember { mutableStateOf<File?>(null) }

    fun reloadCurrent() {
        scope.launch {
            val fresh = withContext(Dispatchers.IO) { store.recordById(current.id) }
            if (fresh != null) current = fresh
        }
    }

    fun addPhotoUri(uri: Uri, thenDelete: File? = null) {
        busy = true
        scope.launch {
            withContext(Dispatchers.IO) { store.addRecordPhoto(current.id, uri) }
            busy = false
            thenDelete?.delete()
            reloadCurrent()
        }
    }

    fun removePhoto(id: String) {
        busy = true
        scope.launch {
            withContext(Dispatchers.IO) { store.removeRecordPhoto(current.id, id) }
            busy = false
            reloadCurrent()
        }
    }

    fun proceedSave() {
        val glucose = glucoseInput.toIntOrNull() ?: return
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                store.updateRecord(current.id, glucose, meal, mealTime, measureTime)
            }
            busy = false
            when (result) {
                is GlucoseStore.UpdateResult.Updated -> onSaved()
                is GlucoseStore.UpdateResult.Duplicate ->
                    errorMsg = "這天的${MealCatalog.label(result.record.meal)}已經有紀錄了。"
                GlucoseStore.UpdateResult.NotFound -> {
                    errorMsg = "這筆紀錄已經不存在了。"
                    onSaved()
                }
            }
        }
    }

    fun doSave() {
        errorMsg = null
        val glucose = glucoseInput.toIntOrNull()
        if (glucose == null || glucose < 1 || glucose > 9999) {
            errorMsg = "血糖值要在 1～9999 之間。"
            return
        }
        if (glucose < 20 || glucose > 600) {
            confirmGlucoseWarn = true
            return
        }
        // 同格式字串可直接比大小
        if (measureTime < mealTime) {
            confirmMeasureBeforeMeal = true
            return
        }
        proceedSave()
    }

    fun doDelete() {
        busy = true
        scope.launch {
            withContext(Dispatchers.IO) { store.deleteRecord(current.id) }
            busy = false
            onSaved()
        }
    }

    // 系統相機
    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val file = cameraFile
        if (success && file != null) {
            val uri = FileProvider.getUriForFile(
                context, "${context.packageName}.fileprovider", file
            )
            addPhotoUri(uri, thenDelete = file)
        }
        cameraFile = null
    }
    // 相簿多選
    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(GlucoseStore.MAX_PHOTOS)
    ) { uris ->
        if (uris.isNotEmpty()) {
            busy = true
            scope.launch {
                withContext(Dispatchers.IO) {
                    for (uri in uris) {
                        if (current.photos.size >= GlucoseStore.MAX_PHOTOS) break
                        store.addRecordPhoto(current.id, uri)
                    }
                }
                busy = false
                reloadCurrent()
            }
        }
    }

    val photos = current.photos

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("編輯紀錄", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                // ---- 時段 ----
                Text("時段", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Spacer(Modifier.height(6.dp))
                MealCatalog.all.chunked(2).forEach { rowMeals ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowMeals.forEach { option ->
                            FilterChip(
                                selected = meal == option,
                                onClick = { meal = option },
                                label = {
                                    Text("${MealCatalog.emoji(option)} ${MealCatalog.label(option)}")
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                ),
                                shape = RoundedCornerShape(50),
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }

                Spacer(Modifier.height(6.dp))

                // ---- 血糖 ----
                Text("血糖值（mg/dL）", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = glucoseInput,
                    onValueChange = { input ->
                        if (input.length <= 4 && input.all { it.isDigit() }) {
                            glucoseInput = input
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                )

                Spacer(Modifier.height(12.dp))

                // ---- 用餐／起床時間 ----
                OutlinedButton(
                    onClick = { showMealPicker = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(
                        "🕐 ${MealCatalog.timeWord(meal)}時間 ${formatDisplay(mealTime)}",
                        fontSize = 14.sp,
                    )
                }
                Spacer(Modifier.height(8.dp))

                // ---- 測量時間 ----
                OutlinedButton(
                    onClick = { showMeasurePicker = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("🕐 測量時間 ${formatDisplay(measureTime)}", fontSize = 14.sp)
                }

                Spacer(Modifier.height(16.dp))

                // ---- 照片 ----
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "餐點照片 ${photos.size}/${GlucoseStore.MAX_PHOTOS}",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                    )
                }
                Spacer(Modifier.height(6.dp))
                if (photos.isEmpty()) {
                    Text(
                        "還沒有照片。",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(photos.size) { index ->
                            val photo = photos[index]
                            Box {
                                AsyncImage(
                                    model = store.photoFile(photo.id, full = false),
                                    contentDescription = "餐點照片",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .clickable { lightboxIndex = index },
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(3.dp)
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.55f))
                                        .clickable { removePhoto(photo.id) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("✕", color = Color.White, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
                if (photos.size < GlucoseStore.MAX_PHOTOS) {
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val file = File(store.inboxDir, "camera-${store.newId()}.jpg")
                                cameraFile = file
                                val uri = FileProvider.getUriForFile(
                                    context, "${context.packageName}.fileprovider", file
                                )
                                cameraLauncher.launch(uri)
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                        ) { Text("📷 拍照", fontSize = 13.sp) }
                        OutlinedButton(
                            onClick = {
                                galleryLauncher.launch(
                                    PickVisualMediaRequest(
                                        ActivityResultContracts.PickVisualMedia.ImageOnly
                                    )
                                )
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                        ) { Text("🖼️ 從相簿選", fontSize = 13.sp) }
                    }
                }

                // ---- 錯誤訊息 ----
                errorMsg?.let { message ->
                    Spacer(Modifier.height(10.dp))
                    Text(
                        message,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 13.sp,
                    )
                }

                Spacer(Modifier.height(12.dp))

                // ---- 刪除整筆 ----
                TextButton(
                    onClick = { confirmDelete = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("刪除這筆紀錄", color = MaterialTheme.colorScheme.error, fontSize = 14.sp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = ::doSave, enabled = !busy) {
                Text(if (busy) "儲存中…" else "儲存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("取消") }
        },
    )

    // ---- 用餐時間選擇 ----
    if (showMealPicker) {
        MealTimeDialog(
            initial = mealTime,
            onDismiss = { showMealPicker = false },
            onConfirm = { date, time ->
                mealTime = "$date $time:00"
                showMealPicker = false
            },
        )
    }

    // ---- 測量時間選擇 ----
    if (showMeasurePicker) {
        MealTimeDialog(
            initial = measureTime,
            onDismiss = { showMeasurePicker = false },
            onConfirm = { date, time ->
                measureTime = "$date $time:00"
                showMeasurePicker = false
            },
        )
    }

    // ---- 血糖超出合理範圍確認 ----
    if (confirmGlucoseWarn) {
        val glucose = glucoseInput.toIntOrNull() ?: 0
        AlertDialog(
            onDismissRequest = { confirmGlucoseWarn = false },
            title = { Text("血糖值超出合理範圍") },
            text = {
                Text("你填的是 $glucose mg/dL，一般合理範圍是 20–600。\n確定要照原值儲存嗎？")
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmGlucoseWarn = false
                    proceedSave()
                }) { Text("仍然儲存") }
            },
            dismissButton = {
                TextButton(onClick = { confirmGlucoseWarn = false }) { Text("回去修改") }
            },
        )
    }

    // ---- 測量時間早於用餐時間確認 ----
    if (confirmMeasureBeforeMeal) {
        AlertDialog(
            onDismissRequest = { confirmMeasureBeforeMeal = false },
            title = { Text("測量時間比較早") },
            text = {
                Text("測量時間早於${MealCatalog.timeWord(meal)}時間，確定要儲存嗎？")
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmMeasureBeforeMeal = false
                    proceedSave()
                }) { Text("仍然儲存") }
            },
            dismissButton = {
                TextButton(onClick = { confirmMeasureBeforeMeal = false }) { Text("回去修改") }
            },
        )
    }

    // ---- 刪除確認 ----
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("刪除這筆紀錄？") },
            text = { Text("這餐的所有照片也會一起刪除，無法復原。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    doDelete()
                }) { Text("刪除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("取消") }
            },
        )
    }

    // ---- 照片放大 ----
    lightboxIndex?.let { index ->
        if (index < photos.size) {
            PhotoLightbox(
                photos = photos,
                startIndex = index,
                caption = "${formatDisplay(mealTime)} ${MealCatalog.label(meal)} · ${current.glucose} mg/dL",
                store = store,
                onDismiss = { lightboxIndex = null },
            )
        }
    }
}