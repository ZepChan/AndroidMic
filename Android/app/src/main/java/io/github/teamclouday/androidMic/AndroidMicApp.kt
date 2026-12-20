package io.github.teamclouday.androidMic

import android.app.Activity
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

    private val bindingOwners = mutableMapOf<Activity, () -> Unit>()
    private var connection: ServiceConnection? = null

    // start and bind to service
    fun bindService(owner: Activity, onBindingChanged: () -> Unit) {
        bindingOwners[owner] = onBindingChanged
        if (connection != null) {
            onBindingChanged()
            return
        }
        val intent = Intent(this, ForegroundService::class.java).apply {
            action = BIND_SERVICE_ACTION
        }
        startService(intent)
        val newConnection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                if (connection !== this) return
                Log.d(TAG, "onServiceConnected")
                Companion.service = service?.let { Messenger(it) }
                isBound = Companion.service != null
                notifyBindingChanged()
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                if (connection !== this) return
                Log.d(TAG, "onServiceDisconnected")
                service = null
                isBound = false
                notifyBindingChanged()
            }

            override fun onBindingDied(name: ComponentName?) {
                if (connection !== this) return
                releaseConnection()
                notifyBindingChanged()
            }

            override fun onNullBinding(name: ComponentName?) {
                onBindingDied(name)
            }
        }
        connection = newConnection
        if (!bindService(intent, newConnection, BIND_AUTO_CREATE)) {
            connection = null
            notifyBindingChanged()
        }
    }

    fun unBindService(owner: Activity) {
        if (bindingOwners.remove(owner) == null) return
        // An older activity can stop after its replacement has already started.
        if (bindingOwners.isEmpty()) {
            releaseConnection()
        } else {
            // The service sends live updates to the most recently registered UI.
            notifyBindingChanged()
        }
    }

    private fun notifyBindingChanged() {
        bindingOwners.values.toList().forEach { it() }
    }

    private fun releaseConnection() {
        val previous = connection
        connection = null
        service = null
        isBound = false
        if (previous != null) unbindService(previous)
    }
}
