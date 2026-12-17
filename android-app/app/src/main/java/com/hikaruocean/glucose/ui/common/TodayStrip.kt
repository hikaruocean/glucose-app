package com.hikaruocean.glucose.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hikaruocean.glucose.data.MealCatalog
import com.hikaruocean.glucose.data.Record
import java.time.LocalDate

private val WEEKDAYS = listOf("日", "一", "二", "三", "四", "五", "六")

/** "2026-12-17" → "12/17（四）"。 */
internal fun formatDateLabel(date: String): String {
    return try {
        val d = LocalDate.parse(date)
        "${d.monthValue}/${d.dayOfMonth}（${WEEKDAYS[d.dayOfWeek.value % 7]}）"
    } catch (e: Exception) {
        date
    }
}

/**
 * 今天四時段打卡列（對應 web 的 today-strip）：
 * 有紀錄显示血糖值、點一下編輯該筆；沒有顯示 —。
 */
@Composable
fun TodayStrip(
    today: String,
    records: List<Record>,
    onEdit: (Record) -> Unit,
) {
    Column {
        Text(
            "今天 ${formatDateLabel(today)}",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MealCatalog.all.forEach { meal ->
                val record = records.find { it.meal == meal }
                val hasRecord = record != null
                Card(
                    onClick = { if (hasRecord) onEdit(record) },
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (hasRecord)
                            MaterialTheme.colorScheme.surface
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    ),
                    modifier = Modifier.weight(1f),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 8.dp),
                    ) {
                        Text(
                            "${MealCatalog.emoji(meal)} ${MealCatalog.label(meal)}",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                        Text(
                            if (hasRecord) "${record.glucose}" else "—",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (hasRecord)
                                MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}