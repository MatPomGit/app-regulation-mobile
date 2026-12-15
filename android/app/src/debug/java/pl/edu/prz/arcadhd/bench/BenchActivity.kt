package pl.edu.prz.arcadhd.bench

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.content.ClipboardManager
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.AtomicFile
import android.view.FrameMetrics
import android.view.Window
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import pl.edu.prz.arcadhd.BuildConfig
import pl.edu.prz.arcadhd.R
import java.io.File

class BenchActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private val report by lazy { AtomicFile(File(filesDir, "adhd-engineering.json")) }
    private lateinit var status: TextView
    private lateinit var stimulus: TextView
    private lateinit var stop: Button
    private lateinit var copy: Button
    private val startButtons = mutableListOf<Button>()
    private var running = false
    private var pendingOrder: List<Boolean>? = null
    private var order = emptyList<Boolean>()
    private val results = mutableListOf<Run>()
    private var active: Run? = null
    private var camera: BenchCamera? = null
    private var frameListener: Window.OnFrameMetricsAvailableListener? = null

    private class Run(val cameraOn: Boolean) {
        var startNs: Long? = null
        var closeMs: Long? = null
        var lastCameraNs: Long? = null
        var usableFrames = 0
        var resolution: String? = null
        var frameCallbacksLost = 0
        var refreshHzStart: Double? = null
        var refreshHzEnd: Double? = null
        val frameDurations = mutableListOf<Long>()
        val trace = BenchTrace(::elapsedMs)

        fun elapsedNs(): Long = SystemClock.elapsedRealtimeNanos() - requireNotNull(startNs)
        fun elapsedMs(): Long = elapsedNs() / NS_PER_MS
        fun frameP95Ms() = p95(frameDurations)?.div(1_000_000.0)
        fun scheduleP95Ms() = p95(trace.trials.map { it.startedMs - it.plannedMs })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (16 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
        }
        fun button(label: Int, click: () -> Unit) = Button(this).also {
            it.setText(label)
            it.setOnClickListener { click() }
            column.addView(it)
        }
        column.addView(TextView(this).apply { setText(R.string.bench_notice) })
        startButtons += button(R.string.bench_p01) { requestRun(listOf(false)) }
        if (BuildConfig.FACIAL_GAZE_ENABLED) {
            startButtons += button(R.string.bench_ab) { requestRun(listOf(false, true)) }
            startButtons += button(R.string.bench_ba) { requestRun(listOf(true, false)) }
        }
        if (BuildConfig.BILATERAL_AUDIO_ENABLED || BuildConfig.EMBODIED_AR_ENABLED || BuildConfig.EEG_ENABLED) {
            startButtons += button(R.string.bench_optional_module) {
                val intent = if (BuildConfig.BILATERAL_AUDIO_ENABLED) {
                    Intent().setClassName(this, "pl.edu.prz.arcadhd.bench.AudioBenchActivity")
                } else Intent(this, ModuleBenchActivity::class.java)
                startActivity(intent)
            }
        }
        stop = button(R.string.bench_stop) { abort(R.string.bench_stopped) }
        copy = button(R.string.bench_copy) {
            try {
                requireNotNull(getSystemService(ClipboardManager::class.java)).setPrimaryClip(
                    ClipData.newPlainText(getString(R.string.bench_clip_label), report.readFully().toString(Charsets.UTF_8)),
                )
            } catch (_: Exception) {
                status.setText(R.string.bench_io_error)
            }
        }
        status = TextView(this).also { column.addView(it) }
        stimulus = TextView(this).also { column.addView(it) }
        setContentView(ScrollView(this).apply { addView(column) })
        updateButtons()
    }

    private fun updateButtons() {
        startButtons.forEach { it.isEnabled = !running }
        stop.isEnabled = running
        copy.isEnabled = !running && report.baseFile.isFile
    }

    @Suppress("DEPRECATION")
    private fun requestRun(conditions: List<Boolean>) {
        if (running || pendingOrder != null) return
        if (true in conditions && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            pendingOrder = conditions
            requestPermissions(arrayOf(Manifest.permission.CAMERA), 1)
        } else {
            begin(conditions)
        }
    }

    @Deprecated("Uses the platform permission callback for the standalone debug activity.")
    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        if (code != 1) return
        val conditions = pendingOrder
        pendingOrder = null
        if (conditions != null && results.singleOrNull() == PackageManager.PERMISSION_GRANTED) {
            begin(conditions)
        } else {
            status.setText(R.string.bench_camera_error)
        }
    }

    private fun begin(conditions: List<Boolean>) {
        running = true
        order = conditions
        results.clear()
        updateButtons()
        runCondition()
    }

    private fun runCondition() {
        if (!running) return
        val run = Run(order[results.size])
        active = run
        status.text = getString(
            R.string.bench_running, results.size + 1, order.size,
            getString(if (run.cameraOn) R.string.bench_camera_on else R.string.bench_camera_off),
        )
        if (run.cameraOn) {
            val source = BenchCamera(this, handler, onFrame = { frameNs ->
                if (active === run) {
                    run.lastCameraNs = frameNs
                    val origin = run.startNs
                    if (origin == null) {
                        run.resolution = camera?.dimensions
                        startTrace(run)
                    } else if (frameNs - origin < HORIZON_MS * 1_000_000L) {
                        run.usableFrames++
                    }
                }
            }, onFailure = {
                if (active === run) abort(R.string.bench_camera_error)
            })
            camera = source
            source.open()
            handler.postDelayed({
                if (active === run && run.startNs == null) abort(R.string.bench_camera_error)
            }, 8_000L)
        } else {
            startTrace(run)
        }
    }

    private fun displayRefreshHz(): Double? = benchRefreshHz(window.decorView.display?.refreshRate)

    private fun startTrace(run: Run) {
        run.refreshHzStart = displayRefreshHz()
        run.startNs = SystemClock.elapsedRealtimeNanos()
        frameListener = Window.OnFrameMetricsAvailableListener { _, metrics, lost ->
            if (active === run && run.elapsedMs() < HORIZON_MS) {
                val duration = metrics.getMetric(FrameMetrics.TOTAL_DURATION)
                if (duration > 0) run.frameDurations.add(duration)
                run.frameCallbacksLost += lost
            }
        }.also { window.addOnFrameMetricsAvailableListener(it, handler) }
        showTrial(run, 0)
        atDeadline(run, HORIZON_MS * NS_PER_MS) { finishCondition(run) }
    }

    /** Handler is only a wake-up mechanism; elapsedRealtimeNanos is the timing authority. */
    private fun atDeadline(run: Run, deadlineNs: Long, action: () -> Unit) {
        if (active !== run) return
        val delayMs = benchDeadlineDelayMs(run.elapsedNs(), deadlineNs)
        if (delayMs == 0L) action()
        else handler.postDelayed({ atDeadline(run, deadlineNs, action) }, delayMs)
    }

    private fun showTrial(run: Run, index: Int) {
        if (active !== run || index >= TRIALS) return
        val shownNs = run.elapsedNs()
        val closeDeadlineNs = shownNs + RESPONSE_MS * NS_PER_MS
        if (closeDeadlineNs >= HORIZON_MS * NS_PER_MS) return
        val label = getString(if (index % 2 == 0) R.string.bench_go else R.string.bench_nogo)
        stimulus.text = getString(R.string.bench_running_stimulus, index + 1, label)
        val startNs = requireNotNull(run.startNs) + shownNs
        atDeadline(run, closeDeadlineNs) {
            val closedNs = run.elapsedNs()
            val frameNs = run.lastCameraNs
            stimulus.text = ""
            run.trace.close(index, shownNs / NS_PER_MS, closedNs / NS_PER_MS,
                run.cameraOn && frameNs != null && frameNs >= startNs)
            if (index + 1 < TRIALS) {
                atDeadline(run, benchNextTrialDeadlineNs(index + 1, closedNs)) { showTrial(run, index + 1) }
            }
        }
    }

    private fun finishCondition(run: Run) {
        if (run.cameraOn && run.usableFrames == 0) {
            abort(R.string.bench_camera_error)
            return
        }
        run.closeMs = run.elapsedMs()
        run.refreshHzEnd = displayRefreshHz()
        results.add(run)
        cleanup()
        if (results.size != order.size) {
            status.setText(R.string.bench_between)
            handler.postDelayed({ runCondition() }, 5_000)
            return
        }
        running = false
        val on = results.find { it.cameraOn }
        val cameraOff = results.first { !it.cameraOn }
        val comparable = on != null && results.all { it.trace.trials.size == TRIALS && it.trace.completeGaps } &&
            cameraOff.frameCallbacksLost == 0 && on.frameCallbacksLost == 0 &&
            cameraOff.frameDurations.isNotEmpty() && on.frameDurations.isNotEmpty()
        val json = benchReportHeader().apply {
            put("order", if (order.size == 1) "P01" else if (order.first()) "BA" else "AB")
            put("horizon_ms", HORIZON_MS)
            put("scenario", "rule_b_alternating_synthetic_overlap_1500_500_v1")
            put("runs", JSONArray(results.map(::runJson)))
            put("pair_comparable", comparable)
            put("frame_p95_delta_ms", if (comparable) difference(on?.frameP95Ms(), cameraOff.frameP95Ms()) else JSONObject.NULL)
            put("schedule_abs_p95_delta_ms", if (comparable) difference(on?.scheduleP95Ms(), cameraOff.scheduleP95Ms()) else JSONObject.NULL)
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
            status.setText(R.string.bench_done)
        } catch (_: Exception) {
            status.setText(R.string.bench_io_error)
        }
        updateButtons()
    }

    private fun runJson(run: Run) = JSONObject().apply {
        val trials = run.trace.trials
        val usable = trials.count { it.cameraUsable }
        put("camera_on", run.cameraOn)
        put("camera_resolution", run.resolution ?: JSONObject.NULL)
        put("display_refresh_hz_start", run.refreshHzStart ?: JSONObject.NULL)
        put("display_refresh_hz_end", run.refreshHzEnd ?: JSONObject.NULL)
        put("frame_metrics_samples", run.frameDurations.size)
        put("frame_metrics_delivery_drops", run.frameCallbacksLost)
        put("frame_p95_ms", run.frameP95Ms() ?: JSONObject.NULL)
        put("schedule_abs_p95_ms", run.scheduleP95Ms() ?: JSONObject.NULL)
        put("valid_closed_trials", trials.size)
        put("minimum_inter_trial_gap_ms", run.trace.minimumGapMs ?: JSONObject.NULL)
        put("all_inter_trial_gaps_meet_minimum", run.trace.completeGaps)
        put("monitoring_start_ms", 0)
        put("actual_close_ms", run.closeMs ?: JSONObject.NULL)
        put("third_computable_update_ms", run.trace.thirdUpdateMs ?: JSONObject.NULL)
        put("third_update_strictly_before_horizon", run.trace.beforeHorizon)
        put("camera_engineering_usable_trials", usable)
        put("camera_engineering_eligible_trials", if (run.cameraOn) trials.size else 0)
        put("camera_engineering_coverage", if (run.cameraOn && trials.isNotEmpty()) usable.toDouble() / trials.size else JSONObject.NULL)
        put("trials", JSONArray(trials.map {
            JSONObject().put("index", it.index).put("planned_ms", it.plannedMs)
                .put("start_ms", it.startedMs).put("close_ms", it.closedMs)
                .put("update_available_ms", it.computedMs ?: JSONObject.NULL)
                .put("camera_engineering_usable", it.cameraUsable)
        }))
    }

    private fun cleanup() {
        handler.removeCallbacksAndMessages(null)
        active = null
        frameListener?.let { window.removeOnFrameMetricsAvailableListener(it) }
        frameListener = null
        camera?.close()
        camera = null
        stimulus.text = ""
    }

    private fun abort(reason: Int) {
        cleanup()
        running = false
        results.clear()
        status.setText(reason)
        updateButtons()
    }

    override fun onStop() {
        if (running) abort(R.string.bench_stopped)
        super.onStop()
    }

    override fun onDestroy() {
        cleanup()
        super.onDestroy()
    }
}
