package io.github.teamclouday.androidMic

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import android.os.Messenger
import android.util.Log
import io.github.teamclouday.androidMic.domain.service.BIND_SERVICE_ACTION
import io.github.teamclouday.androidMic.domain.service.ForegroundService
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch


private const val TAG = "AndroidMicApp"

class AndroidMicApp : Application() {


    companion object {
        lateinit var appModule: AppModule
        var service: Messenger? = null
        var isBound = false
    }

    private val scope = MainScope()
    override fun onCreate() {
        super.onCreate()

        appModule = AppModuleImpl(this)

        scope.launch {
            appModule.appPreferences.preload()
        }
    }

    private var bindingRegistered = false
    private var onConnected: (() -> Unit)? = null

    private val mConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            Log.d(TAG, "onServiceConnected")
            Companion.service = Messenger(service)
            isBound = true
            onConnected?.invoke()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            Log.d(TAG, "onServiceDisconnected")
            service = null
            isBound = false
        }
    }

    // start and bind to service
    fun bindService(onConnected: () -> Unit) {
        this.onConnected = onConnected
        if (bindingRegistered) {
            if (isBound) onConnected()
            return
        }
        val intent = Intent(this, ForegroundService::class.java).apply {
            action = BIND_SERVICE_ACTION
        }
        startService(intent)
        bindingRegistered = bindService(intent, mConnection, BIND_AUTO_CREATE)
    }

    fun unBindService() {
        onConnected = null
        if (bindingRegistered) unbindService(mConnection)
        bindingRegistered = false
        service = null
        isBound = false
    }
}
