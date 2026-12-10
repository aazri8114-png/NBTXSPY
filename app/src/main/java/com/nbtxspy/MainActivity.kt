package com.nbtxspy

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : AppCompatActivity() {
    private val auth by lazy { FirebaseAuth.getInstance() }
    private val db by lazy { FirebaseFirestore.getInstance() }
    private lateinit var status: TextView
    private lateinit var consent: CheckBox

    companion object { private const val REQUEST_PERMISSIONS = 501 }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(16, 20, 16)
        window.navigationBarColor = Color.rgb(16, 20, 16)
        createDashboard()

        auth.signInAnonymously()
            .addOnSuccessListener {
                uploadDeviceInfo()
                status.text = "Firebase terhubung"
            }
            .addOnFailureListener {
                status.text = "Firebase gagal: ${it.localizedMessage}"
            }
    }

    private fun createDashboard() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(28, 36, 28, 24)
            setBackgroundColor(Color.rgb(13, 17, 13))
        }

        fun label(value: String, size: Float, color: Int) =
            TextView(this).apply {
                text = value
                textSize = size
                setTextColor(color)
                gravity = Gravity.CENTER
                setPadding(0, 10, 0, 10)
            }

        val green = Color.rgb(57, 255, 20)
        root.addView(label("NBTXSPY", 30f, green))
        root.addView(label("COMPANY DEVICE SECURITY", 12f, Color.WHITE))
        status = label("Menghubungkan Firebase…", 15f, green)
        root.addView(status)
        root.addView(label(
            "Lokasi hanya dikirim setelah pengguna menyetujui pemantauan " +
                "dan memberikan izin lokasi Android. Pemantauan terlihat melalui notifikasi.",
            14f, Color.WHITE
        ))

        consent = CheckBox(this).apply {
            text = "Saya menyetujui pemantauan lokasi perangkat ini."
            setTextColor(Color.WHITE)
            buttonTintList = android.content.res.ColorStateList.valueOf(green)
        }
        root.addView(consent)

        root.addView(Button(this).apply {
            text = "START MONITORING"
            setOnClickListener {
                if (!consent.isChecked) {
                    toast("Centang persetujuan terlebih dahulu.")
                    return@setOnClickListener
                }
                requestMonitoringPermissions()
            }
        })

        root.addView(Button(this).apply {
            text = "STOP MONITORING"
            setOnClickListener { stopMonitoring() }
        })

        root.addView(Button(this).apply {
            text = "REFRESH DEVICE STATUS"
            setOnClickListener { uploadDeviceInfo() }
        })

        root.addView(label("NBTXSPY v1.0 • Transparent monitoring", 11f, Color.LTGRAY))
        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun requestMonitoringPermissions() {
        val needed = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        if (Build.VERSION.SDK_INT >= 33) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val missing = needed.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) startMonitoring()
        else ActivityCompat.requestPermissions(this, missing.toTypedArray(), REQUEST_PERMISSIONS)
    }

    @Deprecated("Use Activity Result API when extending this sample")
    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_PERMISSIONS) {
            val granted = ContextCompat.checkSelfPermission(
                this, Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(
                    this, Manifest.permission.ACCESS_COARSE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED

            if (granted && consent.isChecked) startMonitoring()
            else toast("Izin lokasi tidak diberikan.")
        }
    }

    private fun startMonitoring() {
        if (auth.currentUser == null) {
            toast("Firebase belum siap. Coba lagi.")
            return
        }
        try {
            ContextCompat.startForegroundService(
                this, Intent(this, LocationMonitorService::class.java)
            )
            status.text = "Monitoring aktif — notifikasi berjalan"
        } catch (e: Exception) {
            toast("Gagal memulai: ${e.localizedMessage}")
        }
    }

    private fun stopMonitoring() {
        stopService(Intent(this, LocationMonitorService::class.java))
        status.text = "Monitoring dihentikan"
        auth.currentUser?.uid?.let { uid ->
            db.collection("devices").document(uid)
                .update("monitoring", false, "monitoringStoppedAt", FieldValue.serverTimestamp())
        }
    }

    private fun uploadDeviceInfo() {
        val user = auth.currentUser ?: return
        val battery = getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val data = hashMapOf<String, Any>(
            "deviceName" to "${Build.MANUFACTURER} ${Build.MODEL}",
            "androidVersion" to Build.VERSION.RELEASE,
            "sdkVersion" to Build.VERSION.SDK_INT,
            "batteryPercent" to battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY),
            "monitoring" to false,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection("devices").document(user.uid)
            .set(data, com.google.firebase.firestore.SetOptions.merge())
            .addOnFailureListener { status.text = "Sync gagal: ${it.localizedMessage}" }
    }

    private fun toast(message: String) =
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
