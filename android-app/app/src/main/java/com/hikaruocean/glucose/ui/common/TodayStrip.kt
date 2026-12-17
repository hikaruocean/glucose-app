package com.hikaruocean.glucose.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.hikaruocean.glucose.data.MealCatalog
import com.hikaruocean.glucose.data.Record
import com.hikaruocean.glucose.ui.theme.GColors
import com.hikaruocean.glucose.ui.theme.GRadii
import java.time.LocalDate

private val WEEKDAYS = listOf("日", "一", "二", "三", "四", "五", "六")

/** "2026-12-17" → "12/17（四）"。對應 web formatDateLabel。 */
internal fun formatDateLabel(date: String): String {
    return try {
        val d = LocalDate.parse(date)
        "${d.monthValue}/${d.dayOfMonth}（${WEEKDAYS[d.dayOfWeek.value % 7]}）"
    } catch (e: Exception) {
        date
    }
}

/**
 * 今天四時段打卡列（對應 web today-strip / today-chips）：
 * 標題「今天 M/d（週X）」＋ 4 格 chips；有紀錄显示血糖值、點一下編輯該筆，沒有顯示 —。
 */
@Composable
fun TodayStrip(
    today: String,
    records: List<Record>,
    onEdit: (Record) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 14.dp)
            .background(GColors.TodayStripBg, GRadii.Strip)
            .border(1.dp, GColors.CardBorder, GRadii.Strip)
            .padding(horizontal = 13.dp, vertical = 12.dp),
    ) {
        Text(
            text = "今天 ${formatDateLabel(today)}",
            color = GColors.Muted,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.06.em,
        )
        Spacer(Modifier.height(7.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            MealCatalog.all.forEach { meal ->
                val record = records.find { it.meal == meal }
                TodayChip(
                    meal = meal,
                    record = record,
                    onClick = { if (record != null) onEdit(record) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun TodayChip(
    meal: String,
    record: Record?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .background(GColors.ChipBg, GRadii.Chip)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 5.dp, vertical = 7.dp),
        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
    ) {
        Text(
            text = MealCatalog.label(meal),
            color = GColors.Muted,
            fontSize = 10.sp,
            maxLines = 1,
        )
        Text(
            text = record?.glucose?.toString() ?: "—",
            color = if (record != null) GColors.PinkDeep else GColors.ChipNum,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 1.dp),
        )
    }
}