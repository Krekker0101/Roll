package com.example

import com.example.roll.core.GameLocation
import com.example.roll.core.QualityProfile
import com.example.roll.physics.BallPhysics
import com.example.roll.physics.BallState
import com.example.roll.physics.PhysicsStepEvents
import com.example.roll.render.FogRenderer
import com.example.roll.render.RainParticleSystem
import com.example.roll.weather.WeatherManager
import com.example.roll.weather.WeatherProfile
import com.example.roll.weather.WeatherStage
import com.example.roll.world.TrackGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class CinematicWeatherUnitTest {

    @Test
    fun allSevenStagesMapAndWrapCorrectly() {
        assertEquals(WeatherStage.CLEAR_MORNING, WeatherStage.stageForDistance(0f))
        assertEquals(WeatherStage.CLEAR_MORNING, WeatherStage.stageForDistance(299f))
        assertEquals(WeatherStage.CLOUDY, WeatherStage.stageForDistance(300f))
        assertEquals(WeatherStage.FOGGY_SUNSET, WeatherStage.stageForDistance(600f))
        assertEquals(WeatherStage.LIGHT_RAIN, WeatherStage.stageForDistance(900f))
        assertEquals(WeatherStage.HEAVY_STORM, WeatherStage.stageForDistance(1200f))
        assertEquals(WeatherStage.NIGHT_RAIN, WeatherStage.stageForDistance(1600f))
        assertEquals(WeatherStage.COLD_MORNING, WeatherStage.stageForDistance(2000f))
        assertEquals(WeatherStage.CLEAR_MORNING, WeatherStage.stageForDistance(2400f))
        assertEquals(WeatherStage.HEAVY_STORM, WeatherStage.stageForDistance(2400f + 1350f))
    }

    @Test
    fun distanceTransitionsAreSmoothWithoutAbruptJumps() {
        val manager = WeatherManager()
        manager.update(0f, 0.016f, GameLocation.STUDIO_CONCRETE, weatherEffectsEnabled = true)
        var prevFog = manager.state.fogDensity
        var prevWet = manager.state.roadWetness
        var prevRain = manager.state.rainIntensity
        var prevSun = manager.state.sunIntensity

        var d = 2f
        while (d <= 2400f) {
            manager.update(d, 0.016f, GameLocation.STUDIO_CONCRETE, weatherEffectsEnabled = true)
            assertTrue("Fog jump at ${d}m", abs(manager.state.fogDensity - prevFog) < 0.004f)
            assertTrue("Wetness jump at ${d}m", abs(manager.state.roadWetness - prevWet) < 0.06f)
            assertTrue("Rain jump at ${d}m", abs(manager.state.rainIntensity - prevRain) < 0.06f)
            assertTrue("Sun jump at ${d}m", abs(manager.state.sunIntensity - prevSun) < 0.08f)
            prevFog = manager.state.fogDensity
            prevWet = manager.state.roadWetness
            prevRain = manager.state.rainIntensity
            prevSun = manager.state.sunIntensity
            d += 2f
        }
    }

    @Test
    fun weatherDoesNotAdvanceWithRealTimeAtFixedDistance() {
        val manager = WeatherManager()
        for (i in 0 until 600) {
            manager.update(
                traveledDistanceMeters = 100f,
                dtSec = 0.05f,
                location = GameLocation.STUDIO_CONCRETE,
                weatherEffectsEnabled = true,
            )
        }
        assertEquals(WeatherStage.CLEAR_MORNING, manager.currentStage)
        assertEquals(0f, manager.state.rainIntensity, 1e-4f)
    }

    @Test
    fun stormLightningIsBoundedAndToggleDisablesRainAndFlash() {
        val manager = WeatherManager()
        var maxFlash = 0f
        for (i in 0 until 600) {
            manager.update(1350f, 0.05f, GameLocation.STUDIO_CONCRETE, weatherEffectsEnabled = true)
            if (manager.state.lightningFlash > maxFlash) maxFlash = manager.state.lightningFlash
        }
        assertEquals(WeatherStage.HEAVY_STORM, manager.currentStage)
        assertTrue("Expected storm lightning pulse", maxFlash > 0.05f)
        assertTrue("Lightning must stay capped for obstacle readability", maxFlash <= 0.55f)

        manager.update(1350f, 0.05f, GameLocation.STUDIO_CONCRETE, weatherEffectsEnabled = false)
        assertEquals(0f, manager.state.rainIntensity, 1e-5f)
        assertEquals(0f, manager.state.lightningFlash, 1e-5f)
    }

    @Test
    fun fogRendererIncreasesDensityInSunsetAndStormAndStaysClamped() {
        val fog = FogRenderer()
        val manager = WeatherManager()

        manager.update(100f, 0.016f, GameLocation.STUDIO_CONCRETE, true)
        fog.update(manager.state, QualityProfile.HIGH)
        val clearDensity = fog.fogDensity
        val clearFactorAt40 = fog.computeFogFactor(40f)

        manager.update(1350f, 0.016f, GameLocation.STUDIO_CONCRETE, true)
        fog.update(manager.state, QualityProfile.HIGH)
        val stormDensity = fog.fogDensity
        val stormFactorAt40 = fog.computeFogFactor(40f)

        assertTrue(stormDensity > clearDensity)
        assertTrue(stormFactorAt40 > clearFactorAt40)
        assertTrue(fog.computeFogFactor(0f) == 0f)
        assertTrue(fog.computeFogFactor(500f) in 0.99f..1.0f)
    }

    @Test
    fun rainParticlePoolStaysWithinBoundsAndScalesByQuality() {
        val rain = RainParticleSystem(maxRaindrops = 180, maxSplashes = 36)
        val manager = WeatherManager()
        manager.update(1350f, 0.016f, GameLocation.STUDIO_CONCRETE, weatherEffectsEnabled = true)

        repeat(40) {
            rain.update(
                dt = 1f / 60f,
                weather = manager.state,
                quality = QualityProfile.HIGH,
                enabled = true,
                ballX = 0f,
                ballY = 0.5f,
                ballZ = 10f,
                trackYaw = 0f,
                forwardSpeed = 12f,
            )
        }
        val highCount = rain.activeRainCount
        assertTrue(highCount in 140..180)
        assertTrue(rain.activeSplashCount > 0)
        for (i in 0 until highCount) {
            assertTrue(rain.rx[i] in -11f..11f)
            assertTrue(rain.ry[i] in -0.6f..11.6f)
            assertTrue(rain.rz[i] in -3.9f..25.1f)
        }

        rain.update(
            dt = 1f / 60f,
            weather = manager.state,
            quality = QualityProfile.LOW,
            enabled = true,
            ballX = 0f,
            ballY = 0.5f,
            ballZ = 10f,
            trackYaw = 0f,
            forwardSpeed = 12f,
        )
        assertTrue(rain.activeRainCount < highCount)
        assertTrue(WeatherProfile.HEAVY_STORM.roadWetness > WeatherProfile.CLEAR_MORNING.roadWetness)
    }

    @Test
    fun weatherGripAndCoastMultipliersAreDeterministicWithZeroLateralDrift() {
        val physics = BallPhysics()
        val track = TrackGenerator(seed = 42L)
        track.reset(seed = 42L, drawDistance = 120f, modifiers = emptySet())
        val dryBall = BallState().apply { reset(startDistance = 6f); forwardSpeed = 10f }
        val wetBall = BallState().apply { reset(startDistance = 6f); forwardSpeed = 10f }
        val events = PhysicsStepEvents()

        physics.syncWorldImmediate(dryBall, track)
        physics.syncWorldImmediate(wetBall, track)

        repeat(30) {
            physics.step(
                ball = dryBall,
                track = track,
                dt = 1f / 60f,
                isHolding = false,
                steerDeltaNormalized = 0f,
                events = events,
                weatherGripMultiplier = WeatherProfile.CLEAR_MORNING.gripMultiplier,
                weatherCoastMultiplier = WeatherProfile.CLEAR_MORNING.coastMultiplier,
            )
            physics.step(
                ball = wetBall,
                track = track,
                dt = 1f / 60f,
                isHolding = false,
                steerDeltaNormalized = 0f,
                events = events,
                weatherGripMultiplier = WeatherProfile.HEAVY_STORM.gripMultiplier,
                weatherCoastMultiplier = WeatherProfile.HEAVY_STORM.coastMultiplier,
            )
        }

        assertEquals(0f, dryBall.lateral, 1e-5f)
        assertEquals(0f, wetBall.lateral, 1e-5f)
        assertTrue("Wet road should coast slightly farther than dry road", wetBall.forwardSpeed > dryBall.forwardSpeed)
    }
}
