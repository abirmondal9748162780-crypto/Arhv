package com.example.scene3d

import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.view.TextureView
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lightweight EGL14-backed TextureView host for our OpenGL ES 2.0 renderer.
 * Unlike GLSurfaceView (which uses a separate SurfaceView layer that can block
 * Android's SurfaceSyncGroup and cause visual glitches under Compose overlays),
 * TextureView participates natively in Compose's view hierarchy and composites
 * smoothly with frosted-glass panels, sheets, and animated transitions.
 */
class GLTextureView(
  context: Context,
  private val renderer: ColumbinaRenderer,
) : TextureView(context), TextureView.SurfaceTextureListener {

  private var renderThread: RenderThread? = null

  init {
    isOpaque = true
    surfaceTextureListener = this
  }

  override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
    stopThread()
    renderThread = RenderThread(surface, width, height, renderer).also { it.start() }
  }

  override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
    renderThread?.updateSize(width, height)
  }

  override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
    stopThread()
    return true
  }

  override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit

  fun onResume() {
    renderThread?.setPaused(false)
  }

  fun onPause() {
    renderThread?.setPaused(true)
  }

  fun release() {
    stopThread()
  }

  private fun stopThread() {
    val thread = renderThread ?: return
    renderThread = null
    thread.requestExit()
    runCatching { thread.join(600L) }
  }

  private class RenderThread(
    private val surfaceTexture: SurfaceTexture,
    initialWidth: Int,
    initialHeight: Int,
    private val renderer: ColumbinaRenderer,
  ) : Thread("MoonGLThread") {

    private val running = AtomicBoolean(true)
    private val paused = AtomicBoolean(false)
    private val lock = Object()

    @Volatile private var pendingWidth = initialWidth
    @Volatile private var pendingHeight = initialHeight
    @Volatile private var sizeChanged = true

    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE

    fun updateSize(w: Int, h: Int) {
      pendingWidth = w.coerceAtLeast(1)
      pendingHeight = h.coerceAtLeast(1)
      sizeChanged = true
    }

    fun setPaused(isPaused: Boolean) {
      paused.set(isPaused)
      synchronized(lock) { lock.notifyAll() }
    }

    fun requestExit() {
      running.set(false)
      synchronized(lock) { lock.notifyAll() }
    }

    override fun run() {
      if (!initEgl()) {
        destroyEgl()
        return
      }

      try {
        renderer.onSurfaceCreated()
        var currentW = pendingWidth
        var currentH = pendingHeight
        renderer.onSurfaceChanged(currentW, currentH)
        sizeChanged = false

        while (running.get()) {
          if (paused.get()) {
            synchronized(lock) {
              if (paused.get() && running.get()) {
                runCatching { lock.wait(250L) }
              }
            }
            continue
          }

          if (sizeChanged) {
            currentW = pendingWidth
            currentH = pendingHeight
            renderer.onSurfaceChanged(currentW, currentH)
            sizeChanged = false
          }

          val frameStartNs = System.nanoTime()
          renderer.onDrawFrame()
          EGL14.eglSwapBuffers(eglDisplay, eglSurface)

          // Pace gently to ~60fps without starving UI/input threads
          val elapsedMs = (System.nanoTime() - frameStartNs) / 1_000_000L
          val sleepMs = 16L - elapsedMs
          if (sleepMs > 1L) {
            runCatching { sleep(sleepMs) }
          }
        }
      } finally {
        destroyEgl()
      }
    }

    private fun initEgl(): Boolean {
      eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
      if (eglDisplay === EGL14.EGL_NO_DISPLAY) return false

      val version = IntArray(2)
      if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) return false

      val configAttribs = intArrayOf(
        EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
        EGL14.EGL_RED_SIZE, 8,
        EGL14.EGL_GREEN_SIZE, 8,
        EGL14.EGL_BLUE_SIZE, 8,
        EGL14.EGL_ALPHA_SIZE, 8,
        EGL14.EGL_DEPTH_SIZE, 16,
        EGL14.EGL_NONE,
      )
      val configs = arrayOfNulls<EGLConfig>(1)
      val numConfigs = IntArray(1)
      if (!EGL14.eglChooseConfig(eglDisplay, configAttribs, 0, configs, 0, 1, numConfigs, 0)) {
        return false
      }
      val config = configs[0] ?: return false

      val ctxAttribs = intArrayOf(
        EGL14.EGL_CONTEXT_CLIENT_VERSION, 2,
        EGL14.EGL_NONE,
      )
      eglContext = EGL14.eglCreateContext(eglDisplay, config, EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
      if (eglContext === EGL14.EGL_NO_CONTEXT) return false

      val surfAttribs = intArrayOf(EGL14.EGL_NONE)
      eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, config, surfaceTexture, surfAttribs, 0)
      if (eglSurface === EGL14.EGL_NO_SURFACE) return false

      return EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)
    }

    private fun destroyEgl() {
      if (eglDisplay !== EGL14.EGL_NO_DISPLAY) {
        EGL14.eglMakeCurrent(
          eglDisplay,
          EGL14.EGL_NO_SURFACE,
          EGL14.EGL_NO_SURFACE,
          EGL14.EGL_NO_CONTEXT,
        )
        if (eglSurface !== EGL14.EGL_NO_SURFACE) {
          EGL14.eglDestroySurface(eglDisplay, eglSurface)
        }
        if (eglContext !== EGL14.EGL_NO_CONTEXT) {
          EGL14.eglDestroyContext(eglDisplay, eglContext)
        }
        EGL14.eglTerminate(eglDisplay)
      }
      eglSurface = EGL14.EGL_NO_SURFACE
      eglContext = EGL14.EGL_NO_CONTEXT
      eglDisplay = EGL14.EGL_NO_DISPLAY
    }
  }
}
