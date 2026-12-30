package com.flowmax.flowdive.capture

import android.app.Activity
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Base64
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.flowmax.flowdive.voice.notification
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.flow.MutableStateFlow

/** Screen sharing. Runs only after the user accepts the system dialog. */
class CaptureService : Service() {
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var latest: Bitmap? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        @Suppress("DEPRECATION")
        val data = intent?.getParcelableExtra<Intent>(DATA)
        if (data == null || projection != null) {
            if (data == null) stopSelf()
            return START_NOT_STICKY
        }
        val stop = Intent(this, CaptureService::class.java).setAction("stop")
        ServiceCompat.startForeground(
            this, 2, notification(this, "FLOWDIVE يشاهد الشاشة", stop),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
        )
        val manager = getSystemService(MediaProjectionManager::class.java)
        val active = manager.getMediaProjection(Activity.RESULT_OK, data) ?: run {
            stopSelf()
            return START_NOT_STICKY
        }
        projection = active
        active.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() = stopSelf()
        }, Handler(Looper.getMainLooper()))

        // Half resolution keeps memory low on 4 GB devices.
        val metrics = resources.displayMetrics
        val width = metrics.widthPixels / 2
        val height = metrics.heightPixels / 2
        val images = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        images.setOnImageAvailableListener({ source ->
            val image = source.acquireLatestImage() ?: return@setOnImageAvailableListener
            image.use {
                val plane = it.planes[0]
                val rowWidth = plane.rowStride / plane.pixelStride
                val bitmap = latest?.takeIf { b -> b.width == rowWidth }
                    ?: Bitmap.createBitmap(rowWidth, height, Bitmap.Config.ARGB_8888)
                plane.buffer.rewind()
                bitmap.copyPixelsFromBuffer(plane.buffer)
                latest = bitmap
            }
        }, Handler(Looper.getMainLooper()))
        reader = images
        display = active.createVirtualDisplay(
            "flow", width, height, metrics.densityDpi / 2,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, images.surface, null, null,
        )
        instance = this
        sharing.value = true
        return START_NOT_STICKY
    }

    private fun jpeg(): String? = latest?.let {
        val out = ByteArrayOutputStream()
        it.compress(Bitmap.CompressFormat.JPEG, 70, out)
        Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    override fun onDestroy() {
        instance = null
        sharing.value = false
        display?.release()
        reader?.close()
        projection?.stop()
        projection = null
        latest = null
    }

    companion object {
        private const val DATA = "data"
        private var instance: CaptureService? = null
        val sharing = MutableStateFlow(false)

        /** Main thread only. */
        fun latestFrame(): String? = instance?.jpeg()

        fun start(context: Context, data: Intent) = ContextCompat.startForegroundService(
            context, Intent(context, CaptureService::class.java).putExtra(DATA, data)
        )

        fun stop(context: Context) {
            context.stopService(Intent(context, CaptureService::class.java))
        }
    }
}
