package com.example.roll.systems

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.SoundPool
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Hybrid procedural physics audio engine:
 * 1) Real-time streaming AudioTrack thread synthesizing continuous speed-reactive rolling rumble,
 *    rotational stone aggregate grain, wet concrete hiss, tire/rubber carve scrub, aerodynamic wind,
 *    and distance-locked 4m expansion-joint seam thuds.
 * 2) Studio-grade SoundPool foley library for velocity-mapped curb hits (soft bonk / crash crunch),
 *    wall impacts, metallic rotating-beam clangs + spin wobble, ramp launches, weighted landings with
 *    micro-rebound bounce taps, near-miss Doppler whooshes, combo-escalating crystal chimes, and UI clicks.
 *
 * All synthesis and native audio setup run strictly on background daemon threads so the main thread
 * and first SurfaceSyncGroup frame never stall.
 */
class AudioManager(private val context: Context) {
    private val sampleRate = 22050
    private val soundPool: SoundPool
    private val poolLock = Any()

    // SoundPool sample IDs
    private var idCrystal = 0
    private var idCrystalSparkle = 0
    private var idCurbSoft = 0
    private var idCurbHard = 0
    private var idWallCrash = 0
    private var idBarrierHit = 0
    private var idBeamHit = 0
    private var idCeramicChip = 0
    private var idSpinWobble = 0
    private var idLandLight = 0
    private var idLandHeavy = 0
    private var idRampLaunch = 0
    private var idPuddleSplash = 0
    private var idNearMiss = 0
    private var idNearMissRazor = 0
    private var idNearMissInsane = 0
    private var idComboTier1 = 0
    private var idComboTier2 = 0
    private var idComboTier3 = 0
    private var idComboTier4 = 0
    private var idFall = 0
    private var idSewerFall = 0
    private var idBoost = 0
    private var idRecord = 0
    private var idUiClick = 0
    private var idAmbientLoop = 0

    private var ambientStreamId = 0

    @Volatile
    var sfxEnabled: Boolean = true

    @Volatile
    var sfxVolume: Float = 1.0f
        set(value) {
            field = value.coerceIn(0f, 1f)
        }

    @Volatile
    var musicEnabled: Boolean = true
        set(value) {
            field = value
            if (!value) stopAmbient() else startAmbientIfReady()
        }

    @Volatile
    var musicVolume: Float = 1.0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            updateAmbientVolume()
        }

    private fun effectiveSfxGain(): Float = computeEffectiveGain(sfxEnabled, sfxVolume)

    private fun effectiveMusicGain(): Float = computeEffectiveGain(musicEnabled, musicVolume)

    @Volatile
    private var released = false
    @Volatile
    private var appPaused = false

    // Real-time continuous physics state written by GL thread, read by audio thread
    @Volatile private var targetSpeedRatio = 0f
    @Volatile private var targetLateralRatio = 0f
    @Volatile private var targetGrounded = false
    @Volatile private var targetFalling = false
    @Volatile private var targetActive = false
    @Volatile private var targetWetness = 0.25f
    @Volatile private var targetRoughness = 0.5f
    @Volatile private var targetBallSpeed = 0f
    @Volatile private var pendingSeamStrength = 0f
    @Volatile private var pendingRollImpulse = 0f

    // Combo pitch escalation for consecutive crystal pickups
    @Volatile private var crystalCombo = 0
    private var lastCrystalNano = 0L

    val currentCrystalStreak: Int
        get() = crystalCombo + 1

    private var engineThread: Thread? = null

    init {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        soundPool = SoundPool.Builder()
            .setMaxStreams(12)
            .setAudioAttributes(attrs)
            .build()
        soundPool.setOnLoadCompleteListener { _, sampleId, status ->
            if (!released && status == 0 && sampleId == idAmbientLoop && musicEnabled && !appPaused) {
                startAmbientIfReady()
            }
        }

        Thread({
            try {
                Thread.sleep(900L)
            } catch (_: InterruptedException) {
                return@Thread
            }
            if (!released) generateAndLoadSounds()
        }, "roll-audio-init").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY
            start()
        }

        engineThread = Thread({ runRollingAudioEngine() }, "roll-audio-engine").apply {
            isDaemon = true
            priority = Thread.NORM_PRIORITY
            start()
        }
    }

    // --- Real-Time Procedural Rolling / Scrub / Wind / Seam Synthesizer ---

    private fun runRollingAudioEngine() {
        // Wait until first UI frame finishes & gameplay starts before allocating native AudioTrack
        while (!released && !(effectiveSfxGain() > 0.001f && !appPaused && (targetActive || targetFalling))) {
            try {
                Thread.sleep(120L)
            } catch (_: InterruptedException) {
                return
            }
        }
        if (released) return

        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuf <= 0 || released) return

        val chunkSamples = 512
        val bufBytes = (minBuf.coerceAtLeast(chunkSamples * 4))
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val format = AudioFormat.Builder()
            .setSampleRate(sampleRate)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .build()

        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(format)
                .setBufferSizeInBytes(bufBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (_: Throwable) {
            return
        }

        val pcm = ShortArray(chunkSamples)
        var playingTrack = false

        // Filter & oscillator states (zero allocations in loop)
        var rngState = 0x12345678L
        var brown = 0f
        var lpRoll = 0f
        var lpRoll2 = 0f
        var lpWind = 0f
        var lpScrub = 0f
        var hpPrev = 0f
        var hpOut = 0f
        var wetLp = 0f
        var svfWetLow = 0f
        var svfWetBand = 0f
        var svfShearLow = 0f
        var svfShearBand = 0f
        var dropletEnv = 0f
        var curWetSlide = 0f

        var rollPhase = 0f
        var seamEnv = 0f
        var seamPhase = 0f
        var seamGain = 0f
        var impulseEnv = 0f
        var impulsePhase = 0f

        var curSpeed = 0f
        var curLat = 0f
        var curGround = 0f
        var curAir = 0f
        var curWet = 0.25f
        var curRough = 0.5f
        var curSfxVol = effectiveSfxGain()

        val invSr = 1f / sampleRate
        val twoPi = (2.0 * PI).toFloat()

        try {
            while (!released) {
                val targetVol = effectiveSfxGain()
                val active = targetVol > 0.001f && !appPaused && (targetActive || targetFalling)
                if (!active) {
                    if (playingTrack) {
                        // Gentle fade-out block to eliminate stop click
                        if (curSpeed > 0.01f || curAir > 0.01f || seamEnv > 0.005f) {
                            for (i in 0 until chunkSamples) {
                                curSpeed *= 0.96f
                                curAir *= 0.96f
                                seamEnv *= 0.95f
                                pcm[i] = 0
                            }
                            track.write(pcm, 0, chunkSamples)
                        }
                        try {
                            track.pause()
                            track.flush()
                        } catch (_: Throwable) {
                        }
                        playingTrack = false
                    }
                    curSpeed = 0f
                    curLat = 0f
                    curGround = 0f
                    curAir = 0f
                    curWetSlide = 0f
                    dropletEnv = 0f
                    svfWetLow = 0f
                    svfWetBand = 0f
                    svfShearLow = 0f
                    svfShearBand = 0f
                    seamEnv = 0f
                    impulseEnv = 0f
                    Thread.sleep(24L)
                    continue
                }

                if (!playingTrack) {
                    try {
                        track.play()
                        playingTrack = true
                    } catch (_: Throwable) {
                        Thread.sleep(50L)
                        continue
                    }
                }

                val tSpeed = targetSpeedRatio.coerceIn(0f, 1.15f)
                val tLat = targetLateralRatio.coerceIn(0f, 1.2f)
                val tGround = if (targetGrounded && !targetFalling) 1f else 0f
                val tAir = if (targetFalling) 1.0f else if (!targetGrounded) 0.72f else 0f
                val tWet = targetWetness.coerceIn(0f, 1f)
                val tRough = targetRoughness.coerceIn(0.15f, 1f)
                val realSpeed = targetBallSpeed.coerceAtLeast(0f)

                val seamTrig = pendingSeamStrength
                if (seamTrig > 0f) {
                    pendingSeamStrength = 0f
                    seamEnv = 1.0f
                    seamPhase = 0f
                    seamGain = seamTrig.coerceIn(0.15f, 1.0f)
                }
                val impTrig = pendingRollImpulse
                if (impTrig > 0f) {
                    pendingRollImpulse = 0f
                    impulseEnv = 1.0f
                    impulsePhase = 0f
                }

                for (i in 0 until chunkSamples) {
                    // Smooth slewing to prevent clicks/zipper noise
                    curSpeed += (tSpeed - curSpeed) * 0.0022f
                    curLat += (tLat - curLat) * 0.0038f
                    curGround += (tGround - curGround) * 0.0065f
                    curAir += (tAir - curAir) * 0.0025f
                    curWet += (tWet - curWet) * 0.0008f
                    curRough += (tRough - curRough) * 0.0008f
                    curSfxVol += (targetVol - curSfxVol) * 0.0045f

                    // Fast xorshift white noise in [-1, 1]
                    rngState = rngState xor (rngState shl 13)
                    rngState = rngState xor (rngState shr 17)
                    rngState = rngState xor (rngState shl 5)
                    val white = ((rngState and 0xFFFFL).toFloat() / 32768f) - 1f

                    // Leaky brownian noise for organic low-frequency rolling rumble
                    brown = (brown + white * 0.055f) * 0.992f
                    val brownNorm = brown * 3.8f

                    // Dynamic rolling frequency tied to physical ball circumference (2*pi*0.36 ≈ 2.26m)
                    val rotHz = (realSpeed / 2.26f).coerceIn(0.5f, 18f)
                    rollPhase += twoPi * rotHz * invSr
                    if (rollPhase > twoPi) rollPhase -= twoPi
                    val rollMod = 0.78f + 0.22f * sin(rollPhase)
                    val bodyHum = sin(rollPhase * 2f) * 0.16f + sin(rollPhase * 3f + 0.7f) * 0.07f

                    // 2-pole low-pass for concrete rolling body
                    val rollCutoff = (0.025f + curSpeed * 0.145f + curRough * 0.03f).coerceIn(0.02f, 0.34f)
                    val rawRoll = brownNorm * (0.65f + curRough * 0.45f) + bodyHum * curSpeed * 0.6f
                    lpRoll += (rawRoll - lpRoll) * rollCutoff
                    lpRoll2 += (lpRoll - lpRoll2) * (rollCutoff * 0.85f)
                    val rollSound = (lpRoll2 * rollMod) * (curSpeed * curGround * 0.72f)

                    // Fine surface micro-aggregate grit (high-passed noise modulated by rotation)
                    val hpIn = white
                    hpOut = 0.82f * (hpOut + hpIn - hpPrev)
                    hpPrev = hpIn
                    val grit = hpOut * (0.022f + curRough * 0.035f) * curSpeed * curGround * rollMod

                    // Wet road sheen + reactive hydroplane sliding spray & shear synthesizer
                    wetLp += (hpOut - wetLp) * 0.28f
                    val wetHiss = wetLp * curWet * curSpeed * curSpeed * curGround * 0.10f

                    val slideTarget = ProceduralSynth.computeWetSlideIntensity(curWet, curLat, curSpeed, curGround)
                    curWetSlide += (slideTarget - curWetSlide) * 0.0042f
                    var wetSlideSound = 0f
                    if (curWetSlide > 0.002f) {
                        // Resonant SVF bandpass spray hiss rising with lateral slip & forward speed
                        val sprayHz = (920f + curSpeed * 1150f + curLat * 880f).coerceIn(850f, 3000f)
                        val sprayF = (twoPi * sprayHz * invSr).coerceIn(0.05f, 0.58f)
                        svfWetLow += sprayF * svfWetBand
                        val sprayHigh = white - svfWetLow - 0.78f * svfWetBand
                        svfWetBand += sprayF * sprayHigh
                        val spray = svfWetBand.coerceIn(-1.5f, 1.5f) * 0.24f

                        // Micro-puddle droplet sizzle bursts kicked off the wet asphalt surface
                        if (dropletEnv < 0.05f && (rngState and 0x7FFL) < (14L + (curWet * 22f).toLong())) {
                            dropletEnv = 0.65f + (rngState and 0x3FL).toFloat() / 128f
                        }
                        dropletEnv *= 0.992f
                        val sizzle = hpOut * dropletEnv * 0.11f

                        // Organic damp rubber/ceramic lateral shear resonance during hard wet carving
                        val shearHz = (540f + curLat * 320f + curSpeed * 160f).coerceIn(480f, 1200f)
                        val shearF = (twoPi * shearHz * invSr).coerceIn(0.04f, 0.36f)
                        svfShearLow += shearF * svfShearBand
                        val shearHigh = hpOut - svfShearLow - 0.58f * svfShearBand
                        svfShearBand += shearF * shearHigh
                        val shear = svfShearBand.coerceIn(-1.5f, 1.5f) * (curLat * 0.055f).coerceAtMost(0.08f)

                        wetSlideSound = (spray + sizzle + shear) * curWetSlide
                    }

                    // Lateral carving rubber/ceramic scrub sound
                    val scrubCut = (0.08f + curLat * 0.22f).coerceIn(0.06f, 0.42f)
                    lpScrub += (hpOut - lpScrub) * scrubCut
                    val scrubEnv = (curLat * curLat).coerceIn(0f, 1f) * (0.35f + curSpeed * 0.65f) * curGround
                    val scrubSound = lpScrub * scrubEnv * 0.24f

                    // Continuous aerodynamic wind rush (rises with speed & strongly in air/fall)
                    val windCut = (0.018f + curSpeed * 0.065f + curAir * 0.095f).coerceIn(0.018f, 0.22f)
                    lpWind += (white - lpWind) * windCut
                    val windGain = (curSpeed * curSpeed * 0.18f) + (curAir * (0.20f + curSpeed * 0.25f))
                    val windSound = lpWind * windGain

                    // Physical 4m concrete expansion-joint seam double-thud ("ba-dum" tied to road shader)
                    var seamSample = 0f
                    if (seamEnv > 0.002f) {
                        seamPhase += invSr
                        val f = 148f * exp(-seamPhase * 28f) + 64f
                        val knock1 = sin(twoPi * f * seamPhase) * exp(-seamPhase * 42f)
                        val t2 = seamPhase - 0.028f
                        val knock2 = if (t2 > 0f) sin(twoPi * (118f * exp(-t2 * 30f) + 52f) * t2) * exp(-t2 * 46f) * 0.52f else 0f
                        val click = white * exp(-seamPhase * 110f) * 0.34f
                        seamSample = (knock1 + knock2 + click) * seamGain * 0.32f
                        seamEnv *= 0.9982f
                    }

                    // Subtle spin wobble impulse tail after hitting curb or boost
                    var impSample = 0f
                    if (impulseEnv > 0.002f) {
                        impulsePhase += invSr
                        val wFreq = 195f + sin(impulsePhase * 42f) * 35f
                        impSample = sin(twoPi * wFreq * impulsePhase) * exp(-impulsePhase * 12f) * 0.14f
                        impulseEnv *= 0.9985f
                    }

                    val mix = rollSound + grit + wetHiss + wetSlideSound + scrubSound + windSound + seamSample + impSample
                    val out = softClip(mix * 0.92f * curSfxVol)
                    pcm[i] = (out * 32767f).toInt().coerceIn(-32767, 32767).toShort()
                }

                track.write(pcm, 0, chunkSamples)
            }
        } catch (_: Throwable) {
            // Gracefully exit audio loop on teardown
        } finally {
            try {
                track.pause()
                track.flush()
                track.release()
            } catch (_: Throwable) {
            }
        }
    }

    // --- Procedural Studio WAV Library (Background Thread) ---

    private fun generateAndLoadSounds() {
        val dir = File(context.cacheDir, "roll_sfx_v4").apply { mkdirs() }
        val sr = sampleRate

        fun writeWav(name: String, samples: ShortArray): Int {
            if (released) return 0
            val file = File(dir, "$name.wav")
            if (!file.exists() || file.length() < 100) {
                val dataSize = samples.size * 2
                val header = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
                header.put("RIFF".toByteArray())
                header.putInt(36 + dataSize)
                header.put("WAVE".toByteArray())
                header.put("fmt ".toByteArray())
                header.putInt(16)
                header.putShort(1) // PCM
                header.putShort(1) // Mono
                header.putInt(sr)
                header.putInt(sr * 2)
                header.putShort(2)
                header.putShort(16)
                header.put("data".toByteArray())
                header.putInt(dataSize)
                for (s in samples) header.putShort(s)
                FileOutputStream(file).use { it.write(header.array()) }
            }
            return synchronized(poolLock) {
                if (released) 0 else soundPool.load(file.absolutePath, 1)
            }
        }

        // 1. Crystal chime (quartz harmonic bell with shimmering attack)
        idCrystal = writeWav("crystal_v2", synth(sr, 0.36f) { t ->
            val env = exp(-t * 9.2f) * (1f - exp(-t * 280f))
            val s1 = sin(2 * PI * 1174.66 * t) * 0.56 // D6
            val s2 = sin(2 * PI * 1760.00 * t) * 0.32 * exp(-t * 4f) // A6
            val s3 = sin(2 * PI * 2637.02 * t) * 0.16 * exp(-t * 14f) // E7 sparkle
            val s4 = sin(2 * PI * 3520.00 * t) * 0.08 * exp(-t * 24f) // airy glint
            ((s1 + s2 + s3 + s4) * env * 0.62).toFloat()
        })
        idCrystalSparkle = writeWav("crystal_sparkle", ProceduralSynth.synthesizeCrystalSparkle(sr))

        // 2. Curb soft bonk (hollow rubber/composite ball glancing a stone curb)
        val rngCurb1 = Random(11)
        var lpCurb1 = 0f
        idCurbSoft = writeWav("curb_soft", synth(sr, 0.18f) { t ->
            val bodyFreq = 185f * exp(-t * 16f) + 78f
            val body = sin(2 * PI * bodyFreq * t) * exp(-t * 26f) * 0.68
            val hollow = sin(2 * PI * (315f * exp(-t * 12f) + 190f) * t) * exp(-t * 36f) * 0.28
            val w = rngCurb1.nextFloat() * 2f - 1f
            lpCurb1 += (w - lpCurb1) * 0.38f
            val scrape = lpCurb1 * exp(-t * 34f) * 0.34f
            softClip(((body + hollow) * 0.85 + scrape).toFloat() * 0.88f)
        })

        // 3. Curb hard slam ("ball + minor crash crunch" with double rebound tap!)
        val rngCurb2 = Random(23)
        var lpCurb2 = 0f
        idCurbHard = writeWav("curb_hard", synth(sr, 0.34f) { t ->
            val sub = sin(2 * PI * (155f * exp(-t * 13f) + 48f) * t) * exp(-t * 14f) * 0.78
            val shell = sin(2 * PI * (325f * exp(-t * 9f) + 148f) * t) * exp(-t * 20f) * 0.42
            val w = rngCurb2.nextFloat() * 2f - 1f
            lpCurb2 += (w - lpCurb2) * 0.46f
            val crunch = lpCurb2 * exp(-t * 19f) * 0.56f
            val rattle = if (t > 0.068f) {
                val rt = t - 0.068f
                sin(2 * PI * (210f * exp(-rt * 18f) + 95f) * rt) * exp(-rt * 34f) * 0.36 +
                    lpCurb2 * exp(-rt * 42f) * 0.22
            } else 0.0
            softClip((sub + shell + crunch + rattle).toFloat() * 0.92f)
        })

        // 4. Wall / block crash impact (heavy sub boom + concrete crunch + ball shell bounce)
        val rngCrash = Random(37)
        var lpCrash = 0f
        idWallCrash = writeWav("wall_crash", synth(sr, 0.56f) { t ->
            val sub = sin(2 * PI * (135f * exp(-t * 9f) + 34f) * t) * exp(-t * 7.2f) * 0.86
            val body = sin(2 * PI * (240f * exp(-t * 11f) + 92f) * t) * exp(-t * 13f) * 0.45
            val w = rngCrash.nextFloat() * 2f - 1f
            lpCrash += (w - lpCrash) * 0.42f
            val crunch = lpCrash * exp(-t * 11.5f) * 0.65f
            val debris = (rngCrash.nextFloat() * 2f - 1f) * exp(-t * 26f) * 0.30f
            val rebound1 = if (t > 0.14f) {
                val rt = t - 0.14f
                sin(2 * PI * (180f * exp(-rt * 16f) + 75f) * rt) * exp(-rt * 22f) * 0.30
            } else 0.0
            val rebound2 = if (t > 0.27f) {
                val rt = t - 0.27f
                sin(2 * PI * (195f * exp(-rt * 20f) + 88f) * rt) * exp(-rt * 28f) * 0.16
            } else 0.0
            softClip((sub + body + crunch + debris + rebound1 + rebound2).toFloat() * 0.94f)
        })
        idBarrierHit = writeWav("barrier_hit", ProceduralSynth.synthesizeBarrierHit(sr))
        idCeramicChip = writeWav("ceramic_chip", ProceduralSynth.synthesizeCeramicChip(sr))
        idPuddleSplash = writeWav("puddle_splash", ProceduralSynth.synthesizePuddleSplash(sr))

        // 5. Rotating beam hit (sharp metallic clang + fluttering spin deflection!)
        val rngBeam = Random(53)
        var lpBeam = 0f
        idBeamHit = writeWav("beam_hit", synth(sr, 0.62f) { t ->
            val w = rngBeam.nextFloat() * 2f - 1f
            lpBeam += (w - lpBeam) * 0.55f
            val punch = sin(2 * PI * (165f * exp(-t * 12f) + 42f) * t) * exp(-t * 10f) * 0.72
            // Metallic inharmonic bar partials (clang!)
            val m1 = sin(2 * PI * 412.0 * t) * exp(-t * 6.5f) * 0.34
            val m2 = sin(2 * PI * 688.0 * t) * exp(-t * 8.0f) * 0.24
            val m3 = sin(2 * PI * 1126.0 * t) * exp(-t * 11.5f) * 0.18
            val spinMod = 0.65 + 0.35 * sin(2 * PI * (18f * exp(-t * 2.5f) + 5f) * t)
            val whack = lpBeam * exp(-t * 22f) * 0.55f
            val spinTail = sin(2 * PI * (290f * exp(-t * 3.8f) + 95f) * t) * exp(-t * 4.5f) * spinMod * 0.25
            softClip((punch + (m1 + m2 + m3) * spinMod + whack + spinTail).toFloat() * 0.88f)
        })

        // 6. Spin wobble clatter (subtle ball spinning & wobbling off-axis after impact)
        val rngWob = Random(67)
        idSpinWobble = writeWav("spin_wobble", synth(sr, 0.42f) { t ->
            val wobFreq = 21f * exp(-t * 2.2f) + 6f
            val mod = sin(2 * PI * wobFreq * t).coerceAtLeast(0.0)
            val tap = sin(2 * PI * (220f * exp(-t * 2.5f) + 120f) * t) * mod * exp(-t * 6.2f) * 0.38
            val air = (rngWob.nextFloat() * 2f - 1f) * mod * exp(-t * 7.8f) * 0.14
            softClip((tap + air).toFloat() * 0.72f)
        })

        // 7. Light landing (soft hollow rubber-ball bounce)
        val rngL1 = Random(71)
        var lpL1 = 0f
        idLandLight = writeWav("land_light", synth(sr, 0.16f) { t ->
            val w = rngL1.nextFloat() * 2f - 1f
            lpL1 += (w - lpL1) * 0.28f
            val thud = sin(2 * PI * (138f * exp(-t * 18f) + 54f) * t) * exp(-t * 26f) * 0.65
            val slap = lpL1 * exp(-t * 45f) * 0.30f
            softClip((thud + slap).toFloat() * 0.78f)
        })

        // 8. Heavy landing (big ramp jump slam + micro-rebound double bounce)
        val rngL2 = Random(83)
        var lpL2 = 0f
        idLandHeavy = writeWav("land_heavy", synth(sr, 0.30f) { t ->
            val w = rngL2.nextFloat() * 2f - 1f
            lpL2 += (w - lpL2) * 0.32f
            val thud = sin(2 * PI * (128f * exp(-t * 15f) + 42f) * t) * exp(-t * 16f) * 0.85
            val slap = lpL2 * exp(-t * 28f) * 0.48f
            val reb = if (t > 0.064f) {
                val rt = t - 0.064f
                sin(2 * PI * (162f * exp(-rt * 22f) + 64f) * rt) * exp(-rt * 32f) * 0.32 +
                    lpL2 * exp(-rt * 55f) * 0.14
            } else 0.0
            softClip((thud + slap + reb).toFloat() * 0.90f)
        })

        // 9. Ramp launch (lip knock + rising pneumatic air lift)
        val rngJump = Random(97)
        var lpJump = 0f
        idRampLaunch = writeWav("ramp_launch", synth(sr, 0.28f) { t ->
            val w = rngJump.nextFloat() * 2f - 1f
            lpJump += (w - lpJump) * (0.08f + t * 0.8f).coerceAtMost(0.45f)
            val env = exp(-t * 8.5f) * (1f - exp(-t * 85f))
            val knock = sin(2 * PI * (190f * exp(-t * 25f) + 95f) * t) * exp(-t * 36f) * 0.38
            val lift = sin(2 * PI * (230f + t * 760f) * t) * env * 0.24
            val whoosh = lpJump * env * 0.45f
            softClip((knock + lift + whoosh).toFloat() * 0.82f)
        })

        // 10. Near-miss Doppler resonant sweep + harmonic zip (3 tightness tiers)
        idNearMiss = writeWav("near_miss_tight", ProceduralSynth.synthesizeNearMiss(sr, tightnessLevel = 0))
        idNearMissRazor = writeWav("near_miss_razor", ProceduralSynth.synthesizeNearMiss(sr, tightnessLevel = 1))
        idNearMissInsane = writeWav("near_miss_insane", ProceduralSynth.synthesizeNearMiss(sr, tightnessLevel = 2))

        // 10b. Escalating combo tier upgrade synth arpeggios / chord stingers (tiers 1..4)
        idComboTier1 = writeWav("combo_tier_1", ProceduralSynth.synthesizeComboTierUp(sr, tierLevel = 1))
        idComboTier2 = writeWav("combo_tier_2", ProceduralSynth.synthesizeComboTierUp(sr, tierLevel = 2))
        idComboTier3 = writeWav("combo_tier_3", ProceduralSynth.synthesizeComboTierUp(sr, tierLevel = 3))
        idComboTier4 = writeWav("combo_tier_4", ProceduralSynth.synthesizeComboTierUp(sr, tierLevel = 4))

        // 11. Fall abyss whoosh (rushing descending air + distant hollow boom)
        val rngFall = Random(127)
        var lpFall = 0f
        idFall = writeWav("fall_v2", synth(sr, 0.72f) { t ->
            val w = rngFall.nextFloat() * 2f - 1f
            lpFall += (w - lpFall) * (0.28f * exp(-t * 2.2f) + 0.04f)
            val env = (1f - t / 0.72f).coerceIn(0f, 1f) * (1f - exp(-t * 22f))
            val tone = sin(2 * PI * (290f * exp(-t * 3.0f) + 52f) * t) * env * 0.30
            val wind = lpFall * env * 0.58f
            softClip((tone + wind).toFloat() * 0.86f)
        })

        // 11b. Open sewer shaft drop (metallic rim scrape + hollow echoing shaft drop + distant splash)
        val rngSew = Random(139)
        var lpSew = 0f
        idSewerFall = writeWav("sewer_fall", synth(sr, 0.86f) { t ->
            val w = rngSew.nextFloat() * 2f - 1f
            lpSew += (w - lpSew) * (0.32f * exp(-t * 2.0f) + 0.06f)
            val rimClank = (sin(2 * PI * 365.0 * t) * 0.45 + sin(2 * PI * 612.0 * t) * 0.30) * exp(-t * 16f)
            val shaftEcho = sin(2 * PI * (240f * exp(-t * 2.4f) + 64f) * t) * (1f - exp(-t * 16f)) * exp(-t * 2.2f) * 0.36
            val splash = if (t > 0.44f) {
                val st = t - 0.44f
                lpSew * exp(-st * 6.5f) * 0.85 + sin(2 * PI * (180f * exp(-st * 9f) + 55f) * st) * exp(-st * 11f) * 0.48
            } else 0.0
            val wind = lpSew * (1f - t / 0.86f).coerceIn(0f, 1f) * 0.38
            softClip((rimClank + shaftEcho + splash + wind).toFloat() * 0.88f)
        })

        // 12. Start / hold boost tactile impulse
        idBoost = writeWav("boost_v2", synth(sr, 0.14f) { t ->
            val env = exp(-t * 24f) * (1f - exp(-t * 140f))
            val thump = sin(2 * PI * (120f + t * 280f) * t) * env * 0.38
            softClip(thump.toFloat() * 0.75f)
        })

        // 13. New record chord arpeggio (warm minimalist Cmaj9)
        idRecord = writeWav("record_v2", synth(sr, 0.68f) { t ->
            val n1 = sin(2 * PI * 523.25 * t) * exp(-t * 4.5f)
            val n2 = if (t >= 0.08f) sin(2 * PI * 659.25 * (t - 0.08f)) * exp(-(t - 0.08f) * 4.4f) else 0.0
            val n3 = if (t >= 0.16f) sin(2 * PI * 783.99 * (t - 0.16f)) * exp(-(t - 0.16f) * 4.2f) else 0.0
            val n4 = if (t >= 0.24f) sin(2 * PI * 987.77 * (t - 0.24f)) * exp(-(t - 0.24f) * 3.9f) else 0.0
            val n5 = if (t >= 0.32f) sin(2 * PI * 1174.66 * (t - 0.32f)) * exp(-(t - 0.32f) * 3.4f) else 0.0
            ((n1 + n2 + n3 + n4 + n5) * 0.24).toFloat()
        })

        // 14. Tactile ceramic UI click
        idUiClick = writeWav("ui_click", synth(sr, 0.055f) { t ->
            val env = exp(-t * 88f)
            val f = 780f * exp(-t * 36f) + 320f
            (sin(2 * PI * f * t) * env * 0.36).toFloat()
        })

        // 15. Minimalist soft ambient pad loop (warm Cadd9 drone)
        idAmbientLoop = writeWav("ambient_v2", synth(sr, 2.4f) { t ->
            val env = 0.84 + 0.16 * sin(2 * PI * (1.0 / 2.4) * t)
            val c3 = sin(2 * PI * 130.81 * t) * 0.32
            val g3 = sin(2 * PI * 196.00 * t) * 0.22
            val d4 = sin(2 * PI * 293.66 * t) * 0.12
            val e4 = sin(2 * PI * 329.63 * t) * 0.09
            val b3 = sin(2 * PI * 246.94 * t) * 0.07
            ((c3 + g3 + d4 + e4 + b3) * env * 0.15).toFloat()
        })
    }

    private fun synth(sr: Int, durationSec: Float, fn: (Float) -> Float): ShortArray {
        val count = (sr * durationSec).toInt()
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toFloat() / sr
            val v = fn(t).coerceIn(-1f, 1f)
            out[i] = (v * 32767f).toInt().toShort()
        }
        return out
    }

    private fun softClip(x: Float): Float = x / (1f + abs(x) * 0.55f)

    // --- Public Playback API ---

    fun playCrystal() {
        val gain = effectiveSfxGain()
        if (gain <= 0.001f || idCrystal == 0 || released) return
        val now = System.nanoTime()
        if (now - lastCrystalNano < 1_800_000_000L) {
            crystalCombo = (crystalCombo + 1).coerceAtMost(8)
        } else {
            crystalCombo = 0
        }
        lastCrystalNano = now
        val rate = (0.96f + crystalCombo * 0.065f + Random.nextFloat() * 0.02f).coerceIn(0.92f, 1.55f)
        val vol = (0.58f * gain).coerceIn(0f, 1f)
        soundPool.play(idCrystal, vol, vol, 2, 0, rate)
        if (idCrystalSparkle != 0) {
            val panSide = if (crystalCombo % 2 == 0) -0.25f else 0.25f
            val (panL, panR) = ProceduralSynth.computeStereoPanGains(panSide, spread = 0.28f)
            val sVol = ((0.26f + crystalCombo * 0.03f) * gain).coerceIn(0f, 1f)
            soundPool.play(
                idCrystalSparkle,
                (sVol * panL).coerceIn(0f, 1f),
                (sVol * panR).coerceIn(0f, 1f),
                2,
                0,
                (rate * 1.02f).coerceIn(0.95f, 1.62f),
            )
        }
    }

    fun playCurb(impactSpeed: Float = 2.0f, side: Float = 0f) {
        val gain = effectiveSfxGain()
        if (gain <= 0.001f || released) return
        val severity = (impactSpeed / 5.5f).coerceIn(0.18f, 1.0f)
        val pitch = 0.90f + Random.nextFloat() * 0.16f
        val (panL, panR) = ProceduralSynth.computeStereoPanGains(side, spread = 0.42f)
        if (severity < 0.48f) {
            if (idCurbSoft != 0) {
                val vol = ((0.34f + severity * 0.42f) * gain).coerceIn(0f, 1f)
                soundPool.play(idCurbSoft, vol * panL, vol * panR, 2, 0, pitch)
            }
        } else {
            if (idCurbHard != 0) {
                val vol = ((0.48f + severity * 0.46f) * gain).coerceIn(0f, 1f)
                soundPool.play(idCurbHard, vol * panL, vol * panR, 3, 0, pitch * 0.96f)
            }
            if (idSpinWobble != 0 && severity > 0.65f) {
                val wVol = (0.28f * severity * gain).coerceIn(0f, 1f)
                soundPool.play(idSpinWobble, wVol * panL, wVol * panR, 1, 0, 1.0f + Random.nextFloat() * 0.18f)
            }
            pendingRollImpulse = severity
        }
    }

    fun playCrash(
        rotatingBeam: Boolean = false,
        impactSpeed: Float = 12f,
        isBarrier: Boolean = false,
        side: Float = 0f,
    ) {
        val master = effectiveSfxGain()
        if (master <= 0.001f || released) return
        val gain = ((0.72f + (impactSpeed / 24f) * 0.28f).coerceIn(0.72f, 1.0f) * master).coerceIn(0f, 1f)
        val (panL, panR) = ProceduralSynth.computeStereoPanGains(side, spread = 0.34f)
        when {
            rotatingBeam && idBeamHit != 0 -> {
                soundPool.play(idBeamHit, gain * panL, gain * panR, 4, 0, 0.96f + Random.nextFloat() * 0.08f)
            }
            isBarrier && idBarrierHit != 0 -> {
                soundPool.play(idBarrierHit, gain * panL, gain * panR, 4, 0, 0.94f + Random.nextFloat() * 0.10f)
            }
            idWallCrash != 0 -> {
                soundPool.play(idWallCrash, gain * panL, gain * panR, 4, 0, 0.94f + Random.nextFloat() * 0.10f)
            }
        }
        if (impactSpeed >= 7.5f && idCeramicChip != 0) {
            val cVol = (gain * 0.50f).coerceIn(0f, 1f)
            soundPool.play(idCeramicChip, cVol * panL, cVol * panR, 3, 0, 0.92f + Random.nextFloat() * 0.16f)
        }
        if (idSpinWobble != 0) {
            val wVol = (gain * 0.56f).coerceIn(0f, 1f)
            soundPool.play(idSpinWobble, wVol * panL, wVol * panR, 2, 0, 0.92f + Random.nextFloat() * 0.2f)
        }
    }

    fun playPuddleSplash(speedRatio: Float) {
        val gain = effectiveSfxGain()
        if (gain <= 0.001f || idPuddleSplash == 0 || released) return
        val side = (Random.nextFloat() * 2f - 1f) * 0.55f
        val (panL, panR) = ProceduralSynth.computeStereoPanGains(side, spread = 0.35f)
        val vol = ((0.18f + speedRatio.coerceIn(0f, 1.1f) * 0.22f) * gain).coerceIn(0f, 1f)
        val rate = 0.90f + Random.nextFloat() * 0.26f
        soundPool.play(idPuddleSplash, vol * panL, vol * panR, 1, 0, rate)
    }

    fun playLanding(verticalSpeed: Float = 4.0f) {
        val gain = effectiveSfxGain()
        if (gain <= 0.001f || released) return
        val sev = (verticalSpeed / 9.0f).coerceIn(0.15f, 1.0f)
        val pitch = 0.92f + Random.nextFloat() * 0.14f
        if (sev < 0.46f) {
            if (idLandLight != 0) {
                val v = ((0.30f + sev * 0.45f) * gain).coerceIn(0f, 1f)
                soundPool.play(idLandLight, v, v, 2, 0, pitch)
            }
        } else {
            if (idLandHeavy != 0) {
                val v = ((0.48f + sev * 0.48f) * gain).coerceIn(0f, 1f)
                soundPool.play(idLandHeavy, v, v, 3, 0, pitch * 0.96f)
            }
        }
        pendingSeamStrength = (sev * 0.55f).coerceAtLeast(0.25f)
    }

    fun playJump() {
        val gain = effectiveSfxGain()
        if (gain <= 0.001f || idRampLaunch == 0 || released) return
        val vol = (0.54f * gain).coerceIn(0f, 1f)
        soundPool.play(idRampLaunch, vol, vol, 2, 0, 0.98f + Random.nextFloat() * 0.08f)
    }

    fun playNearMiss(comboTier: Int = 1, tightnessLevel: Int = 0, side: Float = 0f) {
        val gain = effectiveSfxGain()
        if (gain <= 0.001f || released) return
        val id = when (tightnessLevel.coerceIn(0, 2)) {
            2 -> if (idNearMissInsane != 0) idNearMissInsane else idNearMiss
            1 -> if (idNearMissRazor != 0) idNearMissRazor else idNearMiss
            else -> idNearMiss
        }
        if (id == 0) return
        val step = (comboTier - 1).coerceIn(0, 8)
        val baseVol = (0.48f + tightnessLevel.coerceIn(0, 2) * 0.07f + step * 0.024f) * gain
        val (panL, panR) = ProceduralSynth.computeStereoPanGains(side)
        val leftVol = (baseVol * panL).coerceIn(0f, 1f)
        val rightVol = (baseVol * panR).coerceIn(0f, 1f)
        val rate = (0.96f + step * 0.07f).coerceIn(0.92f, 1.56f)
        soundPool.play(id, leftVol, rightVol, 2, 0, rate)
    }

    fun playComboTierUpgrade(tierLevel: Int) {
        val gain = effectiveSfxGain()
        if (gain <= 0.001f || released) return
        val id = when (tierLevel.coerceIn(1, 4)) {
            4 -> idComboTier4
            3 -> idComboTier3
            2 -> idComboTier2
            else -> idComboTier1
        }
        if (id == 0) return
        val vol = ((0.46f + tierLevel.coerceIn(1, 4) * 0.07f) * gain).coerceIn(0f, 1f)
        soundPool.play(id, vol, vol, 3, 0, 1.0f)
    }

    fun playFall() {
        val gain = effectiveSfxGain()
        if (gain <= 0.001f || idFall == 0 || released) return
        val vol = (0.68f * gain).coerceIn(0f, 1f)
        soundPool.play(idFall, vol, vol, 3, 0, 1.0f)
    }

    fun playSewerFall() {
        val gain = effectiveSfxGain()
        if (gain <= 0.001f || released) return
        val id = if (idSewerFall != 0) idSewerFall else idFall
        val vol = (0.78f * gain).coerceIn(0f, 1f)
        if (id != 0) soundPool.play(id, vol, vol, 3, 0, 1.0f)
    }

    fun playNewRecord() {
        val gain = effectiveSfxGain()
        if (gain <= 0.001f || idRecord == 0 || released) return
        val vol = (0.72f * gain).coerceIn(0f, 1f)
        soundPool.play(idRecord, vol, vol, 3, 0, 1.0f)
    }

    fun playBoost() {
        val gain = effectiveSfxGain()
        if (gain <= 0.001f || idBoost == 0 || released) return
        val vol = (0.34f * gain).coerceIn(0f, 1f)
        soundPool.play(idBoost, vol, vol, 1, 0, 0.95f + Random.nextFloat() * 0.12f)
        pendingRollImpulse = 0.35f
    }

    fun playUiClick() {
        val gain = effectiveSfxGain()
        if (gain <= 0.001f || idUiClick == 0 || released) return
        val vol = (0.38f * gain).coerceIn(0f, 1f)
        soundPool.play(idUiClick, vol, vol, 1, 0, 0.96f + Random.nextFloat() * 0.08f)
    }

    fun playSfxPreview() {
        val gain = effectiveSfxGain()
        if (gain <= 0.001f || released) return
        val id = if (idCrystal != 0) idCrystal else idUiClick
        if (id != 0) {
            val vol = (0.48f * gain).coerceIn(0f, 1f)
            soundPool.play(id, vol, vol, 2, 0, 1.0f)
        }
    }

    fun triggerSlabSeam(speedRatio: Float) {
        if (effectiveSfxGain() <= 0.001f || !targetGrounded || speedRatio < 0.08f) return
        pendingSeamStrength = (0.28f + speedRatio * 0.72f).coerceIn(0.22f, 1.0f)
    }

    fun updateRollVelocity(
        speedRatio: Float,
        lateralRatio: Float,
        realSpeed: Float,
        grounded: Boolean,
        falling: Boolean,
        playing: Boolean,
        wetness: Float,
        roughness: Float,
    ) {
        targetSpeedRatio = speedRatio.coerceIn(0f, 1.15f)
        targetLateralRatio = lateralRatio.coerceIn(0f, 1.2f)
        targetBallSpeed = realSpeed.coerceAtLeast(0f)
        targetGrounded = grounded
        targetFalling = falling
        targetActive = playing
        targetWetness = wetness
        targetRoughness = roughness
    }

    private fun startAmbientIfReady() {
        synchronized(poolLock) {
            val gain = effectiveMusicGain()
            if (released || appPaused || gain <= 0.001f || idAmbientLoop == 0) return
            val vol = (AMBIENT_BASE_GAIN * gain).coerceIn(0f, 1f)
            if (ambientStreamId == 0) {
                ambientStreamId = soundPool.play(idAmbientLoop, vol, vol, 0, -1, 1.0f)
            } else {
                soundPool.setVolume(ambientStreamId, vol, vol)
            }
        }
    }

    private fun updateAmbientVolume() {
        synchronized(poolLock) {
            if (released) return
            val gain = effectiveMusicGain()
            if (gain <= 0.001f) {
                if (ambientStreamId != 0) {
                    soundPool.setVolume(ambientStreamId, 0f, 0f)
                }
                return
            }
            if (!appPaused && idAmbientLoop != 0) {
                val vol = (AMBIENT_BASE_GAIN * gain).coerceIn(0f, 1f)
                if (ambientStreamId == 0) {
                    ambientStreamId = soundPool.play(idAmbientLoop, vol, vol, 0, -1, 1.0f)
                } else {
                    soundPool.setVolume(ambientStreamId, vol, vol)
                }
            }
        }
    }

    private fun stopAmbient() {
        synchronized(poolLock) {
            if (ambientStreamId != 0) {
                soundPool.stop(ambientStreamId)
                ambientStreamId = 0
            }
        }
    }

    fun onPause() {
        appPaused = true
        targetActive = false
        targetFalling = false
        stopAmbient()
    }

    fun onResume() {
        appPaused = false
        if (effectiveMusicGain() > 0.001f) startAmbientIfReady()
    }

    fun release() {
        released = true
        appPaused = true
        targetActive = false
        targetFalling = false
        try {
            engineThread?.interrupt()
        } catch (_: Throwable) {
        }
        synchronized(poolLock) {
            stopAmbient()
            soundPool.release()
        }
    }

    companion object {
        const val AMBIENT_BASE_GAIN = 0.22f
        const val DEFAULT_RESTORE_VOLUME = 0.7f

        fun computeEffectiveGain(enabled: Boolean, volume: Float): Float =
            if (enabled) volume.coerceIn(0f, 1f) else 0f

        fun restoreVolumeOnUnmute(currentVolume: Float): Float =
            if (currentVolume <= 0.02f) DEFAULT_RESTORE_VOLUME else currentVolume.coerceIn(0f, 1f)
    }
}
