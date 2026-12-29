package com.example.roll.world

import com.example.roll.core.GameConfig
import com.example.roll.core.TrackModifier
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/**
 * Seeded procedural infinite track generator using object pooling.
 * Generates modular, pre-validated segments far ahead of the ball and recycles old ones behind camera.
 */
class TrackGenerator(seed: Long = GameConfig.DEFAULT_SEED) {
    private val pool = ArrayDeque<TrackSegment>(GameConfig.MAX_ACTIVE_SEGMENTS + 4)
    val activeSegments = ArrayList<TrackSegment>(GameConfig.MAX_ACTIVE_SEGMENTS + 4)
    private val difficulty = DifficultyManager()
    private var rng = Random(seed)

    private var nextSegmentId = 0
    private var tailX = 0f
    private var tailY = 0f
    private var tailZ = -6f
    private var tailYaw = 0f
    private var tailWidth = GameConfig.ROAD_WIDTH_STANDARD
    private var tailDistance = 0f
    private var lastCurveSign = 1f
    var activeModifiers: Set<TrackModifier> = emptySet()
        private set

    init {
        for (i in 0 until GameConfig.MAX_ACTIVE_SEGMENTS + 4) {
            pool.addLast(TrackSegment())
        }
    }

    fun reset(
        seed: Long = GameConfig.DEFAULT_SEED,
        drawDistance: Float = 104f,
        modifiers: Set<TrackModifier> = emptySet(),
    ) {
        while (activeSegments.isNotEmpty()) {
            pool.addLast(activeSegments.removeAt(activeSegments.size - 1))
        }
        activeModifiers = modifiers
        difficulty.reset(modifiers)
        rng = Random(seed)
        nextSegmentId = 0
        tailX = 0f
        tailY = 0f
        tailZ = -6f
        tailYaw = 0f
        tailWidth = GameConfig.ROAD_WIDTH_STANDARD
        tailDistance = 0f
        lastCurveSign = if (rng.nextBoolean()) 1f else -1f

        // Always start with two welcoming straight runway segments
        appendSegment(SegmentType.STRAIGHT, forcedLength = 24f, isIntro = true)
        appendSegment(SegmentType.REWARD, forcedLength = 22f, isIntro = true)
        ensureAhead(0f, drawDistance)
    }

    fun speedCapAt(distance: Float): Float = difficulty.speedCapForDistance(distance)

    fun ensureAhead(ballDistance: Float, drawDistance: Float) {
        val targetDist = ballDistance + drawDistance
        while (tailDistance < targetDist && pool.isNotEmpty()) {
            val type = difficulty.pickNextSegmentType(tailDistance, rng)
            appendSegment(type, forcedLength = null, isIntro = false)
        }
    }

    fun recycleBehind(ballDistance: Float) {
        while (activeSegments.size > 2) {
            val first = activeSegments[0]
            if (first.startDistance + first.length < ballDistance - GameConfig.TRACK_DESPAWN_BEHIND) {
                activeSegments.removeAt(0)
                first.clearContents()
                pool.addLast(first)
            } else {
                break
            }
        }
    }

    fun updateDynamicObjects(timeSec: Float) {
        for (i in 0 until activeSegments.size) {
            activeSegments[i].updateDynamicObjects(timeSec)
        }
    }

    private fun acquireSegment(): TrackSegment {
        return if (pool.isNotEmpty()) pool.removeFirst() else TrackSegment()
    }

    private fun appendSegment(requestedType: SegmentType, forcedLength: Float?, isIntro: Boolean) {
        val seg = acquireSegment()
        seg.clearContents()
        seg.id = nextSegmentId++
        seg.startX = tailX
        seg.startY = tailY
        seg.startZ = tailZ
        seg.startYaw = tailYaw
        seg.startDistance = tailDistance
        seg.startWidth = tailWidth
        seg.deckTintIndex = ((tailDistance / 200f).toInt()) % 3

        val len = forcedLength ?: (GameConfig.SEGMENT_LENGTH_MIN +
            rng.nextFloat() * (GameConfig.SEGMENT_LENGTH_MAX - GameConfig.SEGMENT_LENGTH_MIN))
        seg.length = len

        val speedScale = difficulty.obstacleSpeedScale(tailDistance)
        configureSegment(seg, requestedType, speedScale, isIntro)
        if (!isIntro) {
            if (activeModifiers.contains(TrackModifier.NARROW_RIDGE)) {
                seg.endWidth = (seg.endWidth * 0.80f).coerceAtLeast(GameConfig.ROAD_WIDTH_VERY_NARROW)
            }
            if (activeModifiers.contains(TrackModifier.NO_CURBS)) {
                seg.curbLeft = CurbType.NONE
                seg.curbRight = CurbType.NONE
            }
        }
        seg.buildCenterline()

        // Validate reachability; fallback safely to a clean straight segment
        if (!TrackValidator.validateSegment(seg)) {
            seg.clearContents()
            seg.type = SegmentType.STRAIGHT
            seg.yawDelta = 0f
            seg.slopeDeltaY = 0f
            seg.endWidth = if (activeModifiers.contains(TrackModifier.NARROW_RIDGE) && !isIntro) {
                (GameConfig.ROAD_WIDTH_STANDARD * 0.80f).coerceAtLeast(GameConfig.ROAD_WIDTH_VERY_NARROW)
            } else {
                GameConfig.ROAD_WIDTH_STANDARD
            }
            val noCurb = activeModifiers.contains(TrackModifier.NO_CURBS) && !isIntro
            seg.curbLeft = if (noCurb) CurbType.NONE else CurbType.LOW
            seg.curbRight = if (noCurb) CurbType.NONE else CurbType.LOW
            seg.buildCenterline()
        }

        tailX = seg.endX
        tailY = seg.endY
        tailZ = seg.endZ
        tailYaw = seg.endYaw
        tailWidth = seg.endWidth
        tailDistance += seg.length
        activeSegments.add(seg)
    }

    private fun configureSegment(seg: TrackSegment, type: SegmentType, speedScale: Float, isIntro: Boolean) {
        seg.type = type
        seg.yawDelta = 0f
        seg.slopeDeltaY = 0f
        seg.endWidth = GameConfig.ROAD_WIDTH_STANDARD
        seg.curbLeft = CurbType.LOW
        seg.curbRight = CurbType.LOW

        val len = seg.length

        when (type) {
            SegmentType.STRAIGHT -> {
                seg.curbLeft = if (isIntro || tailDistance < 120f) CurbType.LOW else CurbType.LOW
                seg.curbRight = CurbType.LOW
                if (!isIntro && tailDistance > 60f) {
                    // Add gentle welcoming side block after tutorial
                    val side = if (rng.nextBoolean()) 1f else -1f
                    seg.addObstacle()?.apply {
                        this.type = ObstacleType.STATIC_BLOCK
                        s = len * 0.56f
                        width = 1.25f
                        height = 0.85f
                        length = 0.85f
                        baseLateral = side * (seg.startWidth * 0.5f - width * 0.5f - 0.15f)
                        isDangerRed = false
                    }
                    // Safe crystal line on opposite side
                    placeCrystalLine(seg, len * 0.38f, len * 0.72f, -side * 0.9f, 3)
                } else if (isIntro && seg.id == 0) {
                    placeCrystalLine(seg, 13f, 20f, 0f, 3)
                }
            }

            SegmentType.RECOVERY -> {
                seg.endWidth = GameConfig.ROAD_WIDTH_STANDARD
                seg.curbLeft = CurbType.HIGH
                seg.curbRight = CurbType.HIGH
                // Gently unwind yaw back toward straight horizon
                seg.yawDelta = (-seg.startYaw * 0.55f).coerceIn(-0.24f, 0.24f)
                placeCrystalLine(seg, 5f, len - 5f, 0f, 4)
            }

            SegmentType.REWARD -> {
                seg.endWidth = GameConfig.ROAD_WIDTH_STANDARD
                seg.curbLeft = CurbType.LOW
                seg.curbRight = CurbType.LOW
                val amp = if (rng.nextBoolean()) 1.05f else -1.05f
                val count = 6
                for (i in 0 until count) {
                    val t = i.toFloat() / (count - 1)
                    val s = 4f + t * (len - 8f)
                    val lat = sin(t * 3.14159f) * amp
                    seg.addCrystal(s, lat, phase = i * 0.45f)
                }
                // Showcase a realistic pit/sewer safely on the opposite side of the intro curve
                if (isIntro) {
                    seg.addObstacle()?.apply {
                        this.type = ObstacleType.PIT
                        s = len * 0.56f
                        width = 1.50f
                        length = 1.50f
                        height = 0f
                        baseLateral = -amp * 1.15f
                    }
                }
            }

            SegmentType.NARROW -> {
                val targetW = if (tailDistance > 500f && rng.nextFloat() < 0.42f) {
                    GameConfig.ROAD_WIDTH_VERY_NARROW
                } else {
                    GameConfig.ROAD_WIDTH_NARROW
                }
                seg.endWidth = targetW
                val noCurb = tailDistance > 360f && rng.nextFloat() < 0.45f
                seg.curbLeft = if (noCurb) CurbType.NONE else CurbType.LOW
                seg.curbRight = if (noCurb) CurbType.NONE else CurbType.LOW
                // Center crystal reward tempting tight balance
                placeCrystalLine(seg, len * 0.3f, len * 0.78f, 0f, 4)
            }

            SegmentType.CURVED -> {
                val magnitude = 0.20f + rng.nextFloat() * 0.14f
                var delta = -lastCurveSign * magnitude
                if (!TrackValidator.isYawCompatible(seg.startYaw, delta)) {
                    delta = -delta
                    if (!TrackValidator.isYawCompatible(seg.startYaw, delta)) {
                        delta = -seg.startYaw * 0.65f
                    }
                }
                lastCurveSign = if (delta >= 0f) 1f else -1f
                seg.yawDelta = delta
                seg.endWidth = GameConfig.ROAD_WIDTH_STANDARD
                // Slight slope adds pleasing 3D depth on turns
                seg.slopeDeltaY = if (rng.nextBoolean()) 0.7f else -0.55f
                seg.curbLeft = if (delta > 0f) CurbType.HIGH else CurbType.LOW
                seg.curbRight = if (delta < 0f) CurbType.HIGH else CurbType.LOW
                // Crystals follow apex of curve
                val apexSide = -lastCurveSign * 0.8f
                placeCrystalLine(seg, 5f, len - 5f, apexSide, 5)
                if (tailDistance > 420f) {
                    seg.addObstacle()?.apply {
                        this.type = ObstacleType.STATIC_BLOCK
                        s = len * 0.55f
                        width = 1.15f
                        height = 0.85f
                        length = 0.85f
                        baseLateral = lastCurveSign * 1.1f
                        isDangerRed = false
                    }
                }
            }

            SegmentType.OBSTACLE -> {
                seg.endWidth = GameConfig.ROAD_WIDTH_STANDARD
                seg.curbLeft = CurbType.LOW
                seg.curbRight = CurbType.LOW
                val pattern = rng.nextInt(3)
                when (pattern) {
                    0 -> {
                        // Slalom pair with ample reaction gap
                        val side1 = if (rng.nextBoolean()) -1f else 1f
                        seg.addObstacle()?.apply {
                            this.type = ObstacleType.STATIC_BLOCK
                            s = len * 0.34f
                            width = 1.55f
                            height = 0.92f
                            length = 0.9f
                            baseLateral = side1 * 1.05f
                            isDangerRed = false
                        }
                        seg.addObstacle()?.apply {
                            this.type = ObstacleType.STATIC_BLOCK
                            s = len * 0.72f
                            width = 1.55f
                            height = 0.92f
                            length = 0.9f
                            baseLateral = -side1 * 1.05f
                            isDangerRed = true
                        }
                        seg.addCrystal(len * 0.34f, -side1 * 1.15f)
                        seg.addCrystal(len * 0.72f, side1 * 1.15f)
                    }
                    1 -> {
                        // Center divider block with dual side lanes
                        seg.addObstacle()?.apply {
                            this.type = ObstacleType.STATIC_BLOCK
                            s = len * 0.50f
                            width = 1.35f
                            height = 1.05f
                            length = 1.1f
                            baseLateral = 0f
                            isDangerRed = false
                        }
                        placeCrystalLine(seg, len * 0.30f, len * 0.70f, -1.35f, 3)
                        placeCrystalLine(seg, len * 0.30f, len * 0.70f, 1.35f, 3)
                    }
                    else -> {
                        // Low rotating beam
                        seg.addObstacle()?.apply {
                            this.type = ObstacleType.ROTATING_BEAM
                            s = len * 0.54f
                            width = 2.65f
                            height = 0.62f
                            length = 0.42f
                            baseLateral = 0f
                            rotSpeed = (if (rng.nextBoolean()) 1f else -1f) * (1.25f * speedScale)
                            phase = rng.nextFloat() * 3.14f
                            isDangerRed = true
                        }
                        seg.addCrystal(len * 0.25f, 0f)
                        seg.addCrystal(len * 0.80f, 0f)
                    }
                }
            }

            SegmentType.PIT -> {
                seg.endWidth = GameConfig.ROAD_WIDTH_STANDARD
                seg.curbLeft = CurbType.LOW
                seg.curbRight = CurbType.LOW
                val pattern = rng.nextInt(3)
                when (pattern) {
                    0 -> {
                        // Single realistic large pothole / open sewer shaft on one side
                        val side = if (rng.nextBoolean()) -1f else 1f
                        seg.addObstacle()?.apply {
                            this.type = ObstacleType.PIT
                            s = len * 0.52f
                            width = 1.75f
                            length = 1.85f
                            height = 0f
                            baseLateral = side * 0.92f
                        }
                        placeCrystalLine(seg, len * 0.28f, len * 0.76f, -side * 1.25f, 4)
                    }
                    1 -> {
                        // Staggered slalom pair of road sinkholes / sewer manholes
                        val s1 = if (rng.nextBoolean()) -1f else 1f
                        seg.addObstacle()?.apply {
                            this.type = ObstacleType.PIT
                            s = len * 0.34f
                            width = 1.48f
                            length = 1.48f
                            height = 0f
                            baseLateral = s1 * 1.05f
                        }
                        seg.addObstacle()?.apply {
                            this.type = ObstacleType.PIT
                            s = len * 0.72f
                            width = 1.48f
                            length = 1.48f
                            height = 0f
                            baseLateral = -s1 * 1.05f
                        }
                        seg.addCrystal(len * 0.34f, -s1 * 1.20f)
                        seg.addCrystal(len * 0.72f, s1 * 1.20f)
                    }
                    else -> {
                        // Centered circular manhole / chasm with dual safe side lanes
                        seg.addObstacle()?.apply {
                            this.type = ObstacleType.PIT
                            s = len * 0.50f
                            width = 1.56f
                            length = 1.56f
                            height = 0f
                            baseLateral = 0f
                        }
                        placeCrystalLine(seg, len * 0.28f, len * 0.74f, -1.42f, 3)
                        placeCrystalLine(seg, len * 0.28f, len * 0.74f, 1.42f, 3)
                    }
                }
            }

            SegmentType.MOVING -> {
                seg.endWidth = GameConfig.ROAD_WIDTH_STANDARD
                seg.curbLeft = CurbType.LOW
                seg.curbRight = CurbType.LOW
                val half = seg.startWidth * 0.5f
                seg.addObstacle()?.apply {
                    this.type = ObstacleType.MOVING_BARRIER
                    s = len * 0.35f
                    width = 1.65f
                    height = 0.88f
                    length = 0.68f
                    baseLateral = 0f
                    moveRange = (half - width * 0.5f - 0.16f).coerceAtLeast(0.6f)
                    moveSpeed = 1.55f * speedScale
                    phase = rng.nextFloat() * 6.28f
                    isDangerRed = true
                }
                if (rng.nextFloat() < 0.72f) {
                    seg.addObstacle()?.apply {
                        this.type = ObstacleType.MOVING_BLOCK
                        s = len * 0.74f
                        width = 1.25f
                        height = 0.95f
                        length = 0.95f
                        baseLateral = 0f
                        moveRange = (half - width * 0.5f - 0.16f).coerceAtLeast(0.7f)
                        moveSpeed = 1.95f * speedScale
                        phase = rng.nextFloat() * 6.28f + 1.8f
                        isDangerRed = false
                    }
                }
                placeCrystalLine(seg, len * 0.52f, len * 0.58f, 0f, 2)
            }

            SegmentType.GAP -> {
                seg.endWidth = GameConfig.ROAD_WIDTH_STANDARD
                seg.curbLeft = CurbType.NONE
                seg.curbRight = CurbType.NONE
                val rampS = len * 0.42f
                val rampLen = 3.2f
                val rampH = 1.10f
                val gapLen = 3.2f + ((tailDistance - 350f) / 1500f).coerceIn(0f, 1.2f)
                seg.hasGap = true
                seg.gapStartS = rampS + rampLen * 0.5f + 0.1f
                seg.gapEndS = seg.gapStartS + gapLen

                seg.addObstacle()?.apply {
                    this.type = ObstacleType.RAMP
                    s = rampS
                    width = seg.startWidth * 0.88f
                    height = rampH
                    length = rampLen
                    baseLateral = 0f
                    isDangerRed = false
                }
                // Reward arc soaring above the gap
                val midGap = (seg.gapStartS + seg.gapEndS) * 0.5f
                seg.addCrystal(midGap - 1.1f, 0f, heightOffset = 1.2f)
                seg.addCrystal(midGap, 0f, heightOffset = 1.55f)
                seg.addCrystal(midGap + 1.1f, 0f, heightOffset = 1.2f)
            }

            SegmentType.CHALLENGE -> {
                seg.endWidth = GameConfig.ROAD_WIDTH_NARROW + 0.3f
                seg.curbLeft = CurbType.LOW
                seg.curbRight = CurbType.LOW
                val s1 = if (rng.nextBoolean()) -1f else 1f
                seg.addObstacle()?.apply {
                    this.type = ObstacleType.STATIC_BLOCK
                    s = len * 0.25f
                    width = 1.45f
                    height = 0.95f
                    length = 0.85f
                    baseLateral = s1 * 1.1f
                    isDangerRed = false
                }
                seg.addObstacle()?.apply {
                    this.type = ObstacleType.MOVING_BARRIER
                    s = len * 0.56f
                    width = 1.45f
                    height = 0.85f
                    length = 0.65f
                    baseLateral = 0f
                    moveRange = 0.95f
                    moveSpeed = 1.85f * speedScale
                    phase = rng.nextFloat() * 6.28f
                    isDangerRed = true
                }
                seg.addObstacle()?.apply {
                    this.type = ObstacleType.ROTATING_BEAM
                    s = len * 0.84f
                    width = 2.4f
                    height = 0.6f
                    length = 0.42f
                    baseLateral = 0f
                    rotSpeed = (if (rng.nextBoolean()) 1f else -1f) * (1.55f * speedScale)
                    phase = rng.nextFloat() * 3.14f
                    isDangerRed = true
                }
                seg.addCrystal(len * 0.25f, -s1 * 1.2f)
                seg.addCrystal(len * 0.56f, 0f, heightOffset = 0.15f)
                seg.addCrystal(len * 0.94f, 0f)
            }
        }
    }

    private fun placeCrystalLine(seg: TrackSegment, startS: Float, endS: Float, lateral: Float, count: Int) {
        if (count <= 0) return
        val step = if (count == 1) 0f else (endS - startS) / (count - 1)
        for (i in 0 until count) {
            seg.addCrystal(startS + step * i, lateral, phase = i * 0.5f)
        }
    }

    fun findSegmentAtDistance(distance: Float): TrackSegment? {
        for (i in 0 until activeSegments.size) {
            val s = activeSegments[i]
            if (distance >= s.startDistance && distance <= s.startDistance + s.length) {
                return s
            }
        }
        return activeSegments.lastOrNull()
    }
}
