package com.example.scene3d

import android.graphics.Bitmap
import android.opengl.GLES20
import android.opengl.GLUtils
import android.opengl.Matrix
import com.example.model.CameraPreset
import com.example.model.ColumbinaMood
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.cos
import kotlin.math.sin

private class GpuMeshPart(
  val vboPos: Int,
  val vboNorm: Int,
  val vboUv: Int,
  val ibo: Int,
  val indexCount: Int,
  val textureId: Int,
  val isFaceOrEye: Boolean,
)

private data class FlowerSpot(
  val x: Float,
  val z: Float,
  val scale: Float,
  val rotY: Float,
  val phase: Float,
)

private data class SpiritConfig(
  val orbitRadiusX: Float,
  val orbitRadiusZ: Float,
  val baseY: Float,
  val speed: Float,
  val phase: Float,
  val scale: Float,
  val centerZ: Float,
  val cheekR: Float,
  val cheekG: Float,
  val cheekB: Float,
  val earTintR: Float,
  val earTintG: Float,
  val earTintB: Float,
)

class ColumbinaRenderer(
  private val onReady: () -> Unit = {},
) {

  private val pendingModel = AtomicReference<LoadedGltfModel?>(null)
  @Volatile private var cachedModel: LoadedGltfModel? = null
  private var stagingModel: LoadedGltfModel? = null
  private val stagingTexIds = HashMap<String, Int>()
  private var stagingTexKeys: List<String> = emptyList()
  private var stagingTexIdx = 0
  private var modelUploaded = false

  // Thread-safe target parameters updated from UI thread
  @Volatile private var targetYawDeg = 6f
  @Volatile private var targetPitchDeg = 4f
  @Volatile private var targetDistance = 3.55f
  @Volatile private var targetLookY = 1.06f
  @Volatile private var currentMood = ColumbinaMood.CALM
  @Volatile private var speakingLevel = 0f
  @Volatile private var inCallMode = false

  // Smoothed camera state
  private var camYawDeg = 6f
  private var camPitchDeg = 4f
  private var camDistance = 3.55f
  private var camLookY = 1.06f
  private var moodR = 0.75f
  private var moodG = 0.85f
  private var moodB = 1.0f
  private var smoothSpeak = 0f

  private var aspect = 1f
  private var startTimeNs = System.nanoTime()
  private var lastFrameNs = System.nanoTime()

  // Matrices
  private val projMatrix = FloatArray(16)
  private val viewMatrix = FloatArray(16)
  private val vpMatrix = FloatArray(16)
  private val modelMatrix = FloatArray(16)
  private val mvpMatrix = FloatArray(16)
  private val camPos = FloatArray(3)

  // GL programs
  private var charProgram = 0
  private var solidProgram = 0
  private var groundProgram = 0
  private var moonProgram = 0
  private var starProgram = 0

  // Meshes & model parts
  private var modelParts: List<GpuMeshPart> = emptyList()
  private var sphereMesh: SimpleMesh? = null
  private var groundMesh: SimpleMesh? = null
  private var quadMesh: SimpleMesh? = null
  private var torusMesh: SimpleMesh? = null
  private var flowerMesh: SimpleMesh? = null
  private var stars: PointCloud? = null
  private var motes: PointCloud? = null
  private var whiteTex = 0

  // Preplaced Silvermoon Hall flowers around Columbina
  private val flowers = listOf(
    FlowerSpot(-0.92f, 0.35f, 1.15f, 0.4f, 0.0f),
    FlowerSpot(-1.35f, -0.25f, 1.35f, 1.2f, 0.8f),
    FlowerSpot(-0.72f, -0.78f, 1.0f, 2.1f, 1.6f),
    FlowerSpot(-1.68f, 0.65f, 0.92f, 0.9f, 2.3f),
    FlowerSpot(-0.48f, 0.82f, 0.85f, 1.7f, 3.0f),
    FlowerSpot(0.86f, 0.42f, 1.2f, 2.7f, 0.5f),
    FlowerSpot(1.38f, -0.18f, 1.05f, 0.6f, 1.4f),
    FlowerSpot(0.68f, -0.85f, 1.3f, 1.9f, 2.1f),
    FlowerSpot(1.62f, 0.72f, 0.9f, 3.0f, 2.9f),
    FlowerSpot(0.55f, 0.92f, 0.82f, 0.2f, 3.7f),
    FlowerSpot(-0.18f, -1.18f, 1.25f, 1.1f, 4.2f),
    FlowerSpot(0.24f, -1.45f, 1.05f, 2.4f, 4.9f),
    FlowerSpot(-1.15f, -1.25f, 1.1f, 0.8f, 5.4f),
    FlowerSpot(1.18f, -1.18f, 1.15f, 1.5f, 5.9f),
    FlowerSpot(-2.05f, -0.55f, 1.4f, 2.8f, 1.1f),
    FlowerSpot(2.08f, -0.52f, 1.32f, 0.3f, 3.5f),
  )

  // 4 adorable glowing Kuuhenki moon-spirit creatures orbiting behind Columbina
  private val spirits = listOf(
    SpiritConfig(
      orbitRadiusX = 1.18f, orbitRadiusZ = 0.55f, baseY = 1.12f,
      speed = 0.55f, phase = 0.2f, scale = 0.145f, centerZ = -0.88f,
      cheekR = 1.0f, cheekG = 0.72f, cheekB = 0.85f,
      earTintR = 0.86f, earTintG = 0.91f, earTintB = 1.0f,
    ),
    SpiritConfig(
      orbitRadiusX = 1.48f, orbitRadiusZ = 0.65f, baseY = 0.82f,
      speed = -0.44f, phase = 2.1f, scale = 0.13f, centerZ = -1.18f,
      cheekR = 0.82f, cheekG = 0.85f, cheekB = 1.0f,
      earTintR = 0.88f, earTintG = 0.82f, earTintB = 1.0f,
    ),
    SpiritConfig(
      orbitRadiusX = 0.92f, orbitRadiusZ = 0.42f, baseY = 1.55f,
      speed = 0.38f, phase = 4.0f, scale = 0.115f, centerZ = -1.05f,
      cheekR = 0.72f, cheekG = 0.95f, cheekB = 1.0f,
      earTintR = 0.80f, earTintG = 0.95f, earTintB = 1.0f,
    ),
    SpiritConfig(
      orbitRadiusX = 1.72f, orbitRadiusZ = 0.58f, baseY = 1.32f,
      speed = -0.34f, phase = 5.3f, scale = 0.125f, centerZ = -1.42f,
      cheekR = 1.0f, cheekG = 0.84f, cheekB = 0.76f,
      earTintR = 0.96f, earTintG = 0.92f, earTintB = 1.0f,
    ),
  )

  fun setMood(mood: ColumbinaMood) {
    currentMood = mood
  }

  fun setSpeakingLevel(level: Float) {
    speakingLevel = level.coerceIn(0f, 1f)
  }

  fun applyPreset(preset: CameraPreset, isCall: Boolean) {
    inCallMode = isCall
    when (preset) {
      CameraPreset.FULL_SCENE -> {
        targetDistance = 3.55f
        targetLookY = 1.06f
        targetPitchDeg = 4f
      }
      CameraPreset.PORTRAIT -> {
        targetDistance = 1.52f
        targetLookY = 1.56f
        targetPitchDeg = 3f
      }
      CameraPreset.CLOSE_UP -> {
        targetDistance = 0.98f
        targetLookY = 1.66f
        targetPitchDeg = 2f
      }
    }
  }

  fun orbitBy(dx: Float, dy: Float) {
    targetYawDeg = (targetYawDeg - dx * 0.28f).coerceIn(-68f, 68f)
    targetPitchDeg = (targetPitchDeg + dy * 0.18f).coerceIn(-10f, 28f)
  }

  fun zoomBy(factor: Float) {
    targetDistance = (targetDistance / factor).coerceIn(0.88f, 5.2f)
  }

  fun resetCamera(isCall: Boolean) {
    targetYawDeg = if (isCall) 3f else 6f
    applyPreset(if (isCall) CameraPreset.PORTRAIT else CameraPreset.FULL_SCENE, isCall)
  }

  fun setPreloadedModel(model: LoadedGltfModel) {
    cachedModel = model
    pendingModel.set(model)
  }

  fun onSurfaceCreated() {
    GLES20.glClearColor(0.012f, 0.016f, 0.036f, 1.0f)
    GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    GLES20.glDepthFunc(GLES20.GL_LEQUAL)
    GLES20.glDisable(GLES20.GL_CULL_FACE) // double-sided for anime hair & ribbons

    charProgram = buildProgram(CHAR_VS, CHAR_FS)
    solidProgram = buildProgram(SOLID_VS, SOLID_FS)
    groundProgram = buildProgram(GROUND_VS, GROUND_FS)
    moonProgram = buildProgram(MOON_VS, MOON_FS)
    starProgram = buildProgram(STAR_VS, STAR_FS)

    sphereMesh = MoonSceneGeometry.createSphere(12, 16)
    groundMesh = MoonSceneGeometry.createGroundDisc(18f, 72)
    quadMesh = MoonSceneGeometry.createQuad()
    torusMesh = MoonSceneGeometry.createTorus(1.0f, 0.09f, 24, 8)
    flowerMesh = MoonSceneGeometry.createFlowerBloom(6)
    stars = MoonSceneGeometry.createStars(400)
    motes = MoonSceneGeometry.createMotes(58)

    whiteTex = createSolidWhiteTexture()
    // Reset any GPU handles if EGL context was recreated and re-queue the cached model
    modelParts = emptyList()
    stagingModel = null
    stagingTexIds.clear()
    stagingTexKeys = emptyList()
    stagingTexIdx = 0
    modelUploaded = false
    cachedModel?.let { pendingModel.set(it) }
  }

  fun onSurfaceChanged(width: Int, height: Int) {
    GLES20.glViewport(0, 0, width, height)
    aspect = if (height > 0) width.toFloat() / height.toFloat() else 1f
    Matrix.perspectiveM(projMatrix, 0, 38f, aspect, 0.12f, 45f)
  }

  fun onDrawFrame() {
    // Upload preloaded glTF textures 1-per-frame so no single frame ever stalls
    pumpModelUpload()

    val now = System.nanoTime()
    val dt = ((now - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.06f)
    lastFrameNs = now
    val time = (now - startTimeNs) / 1_000_000_000f

    // Smooth interpolations
    val lerp = (dt * 4.5f).coerceAtMost(1f)
    camYawDeg += (targetYawDeg - camYawDeg) * lerp
    camPitchDeg += (targetPitchDeg - camPitchDeg) * lerp
    camDistance += (targetDistance - camDistance) * lerp
    camLookY += (targetLookY - camLookY) * lerp
    smoothSpeak += (speakingLevel - smoothSpeak) * (dt * 12f).coerceAtMost(1f)

    val mLerp = (dt * 2.2f).coerceAtMost(1f)
    moodR += (currentMood.r - moodR) * mLerp
    moodG += (currentMood.g - moodG) * mLerp
    moodB += (currentMood.b - moodB) * mLerp

    // Subtle organic handheld video-call sway
    val swayAmt = if (inCallMode) 1.0f else 0.45f
    val autoYaw = sin(time * 0.42f) * 2.6f * swayAmt
    val autoPitch = cos(time * 0.35f) * 1.1f * swayAmt
    val breathLook = sin(time * 1.05f) * 0.015f * swayAmt

    val yawRad = Math.toRadians((camYawDeg + autoYaw).toDouble())
    val pitchRad = Math.toRadians((camPitchDeg + autoPitch).toDouble())
    val dist = camDistance - smoothSpeak * if (inCallMode) 0.045f else 0.02f

    camPos[0] = (sin(yawRad) * cos(pitchRad) * dist).toFloat()
    camPos[1] = (camLookY + (sin(pitchRad) * dist).toFloat() + breathLook).coerceAtLeast(0.18f)
    camPos[2] = (cos(yawRad) * cos(pitchRad) * dist).toFloat()

    Matrix.setLookAtM(
      viewMatrix, 0,
      camPos[0], camPos[1], camPos[2],
      0f, camLookY + breathLook * 0.4f, 0f,
      0f, 1f, 0f,
    )
    Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

    GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

    // 1. Pitch-black twinkling starry sky
    drawPointCloud(stars, time, 1f, 0.96f, 0.98f, 1.0f, isRising = false)

    // 2. Giant glowing Moon & ethereal halo behind Columbina
    drawMoonBackdrop(time)

    // 3. Luminous white frost ground disc with concentric moon ripples
    drawWhiteGround(time)

    // 4. Mood-reactive Silvermoon Hall glowing flowers
    drawMoodFlowers(time)

    // 5. 4 adorable floating 3D Kuuhenki moon-spirit creatures behind her
    drawKuuhenkiSpirits(time)

    // 6. Columbina 3D glTF model with gentle breathing & speaking glow
    drawColumbina(time)

    // 7. Rising luminous moon-dust particles
    drawPointCloud(motes, time, 0.85f, moodR * 0.6f + 0.4f, moodG * 0.6f + 0.4f, moodB * 0.6f + 0.4f, isRising = true)
  }

  private fun pumpModelUpload() {
    if (modelUploaded) return

    if (stagingModel == null) {
      val ready = pendingModel.getAndSet(null) ?: return
      stagingModel = ready
      stagingTexKeys = ready.textures.keys.toList()
      stagingTexIds.clear()
      stagingTexIdx = 0
    }

    val loaded = stagingModel ?: return
    if (stagingTexIdx < stagingTexKeys.size) {
      val key = stagingTexKeys[stagingTexIdx++]
      val bmp = loaded.textures[key]
      if (bmp != null && !bmp.isRecycled) {
        stagingTexIds[key] = uploadTexture(bmp)
      }
      return
    }

    // All textures uploaded; now upload mesh VBOs/IBOs and finish
    val parts = ArrayList<GpuMeshPart>(loaded.parts.size)
    for (p in loaded.parts) {
      val buffers = IntArray(4)
      GLES20.glGenBuffers(4, buffers, 0)

      p.positions.position(0)
      GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, buffers[0])
      GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, p.positions.capacity() * 4, p.positions, GLES20.GL_STATIC_DRAW)

      p.normals.position(0)
      GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, buffers[1])
      GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, p.normals.capacity() * 4, p.normals, GLES20.GL_STATIC_DRAW)

      p.uvs.position(0)
      GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, buffers[2])
      GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, p.uvs.capacity() * 4, p.uvs, GLES20.GL_STATIC_DRAW)

      p.indices.position(0)
      GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, buffers[3])
      GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, p.indices.capacity() * 2, p.indices, GLES20.GL_STATIC_DRAW)

      parts.add(
        GpuMeshPart(
          vboPos = buffers[0],
          vboNorm = buffers[1],
          vboUv = buffers[2],
          ibo = buffers[3],
          indexCount = p.indexCount,
          textureId = stagingTexIds[p.texturePath] ?: whiteTex,
          isFaceOrEye = p.isFaceOrEye,
        ),
      )
    }
    GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
    modelParts = parts
    stagingModel = null
    modelUploaded = true
    onReady()
  }

  private fun drawColumbina(time: Float) {
    if (modelParts.isEmpty()) return

    val floatY = sin(time * 1.15f) * 0.018f + smoothSpeak * 0.02f
    val swayRotY = sin(time * 0.55f) * 3.0f
    val tiltZ = sin(time * 0.85f) * 0.85f
    val breathScale = 1f + sin(time * 1.7f) * 0.006f + smoothSpeak * 0.012f

    Matrix.setIdentityM(modelMatrix, 0)
    Matrix.translateM(modelMatrix, 0, 0f, floatY, 0f)
    Matrix.rotateM(modelMatrix, 0, swayRotY, 0f, 1f, 0f)
    Matrix.rotateM(modelMatrix, 0, tiltZ, 0f, 0f, 1f)
    Matrix.scaleM(modelMatrix, 0, 1f, breathScale, 1f)
    Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

    GLES20.glUseProgram(charProgram)
    val aPos = GLES20.glGetAttribLocation(charProgram, "aPos")
    val aNorm = GLES20.glGetAttribLocation(charProgram, "aNorm")
    val aUv = GLES20.glGetAttribLocation(charProgram, "aUv")

    GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(charProgram, "uMvp"), 1, false, mvpMatrix, 0)
    GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(charProgram, "uModel"), 1, false, modelMatrix, 0)
    GLES20.glUniform3f(GLES20.glGetUniformLocation(charProgram, "uCamPos"), camPos[0], camPos[1], camPos[2])
    GLES20.glUniform3f(GLES20.glGetUniformLocation(charProgram, "uMoodColor"), moodR, moodG, moodB)
    GLES20.glUniform1f(GLES20.glGetUniformLocation(charProgram, "uSpeak"), smoothSpeak)

    GLES20.glEnableVertexAttribArray(aPos)
    GLES20.glEnableVertexAttribArray(aNorm)
    GLES20.glEnableVertexAttribArray(aUv)

    val uIsFace = GLES20.glGetUniformLocation(charProgram, "uIsFace")
    val uTex = GLES20.glGetUniformLocation(charProgram, "uTex")

    for (part in modelParts) {
      GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
      GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, part.textureId)
      GLES20.glUniform1i(uTex, 0)
      GLES20.glUniform1f(uIsFace, if (part.isFaceOrEye) 1f else 0f)

      GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, part.vboPos)
      GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 0, 0)

      GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, part.vboNorm)
      GLES20.glVertexAttribPointer(aNorm, 3, GLES20.GL_FLOAT, false, 0, 0)

      GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, part.vboUv)
      GLES20.glVertexAttribPointer(aUv, 2, GLES20.GL_FLOAT, false, 0, 0)

      GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, part.ibo)
      GLES20.glDrawElements(GLES20.GL_TRIANGLES, part.indexCount, GLES20.GL_UNSIGNED_SHORT, 0)
    }

    GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
    GLES20.glDisableVertexAttribArray(aPos)
    GLES20.glDisableVertexAttribArray(aNorm)
    GLES20.glDisableVertexAttribArray(aUv)
  }

  private fun drawMoonBackdrop(time: Float) {
    val q = quadMesh ?: return
    GLES20.glUseProgram(moonProgram)
    GLES20.glEnable(GLES20.GL_BLEND)
    GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
    GLES20.glDepthMask(false)

    Matrix.setIdentityM(modelMatrix, 0)
    Matrix.translateM(modelMatrix, 0, 0f, 3.0f, -12.5f)
    val s = 5.4f + sin(time * 0.8f) * 0.08f + smoothSpeak * 0.45f
    Matrix.scaleM(modelMatrix, 0, s, s, 1f)
    Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

    GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(moonProgram, "uMvp"), 1, false, mvpMatrix, 0)
    GLES20.glUniform3f(GLES20.glGetUniformLocation(moonProgram, "uMoodColor"), moodR, moodG, moodB)
    GLES20.glUniform1f(GLES20.glGetUniformLocation(moonProgram, "uSpeak"), smoothSpeak)
    GLES20.glUniform1f(GLES20.glGetUniformLocation(moonProgram, "uTime"), time)

    drawSimpleMesh(moonProgram, q)

    GLES20.glDepthMask(true)
    GLES20.glDisable(GLES20.GL_BLEND)
  }

  private fun drawWhiteGround(time: Float) {
    val g = groundMesh ?: return
    GLES20.glUseProgram(groundProgram)
    GLES20.glEnable(GLES20.GL_BLEND)
    GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

    Matrix.setIdentityM(modelMatrix, 0)
    Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

    GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(groundProgram, "uMvp"), 1, false, mvpMatrix, 0)
    GLES20.glUniform3f(GLES20.glGetUniformLocation(groundProgram, "uMoodColor"), moodR, moodG, moodB)
    GLES20.glUniform1f(GLES20.glGetUniformLocation(groundProgram, "uTime"), time)
    GLES20.glUniform1f(GLES20.glGetUniformLocation(groundProgram, "uSpeak"), smoothSpeak)

    drawSimpleMesh(groundProgram, g)
    GLES20.glDisable(GLES20.GL_BLEND)
  }

  private fun drawMoodFlowers(time: Float) {
    val f = flowerMesh ?: return
    val s = sphereMesh ?: return
    GLES20.glUseProgram(solidProgram)

    for (spot in flowers) {
      val sway = sin(time * 1.4f + spot.phase) * 0.012f
      val sc = spot.scale * (0.95f + sin(time * 1.8f + spot.phase) * 0.05f + smoothSpeak * 0.08f)

      // Outer mood-reactive petals
      Matrix.setIdentityM(modelMatrix, 0)
      Matrix.translateM(modelMatrix, 0, spot.x + sway, 0.015f, spot.z)
      Matrix.rotateM(modelMatrix, 0, spot.rotY * 57.3f + time * 4f, 0f, 1f, 0f)
      Matrix.scaleM(modelMatrix, 0, sc, sc, sc)
      Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
      drawSolidObject(f, moodR, moodG, moodB, 1.0f, glow = 0.65f + smoothSpeak * 0.3f)

      // Bright pearl core stamen
      Matrix.setIdentityM(modelMatrix, 0)
      Matrix.translateM(modelMatrix, 0, spot.x + sway, 0.048f * sc, spot.z)
      Matrix.scaleM(modelMatrix, 0, 0.036f * sc, 0.032f * sc, 0.036f * sc)
      Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
      drawSolidObject(s, 0.98f, 0.99f, 1.0f, 1.0f, glow = 0.9f)
    }
  }

  private fun drawKuuhenkiSpirits(time: Float) {
    val sphere = sphereMesh ?: return
    val torus = torusMesh ?: return
    GLES20.glUseProgram(solidProgram)

    for (sp in spirits) {
      val angle = time * sp.speed + sp.phase
      val x = sin(angle) * sp.orbitRadiusX
      val z = sp.centerZ + cos(angle) * sp.orbitRadiusZ
      val y = sp.baseY + sin(time * 2.1f + sp.phase * 1.7f) * 0.11f
      val facingDeg = (cos(angle) * 28f)
      val r = sp.scale

      // Main cute fluffy body
      Matrix.setIdentityM(modelMatrix, 0)
      Matrix.translateM(modelMatrix, 0, x, y, z)
      Matrix.rotateM(modelMatrix, 0, facingDeg, 0f, 1f, 0f)
      Matrix.scaleM(modelMatrix, 0, r * 1.08f, r * 0.96f, r * 0.98f)
      Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
      drawSolidObject(sphere, 0.95f, 0.97f, 1.0f, 1.0f, glow = 0.58f + smoothSpeak * 0.18f)

      // Twin cute floppy ears
      for (side in floatArrayOf(-1f, 1f)) {
        val earBob = sin(time * 3.0f + sp.phase + side) * 6f
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.rotateM(modelMatrix, 0, facingDeg, 0f, 1f, 0f)
        Matrix.translateM(modelMatrix, 0, side * r * 0.56f, r * 0.88f, -r * 0.08f)
        Matrix.rotateM(modelMatrix, 0, side * (22f + earBob), 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, r * 0.28f, r * 0.68f, r * 0.24f)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        drawSolidObject(sphere, sp.earTintR, sp.earTintG, sp.earTintB, 1.0f, glow = 0.52f)
      }

      // Cute tiny dark twinkling eyes
      for (side in floatArrayOf(-1f, 1f)) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.rotateM(modelMatrix, 0, facingDeg, 0f, 1f, 0f)
        Matrix.translateM(modelMatrix, 0, side * r * 0.36f, r * 0.08f, r * 0.89f)
        Matrix.scaleM(modelMatrix, 0, r * 0.14f, r * 0.17f, r * 0.10f)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        drawSolidObject(sphere, 0.08f, 0.10f, 0.18f, 1.0f, glow = 0.0f)
      }

      // Glowing rosy cheeks
      for (side in floatArrayOf(-1f, 1f)) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.rotateM(modelMatrix, 0, facingDeg, 0f, 1f, 0f)
        Matrix.translateM(modelMatrix, 0, side * r * 0.58f, -r * 0.12f, r * 0.74f)
        Matrix.scaleM(modelMatrix, 0, r * 0.16f, r * 0.09f, r * 0.08f)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        drawSolidObject(sphere, sp.cheekR, sp.cheekG, sp.cheekB, 1.0f, glow = 0.75f)
      }

      // Tiny fluttering side wisp-wings
      for (side in floatArrayOf(-1f, 1f)) {
        val flap = sin(time * 5.2f + sp.phase) * 18f
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.rotateM(modelMatrix, 0, facingDeg, 0f, 1f, 0f)
        Matrix.translateM(modelMatrix, 0, side * r * 1.15f, -r * 0.02f, -r * 0.15f)
        Matrix.rotateM(modelMatrix, 0, side * (25f + flap), 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, r * 0.38f, r * 0.16f, r * 0.22f)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        drawSolidObject(sphere, moodR * 0.45f + 0.55f, moodG * 0.45f + 0.55f, moodB * 0.45f + 0.55f, 1.0f, glow = 0.72f)
      }

      // Floating glowing halo ring above head
      Matrix.setIdentityM(modelMatrix, 0)
      Matrix.translateM(modelMatrix, 0, x, y + r * 1.56f + sin(time * 2.6f + sp.phase) * 0.015f, z)
      Matrix.rotateM(modelMatrix, 0, time * 28f, 0f, 1f, 0f)
      Matrix.rotateM(modelMatrix, 0, sin(time * 1.5f + sp.phase) * 8f, 1f, 0f, 0f)
      Matrix.scaleM(modelMatrix, 0, r * 0.62f, r * 0.62f, r * 0.62f)
      Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
      drawSolidObject(torus, moodR * 0.5f + 0.5f, moodG * 0.5f + 0.5f, moodB * 0.5f + 0.5f, 1.0f, glow = 0.92f)
    }
  }

  private fun drawSolidObject(mesh: SimpleMesh, r: Float, g: Float, b: Float, a: Float, glow: Float) {
    GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(solidProgram, "uMvp"), 1, false, mvpMatrix, 0)
    GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(solidProgram, "uModel"), 1, false, modelMatrix, 0)
    GLES20.glUniform4f(GLES20.glGetUniformLocation(solidProgram, "uColor"), r, g, b, a)
    GLES20.glUniform1f(GLES20.glGetUniformLocation(solidProgram, "uGlow"), glow)
    drawSimpleMesh(solidProgram, mesh)
  }

  private fun drawPointCloud(
    cloud: PointCloud?,
    time: Float,
    alpha: Float,
    r: Float,
    g: Float,
    b: Float,
    isRising: Boolean,
  ) {
    if (cloud == null) return
    GLES20.glUseProgram(starProgram)
    GLES20.glEnable(GLES20.GL_BLEND)
    GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE)
    GLES20.glDepthMask(false)

    GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(starProgram, "uVp"), 1, false, vpMatrix, 0)
    GLES20.glUniform1f(GLES20.glGetUniformLocation(starProgram, "uTime"), time)
    GLES20.glUniform1f(GLES20.glGetUniformLocation(starProgram, "uRising"), if (isRising) 1f else 0f)
    GLES20.glUniform4f(GLES20.glGetUniformLocation(starProgram, "uColor"), r, g, b, alpha)

    val aPos = GLES20.glGetAttribLocation(starProgram, "aPos")
    val aSize = GLES20.glGetAttribLocation(starProgram, "aSize")
    val aPhase = GLES20.glGetAttribLocation(starProgram, "aPhase")

    GLES20.glEnableVertexAttribArray(aPos)
    GLES20.glEnableVertexAttribArray(aSize)
    GLES20.glEnableVertexAttribArray(aPhase)

    GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 0, cloud.positions)
    GLES20.glVertexAttribPointer(aSize, 1, GLES20.GL_FLOAT, false, 0, cloud.sizes)
    GLES20.glVertexAttribPointer(aPhase, 1, GLES20.GL_FLOAT, false, 0, cloud.phases)

    GLES20.glDrawArrays(GLES20.GL_POINTS, 0, cloud.count)

    GLES20.glDisableVertexAttribArray(aPos)
    GLES20.glDisableVertexAttribArray(aSize)
    GLES20.glDisableVertexAttribArray(aPhase)
    GLES20.glDepthMask(true)
    GLES20.glDisable(GLES20.GL_BLEND)
  }

  private fun drawSimpleMesh(program: Int, mesh: SimpleMesh) {
    val aPos = GLES20.glGetAttribLocation(program, "aPos")
    val aNorm = GLES20.glGetAttribLocation(program, "aNorm")
    val aUv = GLES20.glGetAttribLocation(program, "aUv")

    if (aPos >= 0) {
      GLES20.glEnableVertexAttribArray(aPos)
      GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 0, mesh.positions)
    }
    if (aNorm >= 0) {
      GLES20.glEnableVertexAttribArray(aNorm)
      GLES20.glVertexAttribPointer(aNorm, 3, GLES20.GL_FLOAT, false, 0, mesh.normals)
    }
    if (aUv >= 0) {
      GLES20.glEnableVertexAttribArray(aUv)
      GLES20.glVertexAttribPointer(aUv, 2, GLES20.GL_FLOAT, false, 0, mesh.uvs)
    }

    GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.vertexCount)

    if (aPos >= 0) GLES20.glDisableVertexAttribArray(aPos)
    if (aNorm >= 0) GLES20.glDisableVertexAttribArray(aNorm)
    if (aUv >= 0) GLES20.glDisableVertexAttribArray(aUv)
  }

  private fun uploadTexture(bitmap: Bitmap): Int {
    val tex = IntArray(1)
    GLES20.glGenTextures(1, tex, 0)
    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex[0])
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_REPEAT)
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_REPEAT)
    GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
    GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
    return tex[0]
  }

  private fun createSolidWhiteTexture(): Int {
    val bmp = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
    bmp.eraseColor(android.graphics.Color.WHITE)
    val id = uploadTexture(bmp)
    bmp.recycle()
    return id
  }

  private fun buildProgram(vsSource: String, fsSource: String): Int {
    val vs = compileShader(GLES20.GL_VERTEX_SHADER, vsSource)
    val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fsSource)
    val prog = GLES20.glCreateProgram()
    GLES20.glAttachShader(prog, vs)
    GLES20.glAttachShader(prog, fs)
    GLES20.glLinkProgram(prog)
    return prog
  }

  private fun compileShader(type: Int, src: String): Int {
    val shader = GLES20.glCreateShader(type)
    GLES20.glShaderSource(shader, src)
    GLES20.glCompileShader(shader)
    return shader
  }

  private companion object {
    // Anime-soft lunar lighting shader for Columbina's real glTF textures
    const val CHAR_VS = """
      uniform mat4 uMvp;
      uniform mat4 uModel;
      attribute vec3 aPos;
      attribute vec3 aNorm;
      attribute vec2 aUv;
      varying vec3 vWorldPos;
      varying vec3 vWorldNorm;
      varying vec2 vUv;
      void main() {
        vec4 wp = uModel * vec4(aPos, 1.0);
        vWorldPos = wp.xyz;
        vWorldNorm = normalize(mat3(uModel) * aNorm);
        vUv = aUv;
        gl_Position = uMvp * vec4(aPos, 1.0);
      }
    """

    const val CHAR_FS = """
      precision mediump float;
      uniform sampler2D uTex;
      uniform vec3 uCamPos;
      uniform vec3 uMoodColor;
      uniform float uSpeak;
      uniform float uIsFace;
      varying vec3 vWorldPos;
      varying vec3 vWorldNorm;
      varying vec2 vUv;
      void main() {
        vec4 tex = texture2D(uTex, vUv);
        if (tex.a < 0.15) discard;
        vec3 N = normalize(vWorldNorm);
        vec3 V = normalize(uCamPos - vWorldPos);
        if (dot(N, V) < 0.0) N = -N;

        // Soft overhead moonlight key + gentle front fill + white ground bounce
        vec3 Lkey = normalize(vec3(0.35, 0.72, 0.60));
        vec3 Lfill = normalize(vec3(-0.45, 0.25, 0.85));
        float ndl = dot(N, Lkey) * 0.5 + 0.5;
        float cel = mix(smoothstep(0.38, 0.66, ndl), ndl, uIsFace * 0.55 + 0.35);
        float fill = max(dot(N, Lfill), 0.0) * 0.22;
        float bounce = clamp(-N.y * 0.5 + 0.5, 0.0, 1.0) * 0.22;

        // Ethereal lunar rim glow driven by mood & voice activity
        float fresnel = pow(1.0 - clamp(dot(N, V), 0.0, 1.0), 3.0);
        vec3 rim = mix(vec3(0.76, 0.86, 1.0), uMoodColor, 0.65) * fresnel * (0.42 + uSpeak * 0.38);

        vec3 ambient = vec3(0.68, 0.73, 0.84);
        vec3 lit = tex.rgb * (ambient + vec3(0.36, 0.39, 0.44) * cel + fill + bounce);
        vec3 outColor = lit + rim;
        gl_FragColor = vec4(outColor, 1.0);
      }
    """

    const val SOLID_VS = """
      uniform mat4 uMvp;
      uniform mat4 uModel;
      attribute vec3 aPos;
      attribute vec3 aNorm;
      varying vec3 vNorm;
      void main() {
        vNorm = normalize(mat3(uModel) * aNorm);
        gl_Position = uMvp * vec4(aPos, 1.0);
      }
    """

    const val SOLID_FS = """
      precision mediump float;
      uniform vec4 uColor;
      uniform float uGlow;
      varying vec3 vNorm;
      void main() {
        float l = max(dot(normalize(vNorm), normalize(vec3(0.3, 0.8, 0.5))), 0.0);
        float shade = mix(0.62 + 0.38 * l, 1.0, uGlow);
        gl_FragColor = vec4(uColor.rgb * shade, uColor.a);
      }
    """

    // Luminous white frost ground fading smoothly into the pitch-black horizon
    const val GROUND_VS = """
      uniform mat4 uMvp;
      attribute vec3 aPos;
      attribute vec2 aUv;
      varying vec2 vUv;
      varying vec2 vXZ;
      void main() {
        vUv = aUv;
        vXZ = aPos.xz;
        gl_Position = uMvp * vec4(aPos, 1.0);
      }
    """

    const val GROUND_FS = """
      precision mediump float;
      uniform vec3 uMoodColor;
      uniform float uTime;
      uniform float uSpeak;
      varying vec2 vUv;
      varying vec2 vXZ;
      void main() {
        float r = length(vXZ);
        // Smooth luminous pearl-white snow/frost surface fading into black sky
        float fade = 1.0 - smoothstep(2.4, 13.5, r);
        vec3 baseWhite = mix(vec3(0.96, 0.98, 1.0), vec3(0.84, 0.89, 0.97), clamp(r / 9.0, 0.0, 1.0));

        // Delicate glowing concentric lunar rings & gentle voice pulse ripple
        float ring1 = smoothstep(0.035, 0.0, abs(r - 1.32));
        float ring2 = smoothstep(0.025, 0.0, abs(r - 2.35));
        float pulseR = mod(uTime * 0.65, 3.6);
        float pulse = smoothstep(0.18, 0.0, abs(r - pulseR)) * (1.0 - pulseR / 3.6) * (0.28 + uSpeak * 0.55);

        // Soft contact shadow directly under Columbina's feet
        float footShadow = smoothstep(0.08, 0.72, r);
        vec3 col = baseWhite * (0.76 + 0.24 * footShadow);
        col = mix(col, mix(vec3(1.0), uMoodColor, 0.55), (ring1 * 0.45 + ring2 * 0.28 + pulse) * 0.8);

        gl_FragColor = vec4(col, fade * 0.96);
      }
    """

    // Radiant full/crescent moon halo billboard in the black sky behind Columbina
    const val MOON_VS = """
      uniform mat4 uMvp;
      attribute vec3 aPos;
      attribute vec2 aUv;
      varying vec2 vUv;
      void main() {
        vUv = aUv;
        gl_Position = uMvp * vec4(aPos, 1.0);
      }
    """

    const val MOON_FS = """
      precision mediump float;
      uniform vec3 uMoodColor;
      uniform float uSpeak;
      uniform float uTime;
      varying vec2 vUv;
      void main() {
        vec2 p = vUv * 2.0 - 1.0;
        float d = length(p);
        float outerHalo = exp(-d * 2.55) * (0.48 + uSpeak * 0.16);
        float innerGlow = exp(-d * 6.5) * 0.55;
        float disc = smoothstep(0.32, 0.295, d);

        // Soft lunar surface shading texture
        float maria = 0.045 * sin(p.x * 16.0 + 1.2) * cos(p.y * 14.0 - 0.5)
                    + 0.03 * cos((p.x + p.y) * 24.0);
        vec3 moonCol = vec3(0.95, 0.97, 1.0) - vec3(maria * 0.8, maria * 0.65, maria * 0.4);
        vec3 haloCol = mix(vec3(0.68, 0.80, 1.0), uMoodColor, 0.55);

        vec3 finalCol = haloCol * (outerHalo + innerGlow) + moonCol * disc;
        float alpha = clamp(outerHalo + innerGlow * 0.7 + disc, 0.0, 1.0);
        if (alpha < 0.01) discard;
        gl_FragColor = vec4(finalCol, alpha);
      }
    """

    const val STAR_VS = """
      uniform mat4 uVp;
      uniform float uTime;
      uniform float uRising;
      attribute vec3 aPos;
      attribute float aSize;
      attribute float aPhase;
      varying float vTwinkle;
      void main() {
        vec3 p = aPos;
        if (uRising > 0.5) {
          float cycle = mod(p.y + uTime * 0.14 + aPhase * 0.2, 2.7);
          p.y = cycle + 0.08;
          p.x += sin(uTime * 0.55 + aPhase) * 0.16;
          p.z += cos(uTime * 0.48 + aPhase) * 0.16;
          vTwinkle = sin(cycle / 2.7 * 3.14159) * (0.55 + 0.45 * sin(uTime * 2.2 + aPhase));
        } else {
          vTwinkle = 0.42 + 0.58 * sin(uTime * 1.45 + aPhase);
        }
        gl_Position = uVp * vec4(p, 1.0);
        gl_PointSize = aSize * (0.75 + 0.35 * vTwinkle);
      }
    """

    const val STAR_FS = """
      precision mediump float;
      uniform vec4 uColor;
      varying float vTwinkle;
      void main() {
        float d = length(gl_PointCoord - vec2(0.5));
        if (d > 0.5) discard;
        float core = smoothstep(0.5, 0.0, d);
        gl_FragColor = vec4(uColor.rgb, core * core * vTwinkle * uColor.a);
      }
    """
  }
}
