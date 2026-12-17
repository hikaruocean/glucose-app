package com.hikaruocean.glucose

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.hikaruocean.glucose.ui.common.AppShell
import com.hikaruocean.glucose.ui.theme.GlucoseTheme
import com.hikaruocean.glucose.ui.ticket.TicketScreen
import com.hikaruocean.glucose.ui.ticket.TicketViewModel
import com.hikaruocean.glucose.ui.weekly.WeeklyScreen
import com.hikaruocean.glucose.ui.weekly.WeeklyViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Android 15（targetSdk 35）強制 edge-to-edge，insets 由 AppShell 處理
        enableEdgeToEdge()
        val store = (application as GlucoseApp).store
        setContent {
            GlucoseTheme {
                val ticketViewModel = remember { TicketViewModel(store) }
                val weeklyViewModel = remember { WeeklyViewModel(store) }
                // 0 = 📝 記錄、1 = 📊 本週（對應 web header 的分頁）
                var tab by remember { mutableStateOf(0) }

                // Android 13+ 第一次使用要求通知权限（餐後提醒用）
                val notificationLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { }
                LaunchedEffect(Unit) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(
                            this@MainActivity, Manifest.permission.POST_NOTIFICATIONS
                        ) != PackageManager.PERMISSION_GRANTED
                    ) {
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }

                AppShell(
                    tab = tab,
                    onTabChange = { newTab ->
                        if (newTab == 1) weeklyViewModel.reload()
                        // 成功畫面點「看本週」再回來時，重新開一張新的 ticket
                        // （對應 web：送出後 pending 已消費，回到記錄頁是新單）
                        if (newTab == 0 && ticketViewModel.state.value.submitted != null) {
                            ticketViewModel.startNewTicket()
                        }
                        tab = newTab
                    },
                ) {
                    if (tab == 0) {
                        TicketScreen(
                            viewModel = ticketViewModel,
                            onOpenWeekly = {
                                weeklyViewModel.reload()
                                tab = 1
                            },
                        )
                    } else {
                        WeeklyScreen(
                            viewModel = weeklyViewModel,
                            onBack = { tab = 0 },
                            onBackfill = { meal, date ->
                                ticketViewModel.prepareBackfill(meal, date)
                                tab = 0
                            },
                        )
                    }
                }
            }
        }
    }
}