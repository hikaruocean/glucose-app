package com.hikaruocean.glucose.ui.ticket

import android.graphics.Paint
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.hikaruocean.glucose.GlucoseApp
import com.hikaruocean.glucose.data.GlucoseStore
import com.hikaruocean.glucose.data.MealCatalog
import com.hikaruocean.glucose.data.Photo
import com.hikaruocean.glucose.data.Record
import com.hikaruocean.glucose.ui.common.AppDialog
import com.hikaruocean.glucose.ui.common.AppToast
import com.hikaruocean.glucose.ui.common.FieldLabel
import com.hikaruocean.glucose.ui.common.GlucoseCard
import com.hikaruocean.glucose.ui.common.Hint
import com.hikaruocean.glucose.ui.common.MealGrid
import com.hikaruocean.glucose.ui.common.PhotoLightbox
import com.hikaruocean.glucose.ui.common.PrimaryButton
import com.hikaruocean.glucose.ui.common.RecordEditorDialog
import com.hikaruocean.glucose.ui.common.SecondaryButton
import com.hikaruocean.glucose.ui.common.SoftButton
import com.hikaruocean.glucose.ui.common.TodayStrip
import com.hikaruocean.glucose.ui.common.TextLinkButton
import com.hikaruocean.glucose.ui.common.formatDateLabel
import com.hikaruocean.glucose.ui.common.formatDisplay
import com.hikaruocean.glucose.ui.theme.GColors
import com.hikaruocean.glucose.ui.theme.GRadii
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * 記錄頁：1:1 對應 web 版 renderTicket——
 * 今天打卡列 → ticket 卡（舊單提示／本次記錄＋時間 chip／照片格／時段／血糖值／
 * 無照片提示／重複 banner／完成送出／丟棄 ticket）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TicketScreen(viewModel: TicketViewModel, onOpenWeekly: () -> Unit) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val store = remember { (context.applicationContext as GlucoseApp).store }
    val scope = rememberCoroutineScope()

    var showTimeDialog by remember { mutableStateOf(false) }
    var editingRecord by remember { mutableStateOf<Record?>(null) }
    var lightboxIndex by remember { mutableStateOf<Int?>(null) }
    var confirmPhotoDelete by remember { mutableStateOf<Photo?>(null) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var confirmNoPhotos by remember { mutableStateOf(false) }
    var pendingGlucose by remember { mutableStateOf<Int?>(null) }
    var cameraFile by remember { mutableStateOf<File?>(null) }

    // ---- 系統相機：拍完寫進 inbox，compress 進 store，刪暫存檔 ----
    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val file = cameraFile
        cameraFile = null
        if (!success || file == null) {
            file?.delete()
            return@rememberLauncherForActivityResult
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        scope.launch {
            val added = viewModel.addPhotos(listOf(uri))
            file.delete()
            if (added == 0) {
                AppToast.show("照片儲存失敗，請再試一次", error = true)
            } else {
                AppToast.show("照片已儲存 ♡")
            }
        }
    }

    // ---- 相簿多選（對應 web handlePhotoFiles 的截斷提示） ----
    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(GlucoseStore.MAX_PHOTOS)
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val remaining = GlucoseStore.MAX_PHOTOS - state.photos.size
        if (remaining <= 0) {
            AppToast.show("最多只能存 ${GlucoseStore.MAX_PHOTOS} 張照片", error = true)
            return@rememberLauncherForActivityResult
        }
        val list = uris.take(remaining)
        if (uris.size > remaining) {
            AppToast.show("只能再存 $remaining 張，已忽略其他照片")
        }
        scope.launch {
            val added = viewModel.addPhotos(list)
            if (added == 0) {
                AppToast.show("照片儲存失敗，請再試一次", error = true)
            } else {
                AppToast.show("照片已儲存 ♡")
            }
        }
    }

    fun launchCamera() {
        val file = File(store.inboxDir, "camera-${store.newId()}.jpg")
        cameraFile = file
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        cameraLauncher.launch(uri)
    }

    // ---- 送出流程（對應 web submitTicket 的檢查順序） ----
    val validGlucose = state.glucoseInput.matches(Regex("^\\d{1,4}$")) &&
        (state.glucoseInput.toIntOrNull() ?: 0) >= 1
    // 即時重複或送出時撞到的重複（web ticketDuplicateRecord）
    val dup = state.submitDuplicateRecord ?: state.duplicateRecord

    // 送出時撞到重複：web 跳 error toast（banner 由上面的 dup 顯示）
    LaunchedEffect(state.submitDuplicateRecord) {
        if (state.submitDuplicateRecord != null) {
            AppToast.show("這個時段已經有紀錄了", error = true)
        }
    }

    fun attemptSubmit() {
        if (state.meal == null) {
            AppToast.show("請先選一個時段", error = true)
            return
        }
        val number = state.glucoseInput.toIntOrNull()
        if (!validGlucose || number == null) {
            AppToast.show("請填血糖值", error = true)
            return
        }
        if (number < 20 || number > 600) {
            pendingGlucose = number // 先跳合理範圍確認
            return
        }
        if (state.photos.isEmpty()) {
            confirmNoPhotos = true
            return
        }
        viewModel.submit(number)
    }

    if (state.loading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("載入中…", color = GColors.Muted)
        }
        return
    }

    // ---- 成功畫面（renderTicketSuccess） ----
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

    val timeWord = MealCatalog.timeWord(state.meal)
    val canAdd = state.photos.size < GlucoseStore.MAX_PHOTOS

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
    ) {
        // ---- 今天打卡列 ----
        TodayStrip(
            today = state.today,
            records = state.todayRecords,
            onEdit = { editingRecord = it },
        )

        Spacer(Modifier.height(14.dp))

        // ---- ticket 卡 ----
        GlucoseCard {
            // 舊單提示（old-note）
            state.oldTicketDate?.let { date ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(GColors.OldNoteBg, GRadii.Note)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                ) {
                    Text(
                        text = "這張 ticket 是 ${formatDateLabel(date)} 開始的，送出後會記在那一天。",
                        color = GColors.OldNoteText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 17.sp,
                    )
                }
                Spacer(Modifier.height(13.dp))
            }

            // ticket-head：本次記錄 ＋ 時間 chip（✎）
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "本次記錄",
                    color = GColors.Berry,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.06.em,
                )
                Spacer(Modifier.weight(1f))
                val chipText = state.mealTime?.let {
                    "${MealCatalog.timeWord(state.meal)} ${formatDisplay(it)}"
                } ?: "拍照就會記錄時間"
                Box(
                    modifier = Modifier
                        .background(GColors.ChipBg, GRadii.Pill)
                        .border(1.dp, GColors.InputBorder, GRadii.Pill)
                        .clickable { showTimeDialog = true }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = "$chipText ✎",
                        color = GColors.PinkDeep,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }

            Spacer(Modifier.height(13.dp))

            // ---- 照片格（3 欄） ----
            val slotCount = state.photos.size + if (canAdd) 1 else 0
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                (0 until slotCount).chunked(3).forEach { chunk ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        chunk.forEach { slot ->
                            if (slot < state.photos.size) {
                                val photo = state.photos[slot]
                                PhotoTile(
                                    photo = photo,
                                    store = store,
                                    onOpen = { lightboxIndex = slot },
                                    onDelete = { confirmPhotoDelete = photo },
                                    modifier = Modifier.weight(1f),
                                )
                            } else {
                                PhotoAddTile(
                                    uploading = state.uploading,
                                    onClick = {
                                        if (state.uploading) return@PhotoAddTile
                                        launchCamera()
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        repeat(3 - chunk.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }

            // ---- 拍照／相簿按钮（滿 10 張隱藏） ----
            if (canAdd) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SoftButton(
                        text = "📷 拍照",
                        onClick = { launchCamera() },
                        modifier = Modifier.weight(1f),
                    )
                    SoftButton(
                        text = "🖼 從相簿選",
                        onClick = {
                            galleryLauncher.launch(
                                androidx.activity.result.PickVisualMediaRequest(
                                    ActivityResultContracts.PickVisualMedia.ImageOnly
                                )
                            )
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Hint("${state.photos.size} / ${GlucoseStore.MAX_PHOTOS} 張 · 拍完立刻儲存")

            Spacer(Modifier.height(16.dp))

            // ---- 哪個時段？ ----
            FieldLabel("哪個時段？")
            MealGrid(selected = state.meal, onSelect = viewModel::setMeal)

            Spacer(Modifier.height(16.dp))

            // ---- 血糖值 ----
            FieldLabel("血糖值")
            GlucoseInputField(
                value = state.glucoseInput,
                onChange = viewModel::setGlucoseInput,
            )

            // ---- 無照片提示 ----
            if (state.photos.isEmpty()) {
                Hint("這次沒有照片，時間會用按下送出的時間。", warn = true)
            }

            // ---- 重複偵測 banner（updateTicketUI：即時重複／送出時撞到的重複） ----
            dup?.let { record ->
                val message = if (state.submitDuplicateRecord != null) {
                    // 送出時 server 回的重複訊息（api.php）
                    "這天的${MealCatalog.label(record.meal)}已經有紀錄了，請直接編輯那一筆。"
                } else {
                    val mealDate = state.mealTime?.takeIf { it.length >= 10 }?.substring(0, 10)
                        ?: state.today
                    val dateText = if (mealDate == state.today) "今天" else formatDateLabel(mealDate)
                    "${dateText}的${MealCatalog.label(record.meal)}已經有紀錄（${record.glucose} mg/dL）。"
                }
                Spacer(Modifier.height(12.dp))
                DuplicateBanner(message = message, onEdit = { editingRecord = record })
            }

            Spacer(Modifier.height(16.dp))

            // ---- 完成送出 ----
            val submitText = when {
                state.busy -> "送出中…"
                state.uploading -> "照片上傳中…"
                else -> "完成送出 ♡"
            }
            PrimaryButton(
                text = submitText,
                onClick = { attemptSubmit() },
                enabled = !state.busy && !state.uploading &&
                    state.meal != null && validGlucose && dup == null,
            )

            Spacer(Modifier.height(12.dp))

            // ---- 丟棄這張 ticket ----
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                TextLinkButton(text = "丟棄這張 ticket", onClick = { confirmDiscard = true })
            }
        }

        Spacer(Modifier.height(8.dp))
    }

    // ---- 對話框層 ----

    // 用餐時間（datetime picker；對應 web time-editor）
    if (showTimeDialog) {
        MealTimeDialog(
            initial = state.mealTime,
            onDismiss = { showTimeDialog = false },
            onConfirm = { date, time ->
                showTimeDialog = false
                viewModel.setMealTime(date, time)
                AppToast.show("用餐時間已更新 ♡")
            },
        )
    }

    // 血糖值超出合理範圍（web confirm）
    pendingGlucose?.let { number ->
        val word = if (number < 20) "偏低" else "偏高"
        AppDialog(
            title = "血糖值 $number $word",
            body = "合理範圍 20–600，確定要儲存嗎？",
            confirmText = "確定儲存",
            onConfirm = {
                pendingGlucose = null
                if (state.photos.isEmpty()) {
                    confirmNoPhotos = true
                } else {
                    viewModel.submit(number)
                }
            },
            onDismiss = { pendingGlucose = null },
        )
    }

    // 沒有照片（web confirm）
    if (confirmNoPhotos) {
        val number = pendingGlucose ?: state.glucoseInput.toIntOrNull()
        AppDialog(
            title = "這次沒有照片",
            body = "時間會用現在時間，確定送出嗎？",
            confirmText = "確定送出",
            onConfirm = {
                confirmNoPhotos = false
                if (number != null) viewModel.submit(number)
            },
            onDismiss = { confirmNoPhotos = false },
        )
    }

    // 刪除單張照片（web confirm：時間不會改變）
    confirmPhotoDelete?.let { photo ->
        AppDialog(
            title = "刪除這張照片？",
            body = "時間不會改變。",
            confirmText = "刪除",
            onConfirm = {
                confirmPhotoDelete = null
                viewModel.removePhoto(photo.id)
                AppToast.show("照片已刪除")
            },
            onDismiss = { confirmPhotoDelete = null },
        )
    }

    // 丟棄整張 ticket（web confirm）
    if (confirmDiscard) {
        AppDialog(
            title = "丟棄這張 ticket？",
            body = "已上傳的照片也會一起刪除。",
            confirmText = "確定丟棄",
            onConfirm = {
                confirmDiscard = false
                viewModel.discardTicket()
                AppToast.show("已重新開始，可以記下一餐了")
            },
            onDismiss = { confirmDiscard = false },
        )
    }

    // 舊單確認（web showOldTicketDialog：不可取消，繼續／丟棄重開）
    state.oldTicketDate?.let { date ->
        var discarding by remember(date) { mutableStateOf(false) }
        Dialog(onDismissRequest = { /* 不給關，一定要選 */ }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(GColors.White, GRadii.Card)
                    .padding(start = 20.dp, top = 22.dp, end = 20.dp, bottom = 18.dp),
            ) {
                Text(
                    text = "有一張未完成的紀錄",
                    color = GColors.Berry,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                )
                Spacer(Modifier.height(8.dp))
                val photoText = if (state.photos.isNotEmpty()) {
                    val first = state.mealTime?.let { "，第一張是 ${formatDisplay(it)}" }
                        ?: ""
                    "已經有 ${state.photos.size} 張照片$first。"
                } else {
                    "還沒有照片。"
                }
                Text(
                    text = "這是 ${formatDateLabel(date)} 留下的 ticket。\n$photoText\n要繼續完成，還是丟棄重開一張？",
                    color = GColors.Muted,
                    fontSize = 12.sp,
                    lineHeight = 21.sp,
                )
                Spacer(Modifier.height(17.dp))
                PrimaryButton(
                    text = "繼續這張",
                    onClick = viewModel::continueOldTicket,
                )
                Spacer(Modifier.height(8.dp))
                SecondaryButton(
                    text = if (discarding) "丟棄中…" else "丟棄，重新開始",
                    onClick = {
                        discarding = true
                        viewModel.discardOldTicket()
                        AppToast.show("已開一張新的 ticket")
                    },
                    enabled = !discarding,
                    fontSize = 14,
                    minHeight = 46,
                )
            }
        }
    }

    // ---- 編輯紀錄（打卡列／重複 banner 點進來） ----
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

    // ---- 單子照片放大 ----
    lightboxIndex?.let { index ->
        if (index < state.photos.size) {
            val mealLabel = MealCatalog.label(state.meal)
            PhotoLightbox(
                photos = state.photos,
                startIndex = index,
                caption = if (mealLabel.isNotEmpty()) "${mealLabel}的照片" else "這次用餐的照片",
                store = store,
                onDismiss = { lightboxIndex = null },
            )
        }
    }
}

// ---------------------------------------------------------------------------
// 照片格元件
// ---------------------------------------------------------------------------

/** .photo-item：圓角照片＋右上角 × 刪除。 */
@Composable
private fun PhotoTile(
    photo: Photo,
    store: GlucoseStore,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(GRadii.Photo)
            .background(GColors.PhotoBg)
            .border(1.dp, GColors.PhotoBorder, GRadii.Photo)
            .clickable(onClick = onOpen),
    ) {
        AsyncImage(
            model = store.photoFile(photo.id, full = false),
            contentDescription = "餐點照片",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
                .size(25.dp)
                .background(GColors.White, CircleShape)
                .border(1.dp, GColors.PhotoDelBorder, CircleShape)
                .clickable(onClick = onDelete),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "×",
                color = GColors.PinkDeep,
                fontSize = 14.sp,
                fontWeight = FontWeight.Black,
                lineHeight = 14.sp,
            )
        }
    }
}

/** .photo-add：虛線＋「＋ 加照片」（上傳中顯示「… 上傳中」）。 */
@Composable
private fun PhotoAddTile(
    uploading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .background(GColors.PhotoAddBg, GRadii.Photo)
            .dashedBorder(2.dp, GColors.PhotoAddBorder, GRadii.Photo)
            .clickable(enabled = !uploading, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = if (uploading) "…" else "＋",
                color = GColors.PinkDeep,
                fontSize = 20.sp,
                fontWeight = FontWeight.Black,
                lineHeight = 22.sp,
            )
            Text(
                text = if (uploading) "上傳中" else "加照片",
                color = GColors.PinkDeep,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
            )
        }
    }
}

/** 虛線邊框（.photo-add / .time-editor 用）。 */
private fun Modifier.dashedBorder(
    width: Dp,
    color: Color,
    shape: androidx.compose.ui.graphics.Shape,
): Modifier = this.drawWithCache {
    val radiusPx = when (shape) {
        is RoundedCornerShape -> shape.topStart.toPx()
        else -> 0f
    }
    val paint = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = width.toPx()
        argb = android.graphics.Color.argb(
            (color.alpha * 255).toInt(),
            (color.red * 255).toInt(),
            (color.green * 255).toInt(),
            (color.blue * 255).toInt(),
        )
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
    }
    val inset = width.toPx() / 2f
    onDrawBehind {
        nativeCanvas.drawRoundRect(
            inset,
            inset,
            size.width - inset,
            size.height - inset,
            (radiusPx - inset).coerceAtLeast(0f),
            (radiusPx - inset).coerceAtLeast(0f),
            paint,
        )
    }
}

// ---------------------------------------------------------------------------
// 重複偵測 banner（.duplicate-hint）
// ---------------------------------------------------------------------------

/** 文字＋行內「去編輯那一筆 →」連結（web updateTicketUI 的 duplicate-hint）。 */
@Composable
private fun DuplicateBanner(message: String, onEdit: () -> Unit) {
    val link = "去編輯那一筆 →"
    val annotated = buildAnnotatedString {
        append(message)
        append(" ")
        pushStringAnnotation("edit", "1")
        withStyle(
            SpanStyle(
                color = GColors.PinkDeep,
                fontWeight = FontWeight.ExtraBold,
                textDecoration = TextDecoration.Underline,
            )
        ) {
            append(link)
        }
        pop()
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(GColors.DuplicateBg, RoundedCornerShape(14.dp))
            .border(1.dp, GColors.DuplicateBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 13.dp, vertical = 10.dp),
    ) {
        ClickableText(
            text = annotated,
            style = TextStyle(
                color = GColors.PinkDeep,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 18.sp,
            ),
            onClick = { offset ->
                annotated.getStringAnnotations("edit", offset, offset)
                    .firstOrNull()?.let { onEdit() }
            },
        )
    }
}

// ---------------------------------------------------------------------------
// 血糖值輸入（.glucose-input：大字号置中＋mg/dL）
// ---------------------------------------------------------------------------

@Composable
private fun GlucoseInputField(value: String, onChange: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(GColors.White, GRadii.Input)
            .border(2.dp, GColors.InputBorder, GRadii.Input)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
            if (value.isEmpty()) {
                Text(
                    text = "120",
                    color = GColors.GlucosePlaceholder,
                    fontSize = 33.sp,
                    fontWeight = FontWeight.Black,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = { raw -> onChange(raw.filter { it.isDigit() }.take(4)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                textStyle = TextStyle(
                    fontSize = 33.sp,
                    fontWeight = FontWeight.Black,
                    color = GColors.Berry,
                    textAlign = TextAlign.Center,
                ),
                cursorBrush = SolidColor(GColors.Pink),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = "mg/dL",
            color = GColors.Muted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

// ---------------------------------------------------------------------------
// 成功畫面（renderTicketSuccess）
// ---------------------------------------------------------------------------

/** 成功畫面：打卡列＋🍓 已記錄＋摘要＋看本週／再記一餐。 */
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
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
    ) {
        TodayStrip(
            today = today,
            records = todayRecords,
            onEdit = onEditRecord,
        )

        Spacer(Modifier.height(14.dp))

        GlucoseCard {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(text = "🍓", fontSize = 58.sp, lineHeight = 62.sp)
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "已記錄 ♡",
                    color = GColors.Berry,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Black,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "今天也辛苦了，記得喝水。",
                    color = GColors.Muted,
                    fontSize = 13.sp,
                )
                Spacer(Modifier.height(14.dp))

                // success-summary
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(GColors.SuccessBox, GRadii.Box)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SummaryRow("時段", "${MealCatalog.emoji(record.meal)} ${MealCatalog.label(record.meal)}")
                    SummaryRow("血糖", "${record.glucose} mg/dL")
                    SummaryRow(
                        "${MealCatalog.timeWord(record.meal)}時間",
                        formatDisplay(record.mealTime),
                    )
                    SummaryRow("測量時間", formatDisplay(record.measurementTime))
                    SummaryRow("照片", "${record.photos.size} 張")
                    if (record.photos.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            record.photos.forEachIndexed { index, photo ->
                                AsyncImage(
                                    model = store.photoFile(photo.id, full = false),
                                    contentDescription = "餐點照片",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clip(GRadii.Chip)
                                        .background(GColors.PhotoBg)
                                        .clickable { lightboxIndex = index },
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                // 看本週（primary）先、再記一餐（secondary）後
                PrimaryButton(text = "看本週", onClick = onViewWeekly)
                Spacer(Modifier.height(10.dp))
                SecondaryButton(text = "再記一餐", onClick = onNewTicket)
            }
        }

        Spacer(Modifier.height(8.dp))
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

/** success-summary 的一列：左標籤、右內容。 */
@Composable
private fun SummaryRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = GColors.Muted,
            fontSize = 12.sp,
            modifier = Modifier.width(76.dp),
        )
        Text(
            text = value,
            color = GColors.Text,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.weight(1f),
        )
    }
}

// ---------------------------------------------------------------------------
// 共用小工具
// ---------------------------------------------------------------------------

/**
 * 日期＋時間選擇（原生實作替代 web 的 datetime-local）。
 * RecordEditor 與 TicketScreen 共用，回傳 yyyy-MM-dd 與 HH:mm。
 */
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
            } catch (e: Exception) {
                null
            },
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