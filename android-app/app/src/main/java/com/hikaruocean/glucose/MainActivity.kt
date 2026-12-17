package com.hikaruocean.glucose

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.hikaruocean.glucose.ui.theme.GlucoseTheme
import com.hikaruocean.glucose.ui.ticket.TicketScreen
import com.hikaruocean.glucose.ui.ticket.TicketViewModel
import com.hikaruocean.glucose.ui.weekly.WeeklyScreen
import com.hikaruocean.glucose.ui.weekly.WeeklyViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = (application as GlucoseApp).store
        setContent {
            GlucoseTheme {
                val ticketViewModel = remember { TicketViewModel(store) }
                val weeklyViewModel = remember { WeeklyViewModel(store) }
                var showWeekly by remember { mutableStateOf(false) }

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

                if (showWeekly) {
                    WeeklyScreen(
                        viewModel = weeklyViewModel,
                        onBack = { showWeekly = false },
                        onBackfill = { meal, date ->
                            ticketViewModel.prepareBackfill(meal, date)
                            showWeekly = false
                        },
                    )
                } else {
                    TicketScreen(
                        viewModel = ticketViewModel,
                        onOpenWeekly = {
                            weeklyViewModel.reload()
                            showWeekly = true
                        },
                    )
                }
            }
        }
    }
}
