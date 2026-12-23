package com.example.scene3d

import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.model.CameraPreset
import com.example.model.ColumbinaMood
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalComposeUiApi::class)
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
  val mainHandler = remember { Handler(Looper.getMainLooper()) }

  val renderer = remember {
    ColumbinaRenderer(
      onReady = {
        mainHandler.post { onSceneReady() }
      },
    )
  }

  val glView = remember {
    GLTextureView(context, renderer)
  }

  // Load and decode the 3D Columbina glTF model & PNG textures strictly off the UI/GL threads
  LaunchedEffect(Unit) {
    val loaded = withContext(Dispatchers.IO) {
      runCatching { GltfModelLoader.loadFromAssets(context.applicationContext, "columbina") }.getOrNull()
    }
    if (loaded != null) {
      renderer.setPreloadedModel(loaded)
    } else {
      onSceneReady()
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
      glView.release()
    }
  }

  AndroidView(
    factory = { glView },
    modifier = modifier
      .pointerInteropFilter { ev ->
        val w = glView.width.coerceAtLeast(1).toFloat()
        val h = glView.height.coerceAtLeast(1).toFloat()
        val nx = ((ev.x / w) * 2f - 1f).coerceIn(-1f, 1f)
        val ny = ((ev.y / h) * 2f - 1f).coerceIn(-1f, 1f)
        when (ev.actionMasked) {
          MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
            renderer.setGazeTarget(nx, ny, isTouching = true)
          }
          MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
            renderer.setGazeTarget(nx, ny, isTouching = false)
          }
        }
        false // let orbit/zoom/tap gestures continue working smoothly
      }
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
