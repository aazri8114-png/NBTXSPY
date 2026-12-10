package com.nbtxspy

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

class LocationMonitorService : Service() {
    private val fused by lazy { LocationServices.getFusedLocationProviderClient(this) }
    private val db by lazy { FirebaseFirestore.getInstance() }
    private var callback: LocationCallback? = null

    companion object {
        private const val CHANNEL_ID = "nbtxspy_location"
        private const val NOTIFICATION_ID = 1001
        private const val ACTION_STOP = "com.nbtxspy.STOP_MONITORING"
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        startForeground(NOTIFICATION_ID, buildNotification())

        val fine = ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (!fine && !coarse) {
            stopSelf()
            return START_NOT_STICKY
        }

        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        db.collection("devices").document(uid).update(
            "monitoring", true,
            "monitoringStartedAt", FieldValue.serverTimestamp()
        )

        val request = LocationRequest.Builder(
            Priority.PRIORITY_BALANCED_POWER_ACCURACY, 15 * 60 * 1000L
        ).setMinUpdateIntervalMillis(5 * 60 * 1000L).build()

        callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val location = result.lastLocation ?: return
                val data = hashMapOf<String, Any>(
                    "latitude" to location.latitude,
                    "longitude" to location.longitude,
                    "accuracyMeters" to location.accuracy,
                    "recordedAt" to FieldValue.serverTimestamp()
                )
                db.collection("devices").document(uid)
                    .collection("locationUpdates").add(data)
            }
        }

        try {
            fused.requestLocationUpdates(request, callback!!, mainLooper)
        } catch (_: SecurityException) {
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun buildNotification(): Notification {
        val stopIntent = Intent(this, LocationMonitorService::class.java).apply {
            action = ACTION_STOP
        }
        val pending = PendingIntent.getService(
            this, 10, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("NBTXSPY — lokasi aktif")
            .setContentText("Lokasi perangkat sedang dibagikan sesuai persetujuan.")
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "STOP", pending)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "NBTXSPY Location Monitoring",
                NotificationManager.IMPORTANCE_LOW
            ).apply { description = "Pemberitahuan saat lokasi perangkat dipantau." }
            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        callback?.let { fused.removeLocationUpdates(it) }
        FirebaseAuth.getInstance().currentUser?.uid?.let { uid ->
            db.collection("devices").document(uid).update(
                "monitoring", false,
                "monitoringStoppedAt", FieldValue.serverTimestamp()
            )
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
