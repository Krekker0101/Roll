package com.example.roll.city

/**
 * Five visually distinct urban districts arranged in a continuous 2000m loop.
 * District progression is driven strictly by traveled distance and operates independently
 * of the 2400m dynamic WeatherManager cycle.
 */
enum class CityDistrict(
    val id: String,
    val displayName: String,
    val startMeters: Float,
    val endMeters: Float,
    val minFloors: Int,
    val maxFloors: Int,
    val setbackMin: Float,
    val setbackMax: Float,
    val treeDensity: Float,
    val carDensity: Float,
    val riverSide: Int, // 0 = both sides urban, 1 = right side waterfront, -1 = left side waterfront
    val facadePalette: Array<FloatArray>,
    val accentColor: FloatArray,
    val awningPalette: Array<FloatArray>,
    val sidewalkTint: FloatArray,
    val foliageColor: FloatArray,
    val lampColor: FloatArray,
    val landmarkStyle: Int, // 0=spire, 1=clock tower, 2=dome, 3=glass supertall, 4=arched bridge
) {
    DOWNTOWN(
        id = "downtown",
        displayName = "DOWNTOWN",
        startMeters = 0f,
        endMeters = 400f,
        minFloors = 5,
        maxFloors = 8,
        setbackMin = 13.0f,
        setbackMax = 16.5f,
        treeDensity = 0.72f,
        carDensity = 0.65f,
        riverSide = 0,
        facadePalette = arrayOf(
            floatArrayOf(0.56f, 0.59f, 0.63f),
            floatArrayOf(0.46f, 0.50f, 0.56f),
            floatArrayOf(0.64f, 0.63f, 0.60f),
            floatArrayOf(0.38f, 0.43f, 0.49f),
        ),
        accentColor = floatArrayOf(0.24f, 0.52f, 0.72f),
        awningPalette = arrayOf(
            floatArrayOf(0.18f, 0.30f, 0.42f),
            floatArrayOf(0.58f, 0.24f, 0.20f),
            floatArrayOf(0.22f, 0.42f, 0.36f),
        ),
        sidewalkTint = floatArrayOf(0.58f, 0.59f, 0.60f),
        foliageColor = floatArrayOf(0.19f, 0.36f, 0.17f),
        lampColor = floatArrayOf(1.00f, 0.88f, 0.68f),
        landmarkStyle = 0,
    ),
    RESIDENTIAL(
        id = "residential",
        displayName = "RESIDENTIAL",
        startMeters = 400f,
        endMeters = 800f,
        minFloors = 3,
        maxFloors = 5,
        setbackMin = 13.4f,
        setbackMax = 17.5f,
        treeDensity = 0.92f,
        carDensity = 0.72f,
        riverSide = 0,
        facadePalette = arrayOf(
            floatArrayOf(0.70f, 0.64f, 0.56f),
            floatArrayOf(0.62f, 0.46f, 0.38f),
            floatArrayOf(0.68f, 0.66f, 0.62f),
            floatArrayOf(0.58f, 0.55f, 0.49f),
        ),
        accentColor = floatArrayOf(0.36f, 0.54f, 0.36f),
        awningPalette = arrayOf(
            floatArrayOf(0.26f, 0.44f, 0.30f),
            floatArrayOf(0.58f, 0.34f, 0.22f),
            floatArrayOf(0.32f, 0.38f, 0.48f),
        ),
        sidewalkTint = floatArrayOf(0.60f, 0.58f, 0.55f),
        foliageColor = floatArrayOf(0.21f, 0.40f, 0.16f),
        lampColor = floatArrayOf(1.00f, 0.80f, 0.52f),
        landmarkStyle = 1,
    ),
    OLD_TOWN(
        id = "old_town",
        displayName = "OLD TOWN",
        startMeters = 800f,
        endMeters = 1200f,
        minFloors = 3,
        maxFloors = 5,
        setbackMin = 12.6f,
        setbackMax = 15.8f,
        treeDensity = 0.64f,
        carDensity = 0.48f,
        riverSide = 0,
        facadePalette = arrayOf(
            floatArrayOf(0.74f, 0.63f, 0.49f),
            floatArrayOf(0.68f, 0.49f, 0.38f),
            floatArrayOf(0.72f, 0.66f, 0.54f),
            floatArrayOf(0.60f, 0.46f, 0.36f),
        ),
        accentColor = floatArrayOf(0.66f, 0.36f, 0.24f),
        awningPalette = arrayOf(
            floatArrayOf(0.62f, 0.22f, 0.19f),
            floatArrayOf(0.18f, 0.38f, 0.26f),
            floatArrayOf(0.64f, 0.48f, 0.22f),
        ),
        sidewalkTint = floatArrayOf(0.56f, 0.51f, 0.45f),
        foliageColor = floatArrayOf(0.24f, 0.38f, 0.18f),
        lampColor = floatArrayOf(1.00f, 0.74f, 0.42f),
        landmarkStyle = 2,
    ),
    BUSINESS_DISTRICT(
        id = "business",
        displayName = "BUSINESS DISTRICT",
        startMeters = 1200f,
        endMeters = 1600f,
        minFloors = 6,
        maxFloors = 8,
        setbackMin = 14.0f,
        setbackMax = 18.0f,
        treeDensity = 0.70f,
        carDensity = 0.60f,
        riverSide = 0,
        facadePalette = arrayOf(
            floatArrayOf(0.42f, 0.49f, 0.58f),
            floatArrayOf(0.36f, 0.44f, 0.52f),
            floatArrayOf(0.52f, 0.57f, 0.63f),
            floatArrayOf(0.32f, 0.38f, 0.46f),
        ),
        accentColor = floatArrayOf(0.32f, 0.62f, 0.80f),
        awningPalette = arrayOf(
            floatArrayOf(0.16f, 0.26f, 0.38f),
            floatArrayOf(0.26f, 0.32f, 0.38f),
            floatArrayOf(0.20f, 0.38f, 0.50f),
        ),
        sidewalkTint = floatArrayOf(0.55f, 0.58f, 0.61f),
        foliageColor = floatArrayOf(0.17f, 0.34f, 0.18f),
        lampColor = floatArrayOf(0.88f, 0.94f, 1.00f),
        landmarkStyle = 3,
    ),
    RIVERSIDE(
        id = "riverside",
        displayName = "RIVERSIDE",
        startMeters = 1600f,
        endMeters = 2000f,
        minFloors = 3,
        maxFloors = 6,
        setbackMin = 13.8f,
        setbackMax = 17.5f,
        treeDensity = 0.88f,
        carDensity = 0.52f,
        riverSide = 1, // Open river promenade on screen RIGHT (+lateral)
        facadePalette = arrayOf(
            floatArrayOf(0.68f, 0.70f, 0.71f),
            floatArrayOf(0.60f, 0.64f, 0.68f),
            floatArrayOf(0.72f, 0.66f, 0.58f),
            floatArrayOf(0.50f, 0.56f, 0.62f),
        ),
        accentColor = floatArrayOf(0.26f, 0.62f, 0.68f),
        awningPalette = arrayOf(
            floatArrayOf(0.20f, 0.44f, 0.52f),
            floatArrayOf(0.66f, 0.40f, 0.26f),
            floatArrayOf(0.24f, 0.46f, 0.38f),
        ),
        sidewalkTint = floatArrayOf(0.61f, 0.61f, 0.58f),
        foliageColor = floatArrayOf(0.20f, 0.42f, 0.20f),
        lampColor = floatArrayOf(1.00f, 0.86f, 0.62f),
        landmarkStyle = 4,
    );

    companion object {
        const val CYCLE_LENGTH_METERS = 2000f
        const val BLEND_ZONE_METERS = 70f

        fun wrapDistance(distanceMeters: Float): Float {
            if (distanceMeters <= 0f) return 0f
            val mod = distanceMeters % CYCLE_LENGTH_METERS
            return if (mod < 0f) mod + CYCLE_LENGTH_METERS else mod
        }

        fun districtAt(distanceMeters: Float): CityDistrict {
            val d = wrapDistance(distanceMeters)
            return entries.firstOrNull { d >= it.startMeters && d < it.endMeters } ?: DOWNTOWN
        }

        fun nextDistrict(district: CityDistrict): CityDistrict {
            return entries[(district.ordinal + 1) % entries.size]
        }

        /**
         * Returns smoothstep blend weight [0..1] into the next district over the last [BLEND_ZONE_METERS].
         */
        fun transitionWeight(distanceMeters: Float): Float {
            val d = wrapDistance(distanceMeters)
            val current = districtAt(d)
            val startBlend = current.endMeters - BLEND_ZONE_METERS
            if (d <= startBlend) return 0f
            val t = ((d - startBlend) / BLEND_ZONE_METERS).coerceIn(0f, 1f)
            return t * t * (3f - 2f * t)
        }
    }
}
