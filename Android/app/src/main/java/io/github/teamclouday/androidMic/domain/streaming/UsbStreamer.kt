package io.github.teamclouday.androidMic.domain.streaming

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbAccessory
import android.hardware.usb.UsbManager
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.os.BundleCompat
import io.github.teamclouday.androidMic.domain.audio.AudioPacket
import io.github.teamclouday.androidMic.utils.toBigEndianU32
import java.io.DataInputStream
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull


private const val TAG: String = "USB streamer"

class UsbStreamer(private val ctx: Context, private val scope: CoroutineScope) : Streamer {

    companion object {
        private const val USB_PERMISSION = "io.github.teamclouday.AndroidMic.USB_PERMISSION"
    }

    private var streamJob: Job? = null
    @Volatile private var connected = false
    @Volatile private var listener: ((TransportEvent) -> Unit)? = null
    private val permission = CompletableDeferred<Boolean>()
    private val usbManager = ctx.getSystemService(Context.USB_SERVICE) as UsbManager
    @Volatile private var closed = false
    private var receiverRegistered = false

    private var accessory: UsbAccessory? = null
    private var accessoryPfd: ParcelFileDescriptor? = null
    private var outputStream: FileOutputStream? = null
    private var inputStream: FileInputStream? = null
    private var sequenceIdx = 0

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return

            if (action == UsbManager.ACTION_USB_ACCESSORY_DETACHED) {
                Log.d(TAG, "onReceive: USB accessory detached")

                val acc = BundleCompat.getParcelable(
                    intent.extras!!,
                    UsbManager.EXTRA_ACCESSORY,
                    UsbAccessory::class.java,
                )

                if (acc == accessory) {
                    connected = false
                    listener?.invoke(TransportEvent.Disconnected)
                    shutdown()
                }
            } else if (action == USB_PERMISSION) {
                permission.complete(usbManager.hasPermission(accessory))
            }
        }
    }

    // init everything
    init {
        // Validate before registering: a missing accessory must not leak a receiver.
        val accessoryList = usbManager.accessoryList
        require(!accessoryList.isNullOrEmpty()) { "No USB device detected" }
        accessory = accessoryList[0]

        val filter = IntentFilter(UsbManager.ACTION_USB_ACCESSORY_DETACHED).apply {
            addAction(USB_PERMISSION)
        }
        ContextCompat.registerReceiver(ctx, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        receiverRegistered = true

        Log.d(
            TAG,
            "choose USB accessory: ${accessory?.manufacturer} ${accessory?.model} ${accessory?.version}"
        )

    }

    @Synchronized
    private fun openAccessory() {
        if (closed || accessoryPfd != null) return
        val pfd = usbManager.openAccessory(accessory)
        val fd = pfd?.fileDescriptor

        if (fd == null) {
            Log.e(TAG, "Failed to open USB accessory file descriptor")
            return
        }

        accessoryPfd = pfd
        outputStream = FileOutputStream(fd)
        inputStream = FileInputStream(fd)
    }

    override suspend fun connect(): Boolean {
        if (closed) return false
        if (!usbManager.hasPermission(accessory)) {
            val intent = Intent(USB_PERMISSION).setPackage(ctx.packageName)
            usbManager.requestPermission(accessory,
                PendingIntent.getBroadcast(ctx, 0, intent, PendingIntent.FLAG_IMMUTABLE))
            if (!permission.await()) return false
        }
        openAccessory()
        val outStream = outputStream
        val inStream = inputStream

        if (outStream == null || inStream == null) {
            Log.e(TAG, "connect: streams not initialized")
            return false
        }

        return try {
            val pack = PacketEncoder.connect()
            // Write size header and message
            outStream.write(pack.size.toBigEndianU32())
            outStream.write(pack)
            outStream.flush()

            Log.d(TAG, "connect: sent connect message")

            // Wait for response with timeout using coroutines
            val buff = ByteArray(CHECK_2.length)

            val success = withTimeoutOrNull(1500L) {
                runInterruptible { DataInputStream(inStream).readFully(buff) }
                buff.contentEquals(CHECK_2.toByteArray())
            } ?: false
            Log.d(TAG, "connect: handshake ${if (success) "successful" else "failed"}")
            synchronized(this) {
                connected = success && !closed
                connected
            }
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            Log.e(TAG, "connect: ${e.message}", e)
            false
        }
    }

    override fun disconnect(): Boolean {
        connected = false
        streamJob?.cancel()
        streamJob = null
        Log.d(TAG, "disconnect: complete")
        return true
    }

    @Synchronized
    override fun shutdown() {
        closed = true
        permission.complete(false)
        listener = null
        disconnect()
        if (receiverRegistered) {
            ctx.unregisterReceiver(receiver)
            receiverRegistered = false
        }
        // Each wrapper shares a descriptor; one failed close must not skip the rest.
        listOfNotNull(inputStream, outputStream, accessoryPfd).forEach { resource ->
            runCatching { resource.close() }.onFailure { Log.e(TAG, "shutdown", it) }
        }
        inputStream = null
        outputStream = null
        accessoryPfd = null
    }

    override fun start(audioStream: Flow<AudioPacket>, onEvent: (TransportEvent) -> Unit) {
        streamJob?.cancel()

        listener = onEvent
        if (!connected) return onEvent(TransportEvent.Disconnected)
        streamJob = scope.launch(Dispatchers.IO) {
            try {
                audioStream.collect { data ->
                    val output = outputStream ?: throw java.io.IOException("USB accessory disconnected")
                    output.write(PacketEncoder.ordered(data, sequenceIdx++))
                    output.flush()
                }
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()
                connected = false
                Log.d(TAG, "stream: ${e.message}")
                listener?.invoke(TransportEvent.Disconnected)
            }
        }
    }

    override fun getInfo(): String {
        if (accessory == null) return "No USB device detected"
        return "[USB Accessory Model]:${accessory?.model}\n[Manufacturer]:${accessory?.manufacturer}\n[Version]:${accessory?.version}"
    }

    override fun isAlive(): Boolean {
        return connected
    }

}
