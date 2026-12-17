package com.hikaruocean.glucose.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.isSystemInDarkTheme

/**
 * 調色盤 1:1 對應 glucose/style.css 的 :root 變數。
 */
object GColors {
    val Pink = Color(0xFFF27BAE)          // --pink
    val PinkStrong = Color(0xFFE45C98)    // --pink-strong
    val PinkDeep = Color(0xFFC93F7C)      // --pink-deep
    val PinkSoft = Color(0xFFFFE6F1)      // --pink-soft
    val Berry = Color(0xFF7D2349)         // --berry
    val Cream = Color(0xFFFFF8F3)         // --cream（也是全頁背景）
    val Lavender = Color(0xFFA78BFA)      // --lavender
    val LavenderSoft = Color(0xFFEFE8FF)  // --lavender-soft
    val Line = Color(0xFFF8DBE7)          // --line
    val Text = Color(0xFF4A3B44)          // --text
    val Muted = Color(0xFF8F7783)         // --muted
    val Mint = Color(0xFFE9FBF1)          // --mint
    val White = Color(0xFFFFFFFF)         // --white

    /** --shadow: 0 10px 30px rgba(214,106,150,.11) */
    val Shadow = Color(0x1CD66A96)

    // 從 style.css 抓出來的細部顏色
    val CardBorder = Color(0xFFFFE4EE)          // card border
    val CardBg = Color(0xF0FFFFFF)              // card bg rgba(255,255,255,.94)
    val InputBorder = Color(0xFFFFE0EB)         // 各輸入框邊框
    val InputBg = Color(0xFFFFFFFF)
    val GlucosePlaceholder = Color(0xFFE5CBD7)  // input::placeholder
    val TodayStripBg = Color(0xD1FFFFFF)        // rgba(255,255,255,.82)
    val ChipBg = Color(0xFFFFF4F9)              // today-chip / stat-label bg
    val ChipNum = Color(0xFFC6AAB8)             // strong 無紀錄時
    val OldNoteBg = Color(0xFFFFF5E9)           // old-note
    val OldNoteText = Color(0xFF94602D)
    val TimeEditorBg = Color(0xFFFFF9FC)        // time-editor
    val TimeEditorBorder = Color(0xFFF3B6CF)    // time-editor dashed
    val PhotoBg = Color(0xFFFFF0F7)             // photo-item bg
    val PhotoBorder = Color(0xFFFFE1EC)         // photo-item border
    val PhotoDelBorder = Color(0xFFFFCADD)      // photo-del border
    val PhotoAddBorder = Color(0xFFF4B8D1)      // photo-add dashed
    val PhotoAddBg = Color(0xFFFFF8FB)
    val DuplicateBg = Color(0xFFFFF0F6)         // duplicate-hint
    val DuplicateBorder = Color(0xFFFFCFE1)
    val SuccessBox = Color(0xFFFFF7FB)          // success-box
    val WeekDayColBg = Color(0xFFFFF4F9)        // week day-col
    val WeekTodayBg = Color(0xFFFFF9FC)         // week is-today td
    val WeekTodayDayCol = Color(0xFFFFEAF3)     // week is-today day-col
    val StatValue = Color(0xFF7D2349)           // stat-value（berry）
    val ToastBg = Color(0xF04A3B44)             // toast bg rgba(74,59,68,.94)
    val HeaderTabBg = Color(0xE6FFFFFF)         // .tabs bg rgba(255,255,255,.9)
    val HeaderTabBorder = Color(0xFFFFE3EE)     // .tabs border
    val ThumbBorder = Color(0x1A000000)         // rgba(0,0,0,.10)
}

/** 卡片陰影：0 10px 30px rgba(214,106,150,.11) */
object GShadows {
    val Card = androidx.compose.ui.graphics.Shadow(
        color = GColors.Shadow,
        blurRadius = 15.dp,
        offset = androidx.compose.ui.unit.Offset(0.dp, 5.dp),
    )
}

/** 全 app 共用圓角（對應 CSS 的 radius） */
object GRadii {
    val Card = RoundedCornerShape(24.dp)       // .card radius:24
    val Button = RoundedCornerShape(18.dp)     // .btn-primary/.btn-secondary radius:18
    val SoftButton = RoundedCornerShape(14.dp) // .btn-soft radius:14
    val DangerButton = RoundedCornerShape(15.dp) // .btn-danger radius:15
    val MealOption = RoundedCornerShape(17.dp) // .meal-option radius:17
    val Input = RoundedCornerShape(18.dp)      // .glucose-input radius:18
    val InputSmall = RoundedCornerShape(14.dp) // .datetime-row input radius:14
    val Photo = RoundedCornerShape(16.dp)      // .photo-item radius:16
    val Chip = RoundedCornerShape(12.dp)       // .today-chip radius:12
    val Strip = RoundedCornerShape(20.dp)      // .today-strip radius:20
    val Note = RoundedCornerShape(13.dp)       // .old-note radius:13
    val TimeEditor = RoundedCornerShape(16.dp) // .time-editor radius:16
    val Box = RoundedCornerShape(18.dp)        // .summary-box / error radius
    val Pill = RoundedCornerShape(999.dp)      // .tab / badge radius
}

/** 從 style.css 抽出來的層級間距 */
object GPadding {
    val Screen = 14.dp    // .app-shell padding 0 14px
    val Card = 18.dp      // .card padding:18
    val Strip = 13.dp     // .today-strip padding:12px 13px
}

/**
 * 把 css var(--text)/var(--muted) 之類用 MaterialTheme.colorScheme 承接，
 * 方便 Text 直接用 MaterialTheme 的 API 時顏色一致。
 */
data class GlucoseColors(
    val text: Color = GColors.Text,
    val muted: Color = GColors.Muted,
    val berry: Color = GColors.Berry,
)

val LocalGlucoseColors = staticCompositionLocalOf { GlucoseColors() }

private val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
)

@Composable
fun GlucoseTheme(
    darkTheme: Boolean = isSystemInDarkTheme(), // app 永遠用淺色（跟 web 一樣）
    content: @Composable () -> Unit,
) {
    val scheme = androidx.compose.material3.lightColorScheme(
        primary = GColors.Pink,
        onPrimary = GColors.White,
        primaryContainer = GColors.PinkSoft,
        onPrimaryContainer = GColors.Berry,
        secondary = GColors.PinkStrong,
        onSecondary = GColors.White,
        background = GColors.Cream,
        onBackground = GColors.Text,
        surface = GColors.White,
        onSurface = GColors.Text,
        surfaceVariant = GColors.ChipBg,
        onSurfaceVariant = GColors.Muted,
        error = GColors.PinkDeep,
    )

    CompositionLocalProvider(LocalGlucoseColors provides GlucoseColors()) {
        MaterialTheme(
            colorScheme = scheme,
            shapes = AppShapes,
            typography = Typography(),
        ) {
            Surface(
                color = GColors.Cream,
                contentColor = GColors.Text,
            ) {
                content()
            }
        }
    }
}