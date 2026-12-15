package pl.edu.prz.arcadhd.bench

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.BluetoothLeScanner
import android.content.ClipData
import android.content.ClipboardManager
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.AtomicFile
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONObject
import pl.edu.prz.arcadhd.BuildConfig
import java.io.File

internal fun metadataJson(values: Map<String, Any?>) = JSONObject().apply {
    values.forEach { (key, value) -> put(key, value ?: JSONObject.NULL) }
}

internal fun benchReportHeader() = JSONObject().apply {
    put("schema", 1)
    put("engineering_fixture_not_participant_data", true)
    put("build", BuildConfig.VERSION_NAME)
    put("device", metadataJson(benchDeviceMetadata(
        Build.MANUFACTURER, Build.MODEL, Build.VERSION.RELEASE, Build.VERSION.SDK_INT,
    )))
    put("build_provenance", metadataJson(benchBuildProvenance(
        BuildConfig.BENCH_GIT_SHA, BuildConfig.BENCH_GIT_STATE, BuildConfig.VERSION_CODE,
    )))
}

/** Operator-only hardware diagnostics. No participant session or upload. */
open class ModuleBenchActivity : Activity() {
    protected val handler = Handler(Looper.getMainLooper())
    private val report by lazy { AtomicFile(File(filesDir, "regulation-mobile-module-engineering.json")) }
    private lateinit var start: Button
    private lateinit var stop: Button
    private lateinit var copy: Button
    private lateinit var status: TextView
    private var active = false
    private var pending = false
    private var generation = 0L
    private var originNs = 0L
    private var refreshStart: Double? = null
    private var camera: BenchCamera? = null
    private var sensors: SensorManager? = null
    private var listener: SensorEventListener? = null
    private var scanner: BluetoothLeScanner? = null
    private var scanCallback: ScanCallback? = null

    protected open val module: String
        get() = when {
            BuildConfig.EMBODIED_AR_ENABLED -> "P04"
            BuildConfig.EEG_ENABLED -> "P05"
            else -> "unsupported"
        }

    protected open val instructions: String
        get() = when (module) {
            "P04" -> "10 s: tylna kamera i IMU. Skieruj kamerę na nieruchomy przedmiot; telefon trzymaj bezpiecznie. To nie jest test śledzenia ARCore."
            "P05" -> "10 s: wykrywanie reklam BLE Muse. Włącz własne urządzenie Muse w trybie wykrywalnym. Bez łączenia, odczytu EEG i zapisu identyfikatorów."
            else -> "Ten wariant nie obsługuje tego testu."
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (16 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
        }
        column.addView(TextView(this).apply {
            text = "Regulation Mobile: $module — wyłącznie próba techniczna. Bez uczestników.\n$instructions"
        })
        fun button(label: String, action: () -> Unit) = Button(this).also {
            it.text = label
            it.setOnClickListener { action() }
            column.addView(it)
        }
        start = button("Uruchom $module") { requestStart() }
        stop = button("Zatrzymaj") { abort() }
        copy = button("Kopiuj raport JSON") {
            try {
                requireNotNull(getSystemService(ClipboardManager::class.java)).setPrimaryClip(
                    ClipData.newPlainText("Regulation Mobile: $module", report.readFully().toString(Charsets.UTF_8)),
                )
            } catch (_: Exception) {
                status.text = "Nie udało się odczytać raportu."
            }
        }
        status = TextView(this).also { column.addView(it) }
        setContentView(ScrollView(this).apply { addView(column) })
        updateButtons()
    }

    private fun updateButtons() {
        start.isEnabled = !active && !pending && module != "unsupported"
        stop.isEnabled = active
        copy.isEnabled = !active && !pending && report.baseFile.isFile
    }

    protected open fun permissions(): Array<String> = when {
        module == "P04" -> arrayOf(Manifest.permission.CAMERA)
        module == "P05" && Build.VERSION.SDK_INT >= 31 ->
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        else -> emptyArray()
    }

    @Suppress("DEPRECATION")
    private fun requestStart() {
        if (active || pending) return
        val missing = permissions().filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) {
            pending = true
            updateButtons()
            requestPermissions(missing.toTypedArray(), 30)
        } else begin()
    }

    @Deprecated("Standalone debug permission callback.")
    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        if (code != 30 || !pending) return
        pending = false
        if (results.isNotEmpty() && this.permissions().all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) {
            begin()
        } else {
            // Permission failure is not a hardware result and does not erase the old report.
            status.text = "Brak wymaganych uprawnień. Test niewykonany."
            updateButtons()
        }
    }

    private fun refreshHz() = benchRefreshHz(window.decorView.display?.refreshRate)

    private fun begin() {
        active = true
        generation++
        originNs = SystemClock.elapsedRealtimeNanos()
        refreshStart = refreshHz()
        status.text = "Pomiar w toku."
        updateButtons()
        try {
            startModule(generation)
        } catch (_: Exception) {
            complete(generation, "ERROR", JSONObject().put("reason", "module_start_error"))
        }
    }

    protected fun current(token: Long) = active && generation == token

    protected open fun startModule(token: Long) {
        when (module) {
            "P04" -> motionAndCamera(token)
            "P05" -> discoverMuse(token)
            else -> complete(token, "NOT_RUN", JSONObject().put("reason", "unsupported_variant"))
        }
    }

    private fun motionAndCamera(token: Long) {
        val mgr = getSystemService(SensorManager::class.java)
        sensors = mgr
        val acc = BenchIntervals()
        val gyro = BenchIntervals()
        val frames = BenchIntervals()
        val accelerometer = mgr?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val gyroscope = mgr?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        val events = object : SensorEventListener {
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            override fun onSensorChanged(event: SensorEvent) {
                if (!current(token)) return
                when (event.sensor.type) {
                    Sensor.TYPE_ACCELEROMETER -> acc.add(event.timestamp)
                    Sensor.TYPE_GYROSCOPE -> gyro.add(event.timestamp)
                }
            }
        }
        listener = events
        val accRegistered = accelerometer != null &&
            mgr?.registerListener(events, accelerometer, SensorManager.SENSOR_DELAY_GAME, handler) == true
        val gyroRegistered = gyroscope != null &&
            mgr?.registerListener(events, gyroscope, SensorManager.SENSOR_DELAY_GAME, handler) == true
        fun result() = JSONObject().apply {
            put("accelerometer_registered", accRegistered)
            put("gyroscope_registered", gyroRegistered)
            put("accelerometer", metadataJson(acc.summary()))
            put("gyroscope", metadataJson(gyro.summary()))
            put("rear_camera_usable_callbacks", metadataJson(frames.summary()))
            put("camera_resolution", camera?.dimensions ?: JSONObject.NULL)
            put("arcore_tracking", "NOT_RUN")
            put("ar_anchor_validation", "NOT_RUN")
        }
        camera = BenchCamera(this, handler, onFrame = { ns ->
            if (current(token)) frames.add(ns)
        }, onFailure = {
            complete(token, "FAIL", result().put("reason", "rear_camera_unavailable"))
        }, lensFacing = CameraCharacteristics.LENS_FACING_BACK)
        camera?.open()
        if (current(token)) handler.postDelayed({
            val ok = accRegistered && gyroRegistered && acc.usable && gyro.usable && frames.usable
            complete(token, if (ok) "PASS" else "FAIL", result())
        }, 10_000L)
    }

    @SuppressLint("MissingPermission")
    private fun discoverMuse(token: Long) {
        // Android <= 30 needs location for scanning. Do not request it.
        if (Build.VERSION.SDK_INT < 31) {
            complete(token, "NOT_RUN", JSONObject().put("reason", "ble_scan_requires_android_12_without_location"))
            return
        }
        if (permissions().any { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }) {
            complete(token, "NOT_RUN", JSONObject().put("reason", "permission_missing"))
            return
        }
        val adapter = getSystemService(BluetoothManager::class.java)?.adapter
        val source = if (adapter?.isEnabled == true) adapter.bluetoothLeScanner else null
        if (source == null) {
            complete(token, "FAIL", JSONObject().put("reason", "bluetooth_unavailable_or_disabled"))
            return
        }
        var matched = 0L
        fun result() = JSONObject().apply {
            put("muse_named_advertisement_callbacks", matched)
            put("match_rule", "advertised_local_name_prefix_Muse")
            put("gatt_connection", "NOT_RUN")
            put("clock_sync", "NOT_RUN")
            put("eeg_acquisition", "NOT_RUN")
        }
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                // A name match is not device authentication; no name or address is retained.
                val match = result.scanRecord?.deviceName?.startsWith("Muse", ignoreCase = true) == true
                if (match) handler.post { if (current(token)) matched++ }
            }
            override fun onScanFailed(errorCode: Int) {
                handler.post { complete(token, "FAIL", result().put("scan_error_code", errorCode)) }
            }
        }
        scanner = source
        scanCallback = callback
        source.startScan(callback)
        handler.postDelayed({
            complete(token, if (matched > 0) "PASS" else "FAIL", result())
        }, 10_000L)
    }

    @SuppressLint("MissingPermission")
    protected open fun stopModule() {
        camera?.close()
        camera = null
        listener?.let { sensors?.unregisterListener(it) }
        listener = null
        sensors = null
        scanCallback?.let { callback ->
            try { scanner?.stopScan(callback) } catch (_: RuntimeException) { }
        }
        scanCallback = null
        scanner = null
    }

    protected fun complete(token: Long, outcome: String, measurements: JSONObject) {
        if (!current(token)) return
        val elapsed = (SystemClock.elapsedRealtimeNanos() - originNs) / 1_000_000L
        val refreshEnd = refreshHz()
        active = false
        handler.removeCallbacksAndMessages(null)
        stopModule()
        val json = benchReportHeader().apply {
            put("module", module)
            put("scope", "engineering_preflight_only")
            put("status", outcome)
            put("actual_elapsed_ms", elapsed)
            put("display_refresh_hz_start", refreshStart ?: JSONObject.NULL)
            put("display_refresh_hz_end", refreshEnd ?: JSONObject.NULL)
            put("measurements", measurements)
        }
        try {
            val stream = report.startWrite()
            try {
                stream.write(json.toString(2).toByteArray(Charsets.UTF_8))
                report.finishWrite(stream)
            } catch (e: Exception) {
                report.failWrite(stream)
                throw e
            }
            status.text = "Test $module: $outcome. Raport zapisano lokalnie."
        } catch (_: Exception) {
            status.text = "Nie udało się zapisać raportu."
        }
        updateButtons()
    }

    private fun abort() {
        if (!active) return
        active = false
        handler.removeCallbacksAndMessages(null)
        stopModule()
        status.text = "Próba przerwana; poprzedni raport zachowany."
        updateButtons()
    }

    override fun onPause() {
        abort()
        super.onPause()
    }

    override fun onDestroy() {
        pending = false
        abort()
        super.onDestroy()
    }
}
