package com.hikaruocean.glucose.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hikaruocean.glucose.ui.theme.GColors
import com.hikaruocean.glucose.ui.theme.GPadding
import com.hikaruocean.glucose.ui.theme.GRadii

/**
 * App 外殼：1:1 對應 web 版 layout.php 的
 * header（🍓 血糖小日記＋膠囊分頁）／.app-shell（max-width 760）／footer。
 *
 * @param tab 0 = 📝 記錄、1 = 📊 本週
 */
@Composable
fun AppShell(
    tab: Int,
    onTabChange: (Int) -> Unit,
    content: @Composable () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        WebBackground()
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = GPadding.Screen),
        ) {
            AppHeader(tab = tab, onTabChange = onTabChange)
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                content()
            }
            AppFooter()
        }
        AppToastHost()
    }
}

// ---------------------------------------------------------------------------
// header（.app-header：brand-emoji 26px ＋ brand-text 21px 900 ＋ .tabs 膠囊）
// ---------------------------------------------------------------------------

private val ActiveTabGradient = Brush.linearGradient(
    colors = listOf(Color(0xFFF78BB8), Color(0xFFE45C98)),
)

@Composable
private fun AppHeader(tab: Int, onTabChange: (Int) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 18.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = "🍓", fontSize = 26.sp, lineHeight = 26.sp)
        Spacer(Modifier.width(8.dp))
        Text(
            text = "血糖小日記",
            color = GColors.Berry,
            fontSize = 21.sp,
            fontWeight = FontWeight.Black,
        )
        Spacer(Modifier.weight(1f))
        Row(
            modifier = Modifier
                .background(GColors.HeaderTabBg, GRadii.Pill)
                .border(1.dp, GColors.HeaderTabBorder, GRadii.Pill)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            HeaderTab(text = "📝 記錄", selected = tab == 0, onClick = { onTabChange(0) })
            HeaderTab(text = "📊 本週", selected = tab == 1, onClick = { onTabChange(1) })
        }
    }
}

@Composable
private fun HeaderTab(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .widthIn(min = 62.dp)
            .background(
                if (selected) ActiveTabGradient else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)),
                GRadii.Pill,
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 13.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (selected) Color.White else GColors.Muted,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
        )
    }
}

// ---------------------------------------------------------------------------
// footer（「🍓 血糖小日記」／「資料只存在這支手機」）
// ---------------------------------------------------------------------------

@Composable
private fun AppFooter() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 18.dp, bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = "🍓 血糖小日記",
            color = GColors.Berry,
            fontSize = 12.sp,
            fontWeight = FontWeight.Black,
        )
        Text(
            text = "資料只存在這支手機",
            color = GColors.Muted,
            fontSize = 11.sp,
        )
    }
}