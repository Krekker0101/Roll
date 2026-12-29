package com.example.roll.city

import com.example.roll.world.TrackSegment
import kotlin.math.abs

/**
 * Deterministic object-pooled urban boulevard streamer.
 * Generates coherent city blocks, sidewalks, trees, street lamps, crosswalks,
 * traffic lights, bus stops, benches, parked cars, and distant skyline landmarks
 * progressively ahead of the player with zero per-frame allocations.
 */
class CityStreamer(poolCapacity: Int = 20) {
    private val slots = Array(poolCapacity) { CityRoadSegment() }
    private val slotBySegId = HashMap<Int, CityRoadSegment>(poolCapacity * 2)

    val landmarks = Array(CityLayoutConstants.MAX_LANDMARKS_AHEAD) { LandmarkModule() }
    private var lastLandmarkDistrict: CityDistrict? = null

    /**
     * Retrieves or populates the pooled CityRoadSegment matching [seg].
     * Reuses slots from recycled segments automatically with zero GC churn.
     */
    fun getOrBuild(seg: TrackSegment, activeMinSegId: Int): CityRoadSegment {
        val existing = slotBySegId[seg.id]
        if (existing != null && existing.boundSegmentId == seg.id) {
            return existing
        }

        // Recycle first free or expired slot
        val slot = acquireSlot(activeMinSegId)
        if (slot.boundSegmentId >= 0) {
            slotBySegId.remove(slot.boundSegmentId)
        }
        slot.reset()
        populateSegment(slot, seg)
        slotBySegId[seg.id] = slot
        return slot
    }

    /**
     * Updates the distant horizon skyline landmarks softly based on traveled distance.
     */
    fun updateLandmarks(distanceMeters: Float) {
        val district = CityDistrict.districtAt(distanceMeters)
        if (district == lastLandmarkDistrict) return
        lastLandmarkDistrict = district

        val next = CityDistrict.nextDistrict(district)
        for (i in landmarks.indices) {
            val lm = landmarks[i]
            lm.reset()
            lm.active = true
            val isRight = (i % 2 == 0)
            val useNext = (i >= 4)
            val d = if (useNext) next else district
            val h = hash(district.ordinal * 31 + i * 17 + 7)
            val r0 = hashUnit(h)
            val r1 = hashUnit(h * 1664525L + 1013904223L)

            lm.style = d.landmarkStyle
            lm.forwardOffset = 108f + i * 14f + r0 * 12f
            // Spread wide across the horizon so the center sky stays open and cinematic
            val spread = if (d.landmarkStyle == 4 && i == 0) {
                26f // Riverside bridge spans visibly along right waterfront
            } else {
                24f + (i % 3) * 18f + r1 * 12f
            }
            lm.lateralOffset = if (isRight) spread else -spread
            when (lm.style) {
                0 -> { lm.width = 14f + r0 * 5f; lm.depth = 14f + r1 * 4f; lm.height = 46f + r0 * 24f }
                1 -> { lm.width = 10f + r0 * 3f; lm.depth = 10f + r1 * 3f; lm.height = 38f + r0 * 14f }
                2 -> { lm.width = 16f + r0 * 4f; lm.depth = 16f + r1 * 4f; lm.height = 32f + r0 * 12f }
                3 -> { lm.width = 15f + r0 * 6f; lm.depth = 13f + r1 * 5f; lm.height = 54f + r0 * 28f }
                else -> { lm.width = 24f + r0 * 8f; lm.depth = 16f; lm.height = 24f + r1 * 14f }
            }
            val pal = d.facadePalette[i % d.facadePalette.size]
            lm.baseColor[0] = pal[0]; lm.baseColor[1] = pal[1]; lm.baseColor[2] = pal[2]
            lm.accentColor[0] = d.accentColor[0]; lm.accentColor[1] = d.accentColor[1]; lm.accentColor[2] = d.accentColor[2]
        }
    }

    fun reset() {
        slotBySegId.clear()
        for (i in slots.indices) slots[i].reset()
        lastLandmarkDistrict = null
        updateLandmarks(0f)
    }

    private fun acquireSlot(activeMinSegId: Int): CityRoadSegment {
        // 1. Prefer unused slot
        for (i in slots.indices) {
            if (slots[i].boundSegmentId < 0) return slots[i]
        }
        // 2. Otherwise recycle oldest segment behind active window
        var oldest = slots[0]
        for (i in 1 until slots.size) {
            if (slots[i].boundSegmentId < oldest.boundSegmentId) {
                oldest = slots[i]
            }
        }
        if (oldest.boundSegmentId < activeMinSegId) return oldest
        return oldest
    }

    private fun populateSegment(city: CityRoadSegment, seg: TrackSegment) {
        city.boundSegmentId = seg.id
        val midDist = seg.startDistance + seg.length * 0.5f
        val dA = CityDistrict.districtAt(midDist)
        val dB = CityDistrict.nextDistrict(dA)
        val blend = CityDistrict.transitionWeight(midDist)

        city.district = dA
        city.secondaryDistrict = dB
        city.districtBlend = blend
        city.roadHalfWidth = CityLayoutConstants.BOULEVARD_HALF_WIDTH

        // Sidewalk + optional waterfront river in Riverside district
        val sw = city.sidewalk
        sw.hasLeftSidewalk = true
        sw.hasRightSidewalk = true
        sw.hasRiverRight = (dA.riverSide == 1) || (dB.riverSide == 1 && blend > 0.45f)
        sw.hasRiverLeft = (dA.riverSide == -1) || (dB.riverSide == -1 && blend > 0.45f)
        for (c in 0..2) {
            sw.concreteTint[c] = dA.sidewalkTint[c] + (dB.sidewalkTint[c] - dA.sidewalkTint[c]) * blend
            sw.foliageTint[c] = dA.foliageColor[c] + (dB.foliageColor[c] - dA.foliageColor[c]) * blend
        }

        // Crosswalk + traffic lights at every 2nd segment (clean boulevard rhythm)
        val isIntersection = (seg.id % 2 == 0) && seg.id >= 0
        city.hasCrosswalk = isIntersection
        city.crosswalkS = 2.8f

        var rngState = hash(seg.id * 9187 + 1337)
        fun nextRand(): Float {
            rngState = (rngState * 1664525L + 1013904223L) and 0x7FFFFFFFL
            return (rngState and 0xFFFFL) / 65535f
        }

        // 1. Buildings (left & right blocks, spacious setback >= 12.6m, omitted on Riverside waterfront side)
        for (sideIdx in 0..1) {
            val side = if (sideIdx == 0) -1f else 1f
            val isWaterfront = (side > 0f && sw.hasRiverRight) || (side < 0f && sw.hasRiverLeft)
            if (isWaterfront) continue

            val blockCount = if (seg.length >= 21f && nextRand() > 0.25f) 2 else 1
            val slotLen = seg.length / blockCount
            for (b in 0 until blockCount) {
                if (city.buildingCount >= CityRoadSegment.MAX_BUILDINGS) break
                val distChoice = if (nextRand() < blend) dB else dA
                val bMod = city.buildings[city.buildingCount++]
                bMod.reset()
                bMod.active = true
                bMod.side = side
                bMod.districtCode = distChoice.ordinal
                bMod.s = (b + 0.5f) * slotLen
                bMod.length = (slotLen - (1.8f + nextRand() * 2.4f)).coerceIn(7.0f, 15.5f)
                bMod.width = 8.0f + nextRand() * 4.5f

                // Keep front facade face strictly >= MIN_BUILDING_SETBACK from road centerline
                val setback = (distChoice.setbackMin + nextRand() * (distChoice.setbackMax - distChoice.setbackMin))
                    .coerceAtLeast(CityLayoutConstants.MIN_BUILDING_SETBACK)
                bMod.lateral = setback + bMod.width * 0.5f

                val floorRange = (distChoice.maxFloors - distChoice.minFloors).coerceAtLeast(1)
                bMod.floors = distChoice.minFloors + (nextRand() * (floorRange + 0.99f)).toInt().coerceIn(0, floorRange)
                val floorH = if (distChoice == CityDistrict.OLD_TOWN) 3.45f else 3.25f
                bMod.height = 1.4f + bMod.floors * floorH // extra ground-floor retail clearance
                bMod.roofStyle = when (distChoice) {
                    CityDistrict.OLD_TOWN -> if (nextRand() < 0.65f) 2 else 0
                    CityDistrict.RESIDENTIAL -> if (nextRand() < 0.45f) 2 else 1
                    CityDistrict.BUSINESS_DISTRICT -> if (nextRand() < 0.70f) 1 else 0
                    else -> if (nextRand() < 0.40f) 1 else 0
                }
                bMod.windowDensity = 0.85f + nextRand() * 0.3f

                val pal = distChoice.facadePalette[(seg.id + b + sideIdx) % distChoice.facadePalette.size]
                val tone = 0.90f + nextRand() * 0.18f
                bMod.baseColor[0] = (pal[0] * tone).coerceIn(0.18f, 0.92f)
                bMod.baseColor[1] = (pal[1] * tone).coerceIn(0.18f, 0.92f)
                bMod.baseColor[2] = (pal[2] * tone).coerceIn(0.18f, 0.92f)
                bMod.accentColor[0] = distChoice.accentColor[0]
                bMod.accentColor[1] = distChoice.accentColor[1]
                bMod.accentColor[2] = distChoice.accentColor[2]

                // Ground-floor storefronts & awnings on ~75% of street-facing buildings
                if (nextRand() < 0.78f) {
                    val sf = bMod.storefront
                    sf.active = true
                    sf.awningHeight = 3.2f
                    sf.awningDepth = 1.35f + nextRand() * 0.35f
                    val aw = distChoice.awningPalette[(seg.id + b + sideIdx) % distChoice.awningPalette.size]
                    sf.awningColor[0] = aw[0]; sf.awningColor[1] = aw[1]; sf.awningColor[2] = aw[2]
                    sf.glowAmount = 0.30f + nextRand() * 0.25f
                }
            }
        }

        // 2. Boulevard Trees (planted cleanly in sidewalk verges away from crosswalks)
        for (sideIdx in 0..1) {
            val side = if (sideIdx == 0) -1f else 1f
            val count = 2
            for (t in 0 until count) {
                if (city.treeCount >= CityRoadSegment.MAX_TREES) break
                if (nextRand() > dA.treeDensity) continue
                val tree = city.trees[city.treeCount++]
                tree.reset()
                tree.active = true
                tree.side = side
                tree.s = (if (isIntersection) 7.0f else 4.2f) + t * (seg.length * 0.44f)
                if (tree.s > seg.length - 2.4f) tree.s = seg.length - 2.4f
                tree.lateral = CityLayoutConstants.TREE_LINE_LATERAL + (nextRand() - 0.5f) * 0.30f
                tree.trunkHeight = 2.4f + nextRand() * 0.8f
                tree.canopyRadius = 1.35f + nextRand() * 0.45f
                tree.canopyHeight = 2.0f + nextRand() * 0.6f
                tree.swayPhase = nextRand() * 6.283f
                val v = 0.88f + nextRand() * 0.26f
                tree.foliageColor[0] = (sw.foliageTint[0] * v).coerceIn(0.10f, 0.45f)
                tree.foliageColor[1] = (sw.foliageTint[1] * v).coerceIn(0.18f, 0.58f)
                tree.foliageColor[2] = (sw.foliageTint[2] * v).coerceIn(0.08f, 0.36f)
            }
        }

        // 3. Street Lamps along both curbs
        for (sideIdx in 0..1) {
            val side = if (sideIdx == 0) -1f else 1f
            val lampS = if (sideIdx == 0) seg.length * 0.32f else seg.length * 0.72f
            if (city.lampCount < CityRoadSegment.MAX_LAMPS) {
                val lamp = city.lamps[city.lampCount++]
                lamp.reset()
                lamp.active = true
                lamp.side = side
                lamp.s = lampS
                lamp.lateral = CityLayoutConstants.LAMP_LATERAL
                lamp.poleHeight = if (dA == CityDistrict.OLD_TOWN) 4.6f else 5.4f
                lamp.armLength = if (dA == CityDistrict.OLD_TOWN) 0.8f else 1.55f
                lamp.isDoubleArm = (dA == CityDistrict.BUSINESS_DISTRICT)
                lamp.lightColor[0] = dA.lampColor[0]
                lamp.lightColor[1] = dA.lampColor[1]
                lamp.lightColor[2] = dA.lampColor[2]
            }
        }

        // 4. Traffic Lights at pedestrian crossings
        if (isIntersection) {
            for (sideIdx in 0..1) {
                if (city.trafficLightCount >= CityRoadSegment.MAX_TRAFFIC_LIGHTS) break
                val tl = city.trafficLights[city.trafficLightCount++]
                tl.reset()
                tl.active = true
                tl.side = if (sideIdx == 0) -1f else 1f
                tl.s = city.crosswalkS - 0.6f
                tl.lateral = CityLayoutConstants.LAMP_LATERAL
                tl.poleHeight = 5.1f
                tl.armLength = 2.6f
                tl.phaseOffset = (seg.id * 1.3f) % 10f
            }
        }

        // 5. Parked Vehicles neatly inside outer boulevard parking bays (strictly outside playable lane)
        for (sideIdx in 0..1) {
            val side = if (sideIdx == 0) -1f else 1f
            // Avoid parking right on top of a crosswalk
            val sMin = if (isIntersection) 8.2f else 4.5f
            val sMax = seg.length - 4.2f
            if (sMax <= sMin) continue
            if (nextRand() < dA.carDensity && city.parkedCarCount < CityRoadSegment.MAX_CARS) {
                val car = city.parkedCars[city.parkedCarCount++]
                car.reset()
                car.active = true
                car.side = side
                car.s = sMin + nextRand() * (sMax - sMin)
                car.lateral = CityLayoutConstants.PARKING_LANE_LATERAL
                car.facingSign = if (side > 0f) 1f else -1f
                car.isSuv = nextRand() < 0.36f
                car.width = if (car.isSuv) 1.90f else 1.76f
                car.length = if (car.isSuv) 4.40f else 4.05f
                car.height = if (car.isSuv) 1.66f else 1.38f
                val col = CAR_COLORS[(seg.id * 3 + sideIdx + (nextRand() * 3).toInt()) % CAR_COLORS.size]
                car.bodyColor[0] = col[0]; car.bodyColor[1] = col[1]; car.bodyColor[2] = col[2]
            }
        }

        // 6. Bus stop shelters & park benches along sidewalks
        if (seg.id % 3 == 1 && city.furnitureCount < CityRoadSegment.MAX_FURNITURE) {
            val busSide = if (seg.id % 2 == 0) -1f else 1f
            val furn = city.furniture[city.furnitureCount++]
            furn.reset()
            furn.active = true
            furn.side = busSide
            furn.s = seg.length * 0.52f
            furn.lateral = 8.9f
            furn.isBusStop = true
            furn.accentColor[0] = dA.accentColor[0]
            furn.accentColor[1] = dA.accentColor[1]
            furn.accentColor[2] = dA.accentColor[2]
        } else if (nextRand() < 0.55f && city.furnitureCount < CityRoadSegment.MAX_FURNITURE) {
            val benchSide = if (sw.hasRiverRight) 1f else if (nextRand() < 0.5f) -1f else 1f
            val furn = city.furniture[city.furnitureCount++]
            furn.reset()
            furn.active = true
            furn.side = benchSide
            furn.s = seg.length * 0.54f
            furn.lateral = 9.0f
            furn.isBusStop = false
            furn.accentColor[0] = 0.42f; furn.accentColor[1] = 0.28f; furn.accentColor[2] = 0.17f
        }
    }

    private fun hash(n: Int): Long {
        var x = n.toLong() * 374761393L
        x = (x xor (x shr 13)) * 1274126177L
        return abs(x xor (x shr 16))
    }

    private fun hashUnit(h: Long): Float = (abs(h) and 0xFFFFL) / 65535f

    companion object {
        private val CAR_COLORS = arrayOf(
            floatArrayOf(0.76f, 0.78f, 0.80f), // silver
            floatArrayOf(0.18f, 0.22f, 0.28f), // slate navy
            floatArrayOf(0.58f, 0.16f, 0.16f), // burgundy
            floatArrayOf(0.84f, 0.85f, 0.84f), // pearl white
            floatArrayOf(0.24f, 0.34f, 0.42f), // steel blue
            floatArrayOf(0.32f, 0.34f, 0.36f), // charcoal
            floatArrayOf(0.42f, 0.38f, 0.30f), // champagne
        )
    }
}
