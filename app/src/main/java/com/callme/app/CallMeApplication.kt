package com.callme.app

import android.app.Application
import com.callme.app.data.CallMeRepository

class CallMeApplication : Application() {
    lateinit var repository: CallMeRepository
        private set

    override fun onCreate() {
        super.onCreate()
        repository = CallMeRepository(this)
    }
}
