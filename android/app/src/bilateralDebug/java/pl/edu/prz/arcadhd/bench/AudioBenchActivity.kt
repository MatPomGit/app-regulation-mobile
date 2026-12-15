package pl.edu.prz.arcadhd.bench

import org.json.JSONArray
import org.json.JSONObject
import pl.edu.prz.arcadhd.audio.AndroidEngineeringStereoPlayback
import pl.edu.prz.arcadhd.audio.EngineeringPlaybackEnd
import pl.edu.prz.arcadhd.audio.EngineeringStereoSignal
import pl.edu.prz.arcadhd.audio.FirstChannel
import pl.edu.prz.arcadhd.audio.StereoCondition
import kotlin.math.abs

/** Compiled into bilateralDebug only; no study-facing audio activation. */
class AudioBenchActivity : ModuleBenchActivity() {
    override val module = "P03"
    override val instructions = "Podłącz słuchawki stereo, zdejmij je z uszu i ustaw minimalną głośność. Uruchomienie oznacza zgodę na techniczną próbę dźwięku: 2 s naprzemiennie i 2 s stereo. Bez uczestników; nie jest to kalibracja SPL."
    private var playback: AndroidEngineeringStereoPlayback? = null

    override fun startModule(token: Long) {
        val signal = EngineeringStereoSignal()
        val points = listOf(25L, signal.framesPerSide - 1L, signal.framesPerSide.toLong(),
            signal.framesPerSide + 25L, 2L * signal.framesPerSide - 100L)
        val energyOk = points.all { frame ->
            val a = signal.render(StereoCondition.ALTERNATING, frame, 1)
            val b = signal.render(StereoCondition.MATCHED_STEREO, frame, 1)
            abs(a[0] * a[0] + a[1] * a[1] - b[0] * b[0] - b[1] * b[1]) <= 1e-7f && b[0] == b[1]
        }
        val first = signal.render(StereoCondition.ALTERNATING, 25L, 1)
        val second = signal.render(StereoCondition.ALTERNATING, signal.framesPerSide + 25L, 1)
        val right = signal.render(StereoCondition.ALTERNATING, 25L, 1, FirstChannel.RIGHT)
        val channelsOk = first[0] != 0f && first[1] == 0f && second[0] == 0f &&
            second[1] != 0f && right[0] == 0f && right[1] == first[0]
        val quietOk = signal.render(StereoCondition.QUIET, 0L, 512).all { it == 0f }
        val results = JSONArray()
        val digitalOk = energyOk && channelsOk && quietOk
        fun data() = JSONObject().apply {
            put("digital_energy_match", energyOk)
            put("digital_channel_alternation", channelsOk)
            put("digital_quiet", quietOk)
            put("digital_probe_count", points.size)
            put("sample_rate_hz", signal.config.sampleRateHz)
            put("playback", results)
            put("acoustic_channel_isolation", "NOT_RUN")
            put("calibrated_spl", "NOT_RUN")
            put("acoustic_onset_and_stop_latency", "NOT_RUN")
        }
        if (!digitalOk) {
            complete(token, "FAIL", data())
            return
        }
        val conditions = listOf(StereoCondition.ALTERNATING, StereoCondition.MATCHED_STEREO)
        val expected = signal.config.sampleRateHz.toLong() * 2
        fun play(index: Int) {
            if (!current(token)) return
            val condition = conditions[index]
            val adapter = AndroidEngineeringStereoPlayback(signal) { report ->
                handler.post {
                    if (!current(token)) return@post
                    val ok = report.end == EngineeringPlaybackEnd.SUBMITTED && report.framesSubmitted == expected
                    results.put(JSONObject().apply {
                        put("condition", condition.name)
                        put("duration_ms", 2000)
                        put("frames_expected", expected)
                        put("frames_submitted", report.framesSubmitted)
                        put("end", report.end.name)
                        put("software_completion", ok)
                    })
                    if (!ok) complete(token, "FAIL", data())
                    else if (index == conditions.lastIndex) complete(token, "PASS", data())
                    else play(index + 1)
                }
            }
            playback = adapter
            try {
                adapter.startBenchPlayback(condition, 2000, FirstChannel.LEFT, benchAuthorized = true)
            } catch (_: Exception) {
                complete(token, "FAIL", data().put("reason", "audio_start_error"))
            }
        }
        handler.postDelayed({
            complete(token, "FAIL", data().put("reason", "audio_watchdog_timeout"))
        }, 15_000L)
        play(0)
    }

    override fun stopModule() {
        playback?.stop()
        playback = null
        super.stopModule()
    }
}
