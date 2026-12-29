package com.example.roll.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.SurfaceTexture
import android.hardware.display.DisplayManager
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES30
import android.os.Process
import android.view.Display
import android.view.MotionEvent
import android.view.TextureView
import com.example.roll.core.GameState
import com.example.roll.core.GameWorld
import com.example.roll.core.QualityProfile
import com.example.roll.input.InputController
import com.example.roll.render.DynamicResolutionScaler
import com.example.roll.render.GameRenderer
import kotlin.math.abs

/**
 * Hardware-accelerated OpenGL ES 3.0 TextureView host using EGL14 directly.
 * Unlike GLSurfaceView (SurfaceView), TextureView renders into the same ViewRootImpl layer
 * as Jetpack Compose and never blocks Android's SurfaceSyncGroup 1000ms transaction deadline.
 */
@SuppressLint("ViewConstructor")
class RollGLSurfaceView(
    context: Context,
    private val world: GameWorld,
    private val inputController: InputController,
) : TextureView(context), TextureView.SurfaceTextureListener {

    private val renderer = GameRenderer(context.applicationContext, world)
    private val scaler = DynamicResolutionScaler(world.qualityProfile)
    private var glThread: EglRenderThread? = null

    private var baseWidth = 0
    private var baseHeight = 0
    private var appliedScale = world.qualityProfile.renderScale
    private var isResumed = true
    private var currentSurfaceTexture: SurfaceTexture? = null
    private var pendingStartRunnable: Runnable? = null

    init {
        isOpaque = true
        surfaceTextureListener = this
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        currentSurfaceTexture = surface
        baseWidth = width
        baseHeight = height
        val (targetW, targetH) = computeScaledSize(width, height, world.qualityProfile)
        appliedScale = world.qualityProfile.renderScale
        if (targetW != width || targetH != height) {
            surface.setDefaultBufferSize(targetW, targetH)
        }
        // Defer EGL context creation past frame 0 so Compose/HWUI completes SurfaceSyncGroup immediately
        cancelPendingStart()
        val runnable = Runnable {
            pendingStartRunnable = null
            if (isAttachedToWindow && currentSurfaceTexture === surface && isAvailable) {
                startThread(surface, targetW, targetH)
            }
        }
        pendingStartRunnable = runnable
        postDelayed(runnable, 80L)
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        if (width > 0 && height > 0) {
            baseWidth = width
            baseHeight = height
            val (targetW, targetH) = computeScaledSize(width, height, world.qualityProfile)
            if (targetW != width || targetH != height) {
                surface.setDefaultBufferSize(targetW, targetH)
            }
            glThread?.updateSize(targetW, targetH)
        }
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        cancelPendingStart()
        stopThread()
        currentSurfaceTexture = null
        return true
    }

    private fun cancelPendingStart() {
        pendingStartRunnable?.let { removeCallbacks(it) }
        pendingStartRunnable = null
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit

    fun applyQualityScale(profile: QualityProfile) {
        scaler.setBaseProfile(profile)
        renderer.allowPostProcess = scaler.allowPostProcess
        applyScaleInternal(scaler.currentScale)
    }

    private fun applyScaleInternal(scale: Float) {
        val surface = currentSurfaceTexture ?: return
        if (baseWidth <= 0 || baseHeight <= 0) return
        if (abs(appliedScale - scale) < 0.01f) return
        appliedScale = scale
        val (targetW, targetH) = computeScaledSize(baseWidth, baseHeight, scale)
        surface.setDefaultBufferSize(targetW, targetH)
        glThread?.updateSize(targetW, targetH)
    }

    private fun computeScaledSize(w: Int, h: Int, profile: QualityProfile): Pair<Int, Int> =
        computeScaledSize(w, h, profile.renderScale)

    private fun computeScaledSize(w: Int, h: Int, scale: Float): Pair<Int, Int> {
        return if (scale >= 0.99f) {
            w to h
        } else {
            val tw = (w * scale).toInt().coerceAtLeast(360)
            val th = (h * scale).toInt().coerceAtLeast(640)
            tw to th
        }
    }

    fun onResume() {
        isResumed = true
        glThread?.setPaused(false)
        val st = surfaceTexture
        if (glThread == null && pendingStartRunnable == null && isAvailable && st != null && width > 0 && height > 0) {
            val (targetW, targetH) = computeScaledSize(width, height, world.qualityProfile)
            startThread(st, targetW, targetH)
        }
    }

    fun onPause() {
        isResumed = false
        glThread?.setPaused(true)
    }

    override fun onDetachedFromWindow() {
        cancelPendingStart()
        stopThread()
        super.onDetachedFromWindow()
    }

    private fun queryRefreshRateHz(): Float {
        val dm = context.getSystemService(DisplayManager::class.java)
        val hz = dm?.getDisplay(Display.DEFAULT_DISPLAY)?.refreshRate ?: 60f
        return hz.coerceIn(50f, 144f)
    }

    private fun startThread(surface: SurfaceTexture, width: Int, height: Int) {
        stopThread()
        val refreshHz = queryRefreshRateHz()
        val targetHz = if (world.qualityProfile == QualityProfile.HIGH) refreshHz else minOf(refreshHz, 60f)
        renderer.allowPostProcess = scaler.allowPostProcess
        val thread = EglRenderThread(
            surfaceTexture = surface,
            renderer = renderer,
            scaler = scaler,
            initialWidth = width,
            initialHeight = height,
            refreshHz = targetHz,
            startPaused = !isResumed,
        )
        glThread = thread
        thread.start()
    }

    private fun stopThread() {
        val thread = glThread ?: return
        glThread = null
        thread.requestExit()
        try {
            thread.join(350L)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val state = world.gameState
        return if (state == GameState.PLAYING || state == GameState.READY) {
            inputController.onTouchEvent(event, width)
        } else {
            false
        }
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (!hasWindowFocus) {
            inputController.reset()
        }
    }

    private class EglRenderThread(
        private val surfaceTexture: SurfaceTexture,
        private val renderer: GameRenderer,
        private val scaler: DynamicResolutionScaler,
        initialWidth: Int,
        initialHeight: Int,
        private val refreshHz: Float,
        startPaused: Boolean,
    ) : Thread("roll-egl-render") {

        private val lock = Object()
        private var shouldExit = false
        private var paused = startPaused
        private var pendingWidth = initialWidth
        private var pendingHeight = initialHeight
        private var sizeChanged = true

        init {
            isDaemon = true
        }

        fun updateSize(width: Int, height: Int) {
            synchronized(lock) {
                pendingWidth = width.coerceAtLeast(1)
                pendingHeight = height.coerceAtLeast(1)
                sizeChanged = true
                lock.notifyAll()
            }
        }

        fun setPaused(isPaused: Boolean) {
            synchronized(lock) {
                paused = isPaused
                lock.notifyAll()
            }
        }

        fun requestExit() {
            synchronized(lock) {
                shouldExit = true
                lock.notifyAll()
            }
        }

        override fun run() {
            try {
                Process.setThreadPriority(Process.THREAD_PRIORITY_DISPLAY)
            } catch (_: Throwable) {
                // Non-fatal on restricted runtimes
            }
            var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
            var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
            var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
            val frameFences = longArrayOf(0L, 0L)
            var fenceSlot = 0

            try {
                eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
                if (eglDisplay == EGL14.EGL_NO_DISPLAY) return

                val version = IntArray(2)
                if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) return

                val config24Attribs = intArrayOf(
                    EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR or EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_RED_SIZE, 8,
                    EGL14.EGL_GREEN_SIZE, 8,
                    EGL14.EGL_BLUE_SIZE, 8,
                    EGL14.EGL_ALPHA_SIZE, 8,
                    EGL14.EGL_DEPTH_SIZE, 24,
                    EGL14.EGL_STENCIL_SIZE, 0,
                    EGL14.EGL_NONE,
                )
                val config16Attribs = intArrayOf(
                    EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR or EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_RED_SIZE, 8,
                    EGL14.EGL_GREEN_SIZE, 8,
                    EGL14.EGL_BLUE_SIZE, 8,
                    EGL14.EGL_ALPHA_SIZE, 8,
                    EGL14.EGL_DEPTH_SIZE, 16,
                    EGL14.EGL_STENCIL_SIZE, 0,
                    EGL14.EGL_NONE,
                )
                val fallbackAttribs = intArrayOf(
                    EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_RED_SIZE, 8,
                    EGL14.EGL_GREEN_SIZE, 8,
                    EGL14.EGL_BLUE_SIZE, 8,
                    EGL14.EGL_ALPHA_SIZE, 8,
                    EGL14.EGL_DEPTH_SIZE, 16,
                    EGL14.EGL_STENCIL_SIZE, 0,
                    EGL14.EGL_NONE,
                )
                val configs = arrayOfNulls<EGLConfig>(1)
                val numConfigs = IntArray(1)
                val chosen = (EGL14.eglChooseConfig(eglDisplay, config24Attribs, 0, configs, 0, 1, numConfigs, 0) && numConfigs[0] > 0) ||
                    (EGL14.eglChooseConfig(eglDisplay, config16Attribs, 0, configs, 0, 1, numConfigs, 0) && numConfigs[0] > 0) ||
                    (EGL14.eglChooseConfig(eglDisplay, fallbackAttribs, 0, configs, 0, 1, numConfigs, 0) && numConfigs[0] > 0)
                if (!chosen) return
                val eglConfig = configs[0] ?: return

                val ctxAttribs = intArrayOf(
                    EGL14.EGL_CONTEXT_CLIENT_VERSION, 3,
                    EGL14.EGL_NONE,
                )
                eglContext = EGL14.eglCreateContext(eglDisplay, eglConfig, EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
                if (eglContext == EGL14.EGL_NO_CONTEXT) return

                val surfAttribs = intArrayOf(EGL14.EGL_NONE)
                eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, eglConfig, surfaceTexture, surfAttribs, 0)
                if (eglSurface == EGL14.EGL_NO_SURFACE) return

                if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) return
                EGL14.eglSwapInterval(eglDisplay, 1)

                renderer.onSurfaceCreated(null, null)

                val targetFrameNs = (1_000_000_000f / refreshHz).toLong().coerceIn(6_900_000L, 17_000_000L)
                // Only fall back to sleeping if eglSwapBuffers clearly returned immediately (no vsync block)
                val noVsyncThresholdNs = (targetFrameNs * 0.42f).toLong()
                while (true) {
                    var w: Int
                    var h: Int
                    var doResize: Boolean
                    synchronized(lock) {
                        while (!shouldExit && paused) {
                            try {
                                lock.wait()
                            } catch (_: InterruptedException) {
                                shouldExit = true
                            }
                        }
                        if (shouldExit) break
                        w = pendingWidth
                        h = pendingHeight
                        doResize = sizeChanged
                        sizeChanged = false
                    }

                    val frameStart = System.nanoTime()

                    // Cap queued GPU work to 2 frames so slow GPUs/emulators never starve HWUI's fence wait
                    var gpuWaitMs = 0f
                    val oldFence = frameFences[fenceSlot]
                    if (oldFence != 0L) {
                        val waitStart = System.nanoTime()
                        GLES30.glClientWaitSync(oldFence, GLES30.GL_SYNC_FLUSH_COMMANDS_BIT, 250_000_000L)
                        GLES30.glDeleteSync(oldFence)
                        frameFences[fenceSlot] = 0L
                        gpuWaitMs = (System.nanoTime() - waitStart) * 1e-6f
                    }

                    if (doResize && w > 0 && h > 0) {
                        renderer.onSurfaceChanged(null, w, h)
                    }

                    val workStart = System.nanoTime()
                    renderer.onDrawFrame(null)
                    val workEnd = System.nanoTime()
                    if (!EGL14.eglSwapBuffers(eglDisplay, eglSurface)) {
                        val err = EGL14.eglGetError()
                        if (err == EGL14.EGL_CONTEXT_LOST || err == EGL14.EGL_BAD_SURFACE) {
                            break
                        }
                    }

                    frameFences[fenceSlot] = GLES30.glFenceSync(GLES30.GL_SYNC_GPU_COMMANDS_COMPLETE, 0)
                    fenceSlot = (fenceSlot + 1) and 1

                    val elapsed = System.nanoTime() - frameStart
                    val workMs = maxOf((workEnd - workStart) * 1e-6f, gpuWaitMs)
                    val elapsedMs = elapsed * 1e-6f
                    if (scaler.recordFrameWork(workMs, elapsedMs)) {
                        // Drop offscreen HDR post-processing cleanly with zero BufferQueue thrashing
                        renderer.allowPostProcess = scaler.allowPostProcess
                    }
                    if (elapsed < noVsyncThresholdNs) {
                        val remainingNs = (targetFrameNs - elapsed - 1_500_000L).coerceAtLeast(0L)
                        val sleepMs = remainingNs / 1_000_000L
                        if (sleepMs >= 2L) {
                            try {
                                Thread.sleep(sleepMs)
                            } catch (_: InterruptedException) {
                                break
                            }
                        }
                    }
                }
            } finally {
                if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
                    if (eglContext != EGL14.EGL_NO_CONTEXT && eglSurface != EGL14.EGL_NO_SURFACE) {
                        for (i in frameFences.indices) {
                            if (frameFences[i] != 0L) {
                                GLES30.glDeleteSync(frameFences[i])
                                frameFences[i] = 0L
                            }
                        }
                    }
                    EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                    if (eglSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(eglDisplay, eglSurface)
                    if (eglContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(eglDisplay, eglContext)
                }
            }
        }
    }
}
