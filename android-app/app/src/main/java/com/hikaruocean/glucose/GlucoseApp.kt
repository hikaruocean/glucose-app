package com.hikaruocean.glucose

import android.app.Application
import com.hikaruocean.glucose.data.GlucoseStore
import com.hikaruocean.glucose.reminder.ReminderScheduler

class GlucoseApp : Application() {
    lateinit var store: GlucoseStore
        private set

    override fun onCreate() {
        super.onCreate()
        store = GlucoseStore(this)
        // 啟動時把今天未來會到的餐後提醒重排一次
        ReminderScheduler.rescheduleAll(this, store.load().records)
    }
}
