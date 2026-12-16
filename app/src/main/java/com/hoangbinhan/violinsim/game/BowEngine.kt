package com.hoangbinhan.violinsim.game

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import com.hoangbinhan.violinsim.audio.NativeAudio
import com.hoangbinhan.violinsim.audio.SongClock
import com.hoangbinhan.violinsim.core.AxisCalibrator
import com.hoangbinhan.violinsim.core.BowProfile
import com.hoangbinhan.violinsim.core.StringSelector
import com.hoangbinhan.violinsim.core.StringTilt
import com.hoangbinhan.violinsim.core.StrokeDetector
import com.hoangbinhan.violinsim.core.StrokeEvent
import com.hoangbinhan.violinsim.core.Vec3
import com.hoangbinhan.violinsim.core.ViolinString
import com.hoangbinhan.violinsim.core.midiToHz
import com.hoangbinhan.violinsim.data.Prefs
import com.hoangbinhan.violinsim.input.MotionInput

/**
 * Wires the motion sensor to the synth. Runs the stroke detector on the sensor thread so a swing
 * reaches the audio engine without a hop through the UI thread.
 */
class BowEngine(context: Context) {
    fun interface StrokeListener {
        /** Sensor thread. [songTime] is NaN when no song is running. */
        fun onStroke(event: StrokeEvent, songTime: Double)
    }

    val prefs = Prefs(context)
    val motion = MotionInput(context)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    @Volatile var profile: BowProfile = prefs.loadProfile(motion.source) ?: BowProfile.default(motion.source)
        private set
    @Volatile var calibrated: Boolean = prefs.loadProfile(motion.source) != null
        private set

    private val detector = StrokeDetector(profile.onThreshold, profile.offThreshold)
    @Volatile var strokeListener: StrokeListener? = null
    @Volatile private var axisCal: AxisCalibrator? = null
    @Volatile private var axisCalCallback: ((Int) -> Unit)? = null

    /** Signed speed along the bow axis (positive = pull), for the live meter. */
    @Volatile var liveSpeed: Float = 0f; private set
    @Volatile var liveLevel: Float = 0f; private set
    @Volatile var audioOk: Boolean = false; private set
    /** Bumped on every pause; a running song checks it to know the audio was interrupted. */
    @Volatile var generation: Int = 0; private set

    // ---- Strings by tilt (spec 007) ----

    /** Calibrated tilt mapping, or null before the string angles are set (or when they no longer fit the bow axis). */
    @Volatile var stringTilt: StringTilt? = null; private set
    @Volatile var stringModeSetting: Boolean = prefs.stringMode
        set(v) { field = v; prefs.stringMode = v; updatePitch() }
    /** Songs judge strings and draw 4 lanes. */
    val stringsActive: Boolean get() = stringTilt != null && stringModeSetting

    private val selector = StringSelector()
    /** Latest "up" direction in phone coordinates, null until the tilt sensor reports. */
    @Volatile var liveGravity: Vec3? = null; private set
    /** 0 = G, 1 = E, NaN before calibration. */
    @Volatile var tiltPosition: Float = Float.NaN; private set
    /** String the tilt picks now (with hysteresis), null before calibration. */
    @Volatile var currentString: ViolinString? = null; private set
    /** Closest string without hysteresis. */
    @Volatile var nearestString: ViolinString? = null; private set

    /** Free play: the bow sounds the open string the tilt picks. */
    @Volatile var freeOpenStrings: Boolean = false
        set(v) { field = v; updatePitch() }
    @Volatile private var noteMidi: Int = 62
    @Volatile private var noteString: ViolinString? = null
    private var sentMidi = -1

    init {
        motion.listener = MotionInput.Listener { t, v -> onSample(t, v) }
        motion.gravityListener = { g -> onGravity(g) }
        rebuildTilt()
    }

    /** Recomputes the tilt mapping from the saved string angles and the current bow axis. */
    private fun rebuildTilt() {
        val cal = prefs.loadStringCal()
        stringTilt = cal?.let { (g, e) -> (StringTilt.create(g, e, profile.axis) as? StringTilt.Result.Ok)?.tilt }
        selector.reset()
        currentString = null
        nearestString = null
        tiltPosition = Float.NaN
    }

    /** True when string angles were saved but no longer work with a new bow axis. */
    val stringCalNeedsRedo: Boolean get() = stringTilt == null && prefs.loadStringCal() != null

    fun setStringCalibration(atG: Vec3, atE: Vec3) {
        prefs.saveStringCal(atG, atE)
        rebuildTilt()
    }

    /**
     * The note being played. With [string] (string mode) the sound follows the tilt: bowing another
     * string plays the same finger on that string, like a real violin. Without it the note plays as is.
     */
    fun playNote(midi: Int, string: ViolinString?) {
        noteMidi = midi
        noteString = string
        updatePitch()
    }

    private fun updatePitch() {
        val cur = currentString
        val ns = noteString
        val midi = when {
            freeOpenStrings && cur != null && stringsActive -> cur.openMidi
            ns != null && cur != null && stringsActive -> ViolinString.shiftedMidi(noteMidi, ns, cur)
            else -> noteMidi
        }
        if (midi != sentMidi) {
            sentMidi = midi
            NativeAudio.nativeSetPitch(midiToHz(midi))
        }
    }

    private fun onGravity(g: Vec3) {
        liveGravity = g
        val t = stringTilt ?: return
        val pos = t.position(g)
        tiltPosition = pos
        val zone = selector.feed(pos)
        nearestString = ViolinString.entries[selector.nearest(pos)]
        val s = ViolinString.entries[zone]
        if (s != currentString) {
            currentString = s
            updatePitch()
        }
    }

    fun resume() {
        audioOk = NativeAudio.nativeStart()
        sentMidi = -1
        updatePitch()
        motion.start()
    }

    fun pause() {
        generation++
        motion.stop()
        NativeAudio.nativeSetBow(0f)
        NativeAudio.nativeStopSong()
        SongClock.stop()
        NativeAudio.nativeStop()
        detector.reset()
    }

    fun setProfile(p: BowProfile) {
        profile = p
        calibrated = true
        detector.onThreshold = p.onThreshold
        detector.offThreshold = p.offThreshold
        detector.reset()
        prefs.saveProfile(p)
        rebuildTilt()
    }

    /** Stores a new timing offset (from calibration step 2 or learned after a song). */
    fun setOffset(ms: Float, source: Prefs.OffsetSource) {
        setProfile(profile.copy(offsetMs = ms))
        prefs.offsetSource = source
    }

    /** Starts calibration step 1. [onStroke] gets the number of accepted strokes (sensor thread). */
    fun beginAxisCalibration(cal: AxisCalibrator, onStroke: (Int) -> Unit) {
        axisCalCallback = onStroke
        axisCal = cal
    }

    fun endAxisCalibration() {
        axisCal = null
        axisCalCallback = null
        NativeAudio.nativeSetBow(0f)
    }

    private fun onSample(monoNs: Long, v: Vec3) {
        if (SongClock.isRunning) SongClock.refresh()
        val cal = axisCal
        if (cal != null) {
            // Axis unknown yet: loudness follows the overall swing speed.
            val m = v.length()
            liveSpeed = m
            liveLevel = BowProfile.default(profile.source).bowLevel(m)
            NativeAudio.nativeSetBow(liveLevel)
            if (cal.feed(monoNs, v)) axisCalCallback?.invoke(cal.strokeCount)
            return
        }
        val p = profile
        val events = detector.feed(monoNs, v dot p.axis)
        liveSpeed = detector.speed
        liveLevel = p.bowLevel(detector.speed)
        NativeAudio.nativeSetBow(liveLevel)
        if (events.isNotEmpty()) {
            val l = strokeListener ?: return
            for (e in events) {
                val t = when (e) {
                    is StrokeEvent.Onset -> e.timeNs
                    is StrokeEvent.End -> e.timeNs
                }
                l.onStroke(e, SongClock.songTimeAt(t))
            }
        }
    }

    /** Numbers for the latency readout. */
    data class Readout(
        val outputLatencyMs: Double,
        val sensorRateHz: Float,
        val sensorDelayMs: Float,
        val motionToSoundMs: Double,
        val offsetMs: Float,
        val stream: NativeAudio.StreamInfo?,
        val usesTimestamps: Boolean,
        val output: Output,
    )

    /** Where the sound goes. Bluetooth adds 150–300 ms that no setting can remove. */
    enum class Output(val label: String) {
        SPEAKER("loa máy"), WIRED("tai nghe dây/USB"), BLUETOOTH("Bluetooth"),
        MAYBE_BLUETOOTH("có thể là Bluetooth"), OTHER("khác"), UNKNOWN("không rõ"),
    }

    private fun isBluetooth(type: Int): Boolean =
        type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
            (Build.VERSION.SDK_INT >= 31 && (type == AudioDeviceInfo.TYPE_BLE_HEADSET || type == AudioDeviceInfo.TYPE_BLE_SPEAKER)) ||
            (Build.VERSION.SDK_INT >= 33 && type == AudioDeviceInfo.TYPE_BLE_BROADCAST)

    private fun output(deviceId: Int): Output {
        val devices = runCatching { audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList() }.getOrDefault(emptyList())
        val d = devices.firstOrNull { it.id == deviceId }
        if (d == null) return if (devices.any { isBluetooth(it.type) }) Output.MAYBE_BLUETOOTH else Output.UNKNOWN
        return when {
            isBluetooth(d.type) -> Output.BLUETOOTH
            d.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER || d.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> Output.SPEAKER
            d.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || d.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                d.type == AudioDeviceInfo.TYPE_USB_HEADSET || d.type == AudioDeviceInfo.TYPE_USB_DEVICE -> Output.WIRED
            else -> Output.OTHER
        }
    }

    fun readout(): Readout {
        val lat = NativeAudio.nativeLatencyMillis()
        val info = NativeAudio.streamInfo()
        // Sensor delivery + detector smoothing (~5 ms) + waiting for the next audio callback (half a
        // burst on average) + the stream's own output latency.
        val total = if (lat >= 0) motion.deliveryDelayMs + 5.0 + (info?.burstMs ?: 0.0) / 2 + lat else -1.0
        val stamps = if (SongClock.isRunning) SongClock.usesTimestamps else SongClock.probeTimestamps()
        return Readout(lat, motion.rateHz, motion.deliveryDelayMs, total, profile.offsetMs, info, stamps, output(info?.deviceId ?: 0))
    }

    /** Plain-language problems that make the game feel late or glitchy on this phone right now. */
    fun warnings(r: Readout = readout()): List<String> {
        val out = ArrayList<String>()
        when (r.output) {
            Output.BLUETOOTH -> out += "Đang phát qua Bluetooth: tiếng sẽ trễ khoảng 150–300 ms. Dùng loa máy hoặc tai nghe dây để chơi sướng tay hơn."
            Output.MAYBE_BLUETOOTH -> out += "Có thiết bị Bluetooth đang nối. Nếu tiếng phát qua đó, tiếng sẽ trễ rõ; nên dùng loa máy."
            else -> Unit
        }
        if (r.motionToSoundMs > 80) out += "Máy này ra tiếng chậm (~${r.motionToSoundMs.toInt()} ms sau khi vung). Điểm vẫn chấm đúng nhờ bù độ lệch, chỉ là tiếng đàn theo tay hơi chậm."
        val s = r.stream
        if (s != null && (s.api != "AAudio" || s.performance != "LowLatency")) out += "Máy không mở được chế độ âm thanh độ trễ thấp (${s.api}, ${s.performance}), nên tiếng có thể chậm hơn."
        if (s != null && s.xRuns > 0) out += "Âm thanh bị vấp ${s.xRuns} lần; game đã tự tăng bộ đệm lên ${"%.0f".format(s.bufferMs)} ms cho êm."
        if (motion.available && r.sensorRateHz in 1f..99f) out += "Cảm biến chuyển động chậm (${r.sensorRateHz.toInt()} Hz), nhận cú vung có thể trễ hơn một chút."
        return out
    }
}
