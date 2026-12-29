package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.roll.systems.AudioManager
import com.example.roll.systems.SaveManager
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AudioSettingsUnitTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("roll_game_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun saveManager_persistsIndependentVolumesAndClampsBounds() {
        val saveManager = SaveManager(context)
        assertEquals(1.0f, saveManager.sfxVolume, 0.001f)
        assertEquals(1.0f, saveManager.musicVolume, 0.001f)

        saveManager.sfxVolume = 0.35f
        saveManager.musicVolume = 0.82f

        val reloaded = SaveManager(context)
        assertEquals(0.35f, reloaded.sfxVolume, 0.001f)
        assertEquals(0.82f, reloaded.musicVolume, 0.001f)

        reloaded.sfxVolume = -0.5f
        reloaded.musicVolume = 1.9f
        assertEquals(0f, reloaded.sfxVolume, 0.001f)
        assertEquals(1f, reloaded.musicVolume, 0.001f)
    }

    @Test
    fun computeEffectiveGain_respectsEnabledFlagAndClamps() {
        assertEquals(0f, AudioManager.computeEffectiveGain(enabled = false, volume = 0.85f), 0.001f)
        assertEquals(0.62f, AudioManager.computeEffectiveGain(enabled = true, volume = 0.62f), 0.001f)
        assertEquals(1f, AudioManager.computeEffectiveGain(enabled = true, volume = 1.5f), 0.001f)
        assertEquals(0f, AudioManager.computeEffectiveGain(enabled = true, volume = -0.2f), 0.001f)
    }

    @Test
    fun restoreVolumeOnUnmute_restoresAudibleLevelOnlyWhenZeroed() {
        assertEquals(AudioManager.DEFAULT_RESTORE_VOLUME, AudioManager.restoreVolumeOnUnmute(0f), 0.001f)
        assertEquals(AudioManager.DEFAULT_RESTORE_VOLUME, AudioManager.restoreVolumeOnUnmute(0.01f), 0.001f)
        assertEquals(0.45f, AudioManager.restoreVolumeOnUnmute(0.45f), 0.001f)
    }
}
