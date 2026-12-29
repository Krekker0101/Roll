package com.example.roll.core

/**
 * Curated PBR ball skins calibrated in linear color space for ACES Filmic tone mapping.
 */
data class BallSkin(
    val id: String,
    val name: String,
    val cost: Int,
    val primaryColor: FloatArray,
    val stripeColor: FloatArray,
    val metallic: Float,
    val roughness: Float,
    val patternType: Int, // 0 = equatorial band, 1 = dual meridian, 2 = cross rings
    val scoreCost: Int = cost * 4,
    val subtitle: String = "Ceramic",
    val emissive: Float = 0.02f,
) {
    companion object {
        val ALL: List<BallSkin> = listOf(
            BallSkin(
                id = "pearl",
                name = "Pearl",
                cost = 0,
                primaryColor = floatArrayOf(0.74f, 0.77f, 0.80f), // ceramic pearl under ACES
                stripeColor = floatArrayOf(0.08f, 0.60f, 0.62f),  // deep crisp turquoise
                metallic = 0.14f,
                roughness = 0.16f,
                patternType = 0,
                scoreCost = 0,
                subtitle = "Matte Ceramic",
            ),
            BallSkin(
                id = "graphite",
                name = "Graphite",
                cost = 25,
                primaryColor = floatArrayOf(0.09f, 0.11f, 0.14f), // brushed anodized slate
                stripeColor = floatArrayOf(0.14f, 0.76f, 0.78f),
                metallic = 0.62f,
                roughness = 0.22f,
                patternType = 1,
                scoreCost = 100,
                subtitle = "Anodized Slate",
            ),
            BallSkin(
                id = "glacier",
                name = "Glacier",
                cost = 50,
                primaryColor = floatArrayOf(0.18f, 0.48f, 0.78f),
                stripeColor = floatArrayOf(0.78f, 0.82f, 0.86f),
                metallic = 0.25f,
                roughness = 0.15f,
                patternType = 0,
                scoreCost = 200,
                subtitle = "Frosted Glass",
                emissive = 0.04f,
            ),
            BallSkin(
                id = "coral",
                name = "Copper",
                cost = 80,
                primaryColor = floatArrayOf(0.72f, 0.28f, 0.12f),
                stripeColor = floatArrayOf(0.84f, 0.82f, 0.78f),
                metallic = 0.55f,
                roughness = 0.24f,
                patternType = 2,
                scoreCost = 320,
                subtitle = "Brushed Alloy",
            ),
            BallSkin(
                id = "silver",
                name = "Titanium",
                cost = 120,
                primaryColor = floatArrayOf(0.58f, 0.62f, 0.66f),
                stripeColor = floatArrayOf(0.08f, 0.10f, 0.13f),
                metallic = 0.78f,
                roughness = 0.18f,
                patternType = 1,
                scoreCost = 460,
                subtitle = "Machined Metal",
            ),
            BallSkin(
                id = "azure",
                name = "Meridian",
                cost = 160,
                primaryColor = floatArrayOf(0.09f, 0.58f, 0.60f),
                stripeColor = floatArrayOf(0.80f, 0.84f, 0.88f),
                metallic = 0.38f,
                roughness = 0.14f,
                patternType = 2,
                scoreCost = 620,
                subtitle = "Satin Enamel",
                emissive = 0.05f,
            ),
            BallSkin(
                id = "obsidian_gold",
                name = "Obsidian",
                cost = 210,
                primaryColor = floatArrayOf(0.045f, 0.048f, 0.058f),
                stripeColor = floatArrayOf(0.95f, 0.68f, 0.24f),
                metallic = 0.82f,
                roughness = 0.12f,
                patternType = 2,
                scoreCost = 780,
                subtitle = "Gold Inlay",
                emissive = 0.04f,
            ),
            BallSkin(
                id = "amber_porcelain",
                name = "Solaris",
                cost = 260,
                primaryColor = floatArrayOf(0.92f, 0.42f, 0.14f),
                stripeColor = floatArrayOf(0.96f, 0.90f, 0.74f),
                metallic = 0.30f,
                roughness = 0.14f,
                patternType = 0,
                scoreCost = 960,
                subtitle = "Gloss Porcelain",
                emissive = 0.08f,
            ),
        )

        fun byId(id: String?): BallSkin = ALL.firstOrNull { it.id == id } ?: ALL.first()
    }
}
