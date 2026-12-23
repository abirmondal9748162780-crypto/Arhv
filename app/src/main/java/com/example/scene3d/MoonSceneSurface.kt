package com.example.scene3d

import android.opengl.GLSurfaceView
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.model.CameraPreset
import com.example.model.ColumbinaMood

@Composable
fun MoonSceneSurface(
  mood: ColumbinaMood,
  speakingLevel: Float,
  cameraPreset: CameraPreset,
  isCallMode: Boolean,
  resetSignal: Int,
  modifier: Modifier = Modifier,
  onSceneReady: () -> Unit = {},
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current

  val renderer = remember {
    ColumbinaRenderer(context.applicationContext, onReady = onSceneReady)
  }

  val glView = remember {
    GLSurfaceView(context).apply {
      setEGLContextClientVersion(2)
      setEGLConfigChooser(8, 8, 8, 8, 16, 0)
      preserveEGLContextOnPause = true
      setRenderer(renderer)
      renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
    }
  }

  LaunchedEffect(mood) {
    renderer.setMood(mood)
  }
  LaunchedEffect(speakingLevel) {
    renderer.setSpeakingLevel(speakingLevel)
  }
  LaunchedEffect(cameraPreset, isCallMode) {
    renderer.applyPreset(cameraPreset, isCallMode)
  }
  LaunchedEffect(resetSignal) {
    if (resetSignal > 0) renderer.resetCamera(isCallMode)
  }

  DisposableEffect(lifecycleOwner, glView) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> glView.onResume()
        Lifecycle.Event.ON_PAUSE -> glView.onPause()
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      glView.onPause()
    }
  }

  AndroidView(
    factory = { glView },
    modifier = modifier
      .pointerInput(Unit) {
        detectTransformGestures { _, pan, zoom, _ ->
          if (pan.x != 0f || pan.y != 0f) {
            renderer.orbitBy(pan.x, pan.y)
          }
          if (zoom != 1f) {
            renderer.zoomBy(zoom)
          }
        }
      }
      .pointerInput(isCallMode) {
        detectTapGestures(
          onDoubleTap = { renderer.resetCamera(isCallMode) },
        )
      },
  )
}
