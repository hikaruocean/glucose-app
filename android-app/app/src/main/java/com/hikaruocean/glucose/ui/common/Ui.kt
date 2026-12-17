package com.hikaruocean.glucose.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.hikaruocean.glucose.data.MealCatalog
import com.hikaruocean.glucose.ui.theme.GColors
import com.hikaruocean.glucose.ui.theme.GRadii
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.hypot

// ---------------------------------------------------------------------------
// Toast（對應 web 的 #toast：3200ms、底置中、pill、error 變深粉）
// ---------------------------------------------------------------------------

object AppToast {
    var message by mutableStateOf<String?>(null)
        private set
    var isError by mutableStateOf(false)
        private set

    private var job: Job? = null
    private val scope = CoroutineScope(Dispatchers.Main)

    fun show(text: String, error: Boolean = false) {
        message = text
        isError = error
        job?.cancel()
        job = scope.launch {
            delay(3200)
            if (message == text) message = null
        }
    }
}

/** 挂在 AppShell 內容下方的 toast。 */
@Composable
fun AppToastHost(modifier: Modifier = Modifier) {
    val text = AppToast.message ?: return
    Box(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 24.dp, vertical = 20.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .background(
                    color = if (AppToast.isError) GColors.PinkDeep else GColors.ToastBg,
                    shape = GRadii.Pill,
                )
                .padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }
}

// ---------------------------------------------------------------------------
// 頁面背景（對應 body 的兩層 radial-gradient + cream 底色）
// ---------------------------------------------------------------------------

@Composable
fun WebBackground(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(GColors.Cream)
            .drawPageGradients(),
    )
}

private fun Modifier.drawPageGradients(): Modifier = this.then(
    androidx.compose.ui.draw.drawBehind {
        val w = size.width
        val h = size.height
        // radial-gradient(circle at 12% 4%, rgba(242,123,174,.16), transparent 34%)
        val r1 = hypot(w * 0.88f, h * 0.96f) * 0.55f
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x29F27BAE), Color(0x00F27BAE)),
                center = Offset(w * 0.12f, h * 0.04f),
                radius = r1,
            ),
        )
        // radial-gradient(circle at 88% 0%, rgba(167,139,250,.14), transparent 32%)
        val r2 = hypot(w * 0.12f, h) * 0.55f
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x24A78BFA), Color(0x00A78BFA)),
                center = Offset(w * 0.88f, 0f),
                radius = r2,
            ),
        )
    }
)

// ---------------------------------------------------------------------------
// 卡片（對應 .card）
// ---------------------------------------------------------------------------

@Composable
fun GlucoseCard(
    modifier: Modifier = Modifier,
    paddingDp: Int = 18,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(15.dp, GRadii.Card, spotColor = GColors.Shadow, ambientColor = GColors.Shadow)
            .background(GColors.CardBg, GRadii.Card)
            .border(1.dp, GColors.CardBorder, GRadii.Card)
            .padding(paddingDp.dp),
        content = content,
    )
}

// ---------------------------------------------------------------------------
// 按鈕（對應 .btn-primary / .btn-secondary / .btn-soft / .btn-danger / .text-link）
// ---------------------------------------------------------------------------

private val PrimaryGradient = Brush.linearGradient(
    colors = listOf(Color(0xFFF78BB8), Color(0xFFE45C98)),
)

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val shape = GRadii.Button
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .then(
                if (enabled) {
                    Modifier.shadow(11.dp, shape, spotColor = Color(0x47E45C98), ambientColor = Color(0x47E45C98))
                } else {
                    Modifier
                }
            )
            .alpha(if (enabled) 1f else 0.45f)
            .background(PrimaryGradient, shape)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = 17.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 0.04.em,
        )
    }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    fontSize: Int = 15,
    minHeight: Int = 50,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(minHeight.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .background(GColors.White, GRadii.Button)
            .border(2.dp, Color(0xFFFFD6E8), GRadii.Button)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = GColors.PinkDeep,
            fontSize = fontSize.sp,
            fontWeight = FontWeight.ExtraBold,
        )
    }
}

@Composable
fun SoftButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.45f)
            .background(GColors.PhotoAddBg, GRadii.SoftButton)
            .border(2.dp, GColors.InputBorder, GRadii.SoftButton)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 8.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = GColors.PinkDeep,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
        )
    }
}

@Composable
fun DangerButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .background(GColors.White, GRadii.DangerButton)
            .border(1.dp, Color(0xFFF2B3CC), GRadii.DangerButton)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = GColors.PinkDeep,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
        )
    }
}

/** .text-link：深粉、800、底線。 */
@Composable
fun TextLinkButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = GColors.PinkDeep,
    fontSize: Int = 12,
) {
    Text(
        text = text,
        color = color,
        fontSize = fontSize.sp,
        fontWeight = FontWeight.ExtraBold,
        textDecoration = TextDecoration.Underline,
        modifier = modifier.clickable(onClick = onClick),
    )
}

// ---------------------------------------------------------------------------
// 欄位標題（對應 .field-label）
// ---------------------------------------------------------------------------

@Composable
fun FieldLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = GColors.Muted,
        fontSize = 12.sp,
        fontWeight = FontWeight.Black,
        letterSpacing = 0.06.em,
        modifier = modifier.padding(bottom = 8.dp),
    )
}

// ---------------------------------------------------------------------------
// 時段 2×2 選擇格（對應 .meal-choice / .meal-option）
// ---------------------------------------------------------------------------

@Composable
fun MealGrid(
    selected: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MealCatalog.all.chunked(2).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { meal ->
                    MealOption(
                        meal = meal,
                        isSelected = meal == selected,
                        onClick = { onSelect(meal) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun MealOption(
    meal: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = GRadii.MealOption
    Column(
        modifier = modifier
            .then(
                if (isSelected) {
                    Modifier.shadow(8.dp, shape, spotColor = Color(0x4DE45C98), ambientColor = Color(0x4DE45C98))
                } else {
                    Modifier
                }
            )
            .offset(y = if (isSelected) (-1).dp else 0.dp)
            .background(
                color = if (isSelected) Color.Transparent else GColors.White,
                shape = shape,
            )
            .background(
                brush = if (isSelected) PrimaryGradient else Brush.linearGradient(listOf(GColors.White, GColors.White)),
                shape = shape,
            )
            .border(
                width = if (isSelected) 0.dp else 2.dp,
                color = if (isSelected) Color.Transparent else GColors.InputBorder,
                shape = shape,
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(vertical = 11.dp, horizontal = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(text = MealCatalog.emoji(meal), fontSize = 19.sp, lineHeight = 19.sp)
        Text(
            text = MealCatalog.label(meal),
            color = if (isSelected) Color.White else GColors.Text,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
        )
    }
}

// ---------------------------------------------------------------------------
// 提示文字（對應 .hint / .hint.warn）
// ---------------------------------------------------------------------------

@Composable
fun Hint(text: String, warn: Boolean = false, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = if (warn) GColors.PinkDeep else GColors.Muted,
        fontWeight = if (warn) FontWeight.Bold else FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 18.sp,
        modifier = modifier.padding(top = 8.dp),
    )
}

// ---------------------------------------------------------------------------
// 對話框（對應 .app-dialog）
// ---------------------------------------------------------------------------

@Composable
fun AppDialog(
    title: String,
    body: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    cancelText: String? = "取消",
    confirmEnabled: Boolean = true,
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(GColors.White, GRadii.Card)
                .padding(start = 20.dp, top = 22.dp, end = 20.dp, bottom = 18.dp),
        ) {
            Text(
                text = title,
                color = GColors.Berry,
                fontSize = 18.sp,
                fontWeight = FontWeight.Black,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = body,
                color = GColors.Muted,
                fontSize = 12.sp,
                lineHeight = 21.sp,
            )
            Spacer(Modifier.height(17.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(
                    text = confirmText,
                    onClick = { if (confirmEnabled) onConfirm() },
                    enabled = confirmEnabled,
                    fontSize = 14,
                    minHeight = 46,
                )
                if (cancelText != null) {
                    SecondaryButton(
                        text = cancelText,
                        onClick = onDismiss,
                        fontSize = 14,
                        minHeight = 46,
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 共用格式化工具
// ---------------------------------------------------------------------------

/** 對應 web formatDisplay："M/d HH:mm"。 */
fun formatDisplay(recordTime: String?): String {
    if (recordTime.isNullOrBlank()) return ""
    return try {
        val datePart = recordTime.substringBefore(' ')
        val timePart = recordTime.substringAfter(' ', "")
        val parts = datePart.split("-")
        val month = parts.getOrNull(1)?.toIntOrNull() ?: 0
        val day = parts.getOrNull(2)?.toIntOrNull() ?: 0
        "$month/$day ${timePart.take(5)}"
    } catch (e: Exception) {
        recordTime
    }
}

/** 對應 web formatShortDateTime：同日只顯示 HH:mm，跨日顯示 M/d HH:mm。 */
fun formatShortDateTime(mealTime: String, measureTime: String): String {
    val mealDay = mealTime.substringBefore(' ')
    val measureDay = measureTime.substringBefore(' ')
    return if (mealDay == measureDay) {
        measureTime.substringAfter(' ').take(5)
    } else {
        formatDisplay(measureTime)
    }
}