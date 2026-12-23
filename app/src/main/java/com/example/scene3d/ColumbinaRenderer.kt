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
  val materialKind: Int,
  val meshIndex: Int,
)

private data class FlowerSpot(
  val x: Float,
  val z: Float,
  val scale: Float,
  val rotY: Float,
  val phase: Float,
)

private data class ColumnSpot(
  val x: Float,
  val z: Float,
  val height: Float,
  val radius: Float,
  val hasLantern: Boolean,
  val phase: Float,
)

private data class CrystalSpot(
  val x: Float,
  val z: Float,
  val height: Float,
  val radius: Float,
  val tiltX: Float,
  val tiltZ: Float,
  val rotY: Float,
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
  @Volatile private var targetYawDeg = 4f
  @Volatile private var targetPitchDeg = 3f
  @Volatile private var targetDistance = 3.55f
  @Volatile private var targetLookY = 1.06f
  @Volatile private var currentMood = ColumbinaMood.CALM
  @Volatile private var speakingLevel = 0f
  @Volatile private var inCallMode = false

  // Gaze tracking toward user's finger on screen (-1..1 normalized)
  @Volatile private var targetGazeX = 0f
  @Volatile private var targetGazeY = 0f
  @Volatile private var touchActive = false
  @Volatile private var lastTouchNs = 0L

  // Smoothed animation state
  private var camYawDeg = 4f
  private var camPitchDeg = 3f
  private var camDistance = 3.55f
  private var camLookY = 1.06f
  private var gazeX = 0f
  private var gazeY = 0f
  private var touchJoy = 0f
  private var moodR = 0.75f
  private var moodG = 0.85f
  private var moodB = 1.0f
  private var smoothSpeak = 0f
  private var smoothBlush = 0.25f
  private var smoothSmile = 0.35f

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
  private var columnMesh: SimpleMesh? = null
  private var crystalMesh: SimpleMesh? = null
  private var flowerMesh: SimpleMesh? = null
  private var stars: PointCloud? = null
  private var motes: PointCloud? = null
  private var whiteTex = 0

  // Expanded Silvermoon Hall glowing flower clusters around Columbina
  private val flowers = listOf(
    FlowerSpot(-0.88f, 0.38f, 1.15f, 0.4f, 0.0f),
    FlowerSpot(-1.32f, -0.22f, 1.38f, 1.2f, 0.8f),
    FlowerSpot(-0.74f, -0.76f, 1.04f, 2.1f, 1.6f),
    FlowerSpot(-1.66f, 0.62f, 0.96f, 0.9f, 2.3f),
    FlowerSpot(-0.50f, 0.86f, 0.86f, 1.7f, 3.0f),
    FlowerSpot(0.84f, 0.42f, 1.22f, 2.7f, 0.5f),
    FlowerSpot(1.36f, -0.18f, 1.08f, 0.6f, 1.4f),
    FlowerSpot(0.68f, -0.84f, 1.32f, 1.9f, 2.1f),
    FlowerSpot(1.62f, 0.72f, 0.92f, 3.0f, 2.9f),
    FlowerSpot(0.56f, 0.94f, 0.84f, 0.2f, 3.7f),
    FlowerSpot(-0.18f, -1.16f, 1.26f, 1.1f, 4.2f),
    FlowerSpot(0.24f, -1.42f, 1.08f, 2.4f, 4.9f),
    FlowerSpot(-1.14f, -1.24f, 1.12f, 0.8f, 5.4f),
    FlowerSpot(1.18f, -1.18f, 1.16f, 1.5f, 5.9f),
    FlowerSpot(-2.05f, -0.55f, 1.42f, 2.8f, 1.1f),
    FlowerSpot(2.08f, -0.52f, 1.36f, 0.3f, 3.5f),
    FlowerSpot(-1.85f, -1.35f, 1.18f, 1.9f, 0.3f),
    FlowerSpot(1.88f, -1.32f, 1.24f, 2.2f, 2.7f),
    FlowerSpot(-0.95f, 1.12f, 0.88f, 0.7f, 4.6f),
    FlowerSpot(0.98f, 1.10f, 0.92f, 1.4f, 5.1f),
    FlowerSpot(-2.45f, 0.32f, 1.25f, 2.5f, 1.8f),
    FlowerSpot(2.42f, 0.28f, 1.28f, 0.9f, 3.9f),
  )

  // 6 ancient fluted white moon-stone columns framing the sanctuary semicircle
  private val columns = listOf(
    ColumnSpot(-3.2f, -2.2f, 2.45f, 0.20f, hasLantern = true, phase = 0.2f),
    ColumnSpot(-1.95f, -3.25f, 3.05f, 0.22f, hasLantern = true, phase = 1.4f),
    ColumnSpot(-0.62f, -3.75f, 1.65f, 0.19f, hasLantern = false, phase = 2.1f),
    ColumnSpot(0.65f, -3.75f, 1.82f, 0.19f, hasLantern = false, phase = 3.0f),
    ColumnSpot(1.98f, -3.22f, 2.95f, 0.22f, hasLantern = true, phase = 4.2f),
    ColumnSpot(3.22f, -2.18f, 2.30f, 0.20f, hasLantern = true, phase = 5.4f),
  )

  // Faceted glowing frost crystals sprouting beside the columns and flower beds
  private val crystals = listOf(
    CrystalSpot(-2.85f, -1.95f, 0.62f, 0.14f, 8f, -14f, 0.3f),
    CrystalSpot(-2.65f, -2.05f, 0.38f, 0.10f, -6f, 18f, 1.8f),
    CrystalSpot(-1.62f, -2.92f, 0.72f, 0.15f, 10f, 10f, 0.9f),
    CrystalSpot(-1.42f, -2.85f, 0.42f, 0.10f, -12f, -14f, 2.4f),
    CrystalSpot(1.60f, -2.90f, 0.68f, 0.15f, -8f, 12f, 1.1f),
    CrystalSpot(1.40f, -2.82f, 0.44f, 0.11f, 14f, -10f, 2.8f),
    CrystalSpot(2.86f, -1.92f, 0.58f, 0.14f, 6f, 16f, 0.5f),
    CrystalSpot(2.68f, -2.06f, 0.36f, 0.09f, -10f, -12f, 2.1f),
    CrystalSpot(-1.82f, 0.18f, 0.34f, 0.08f, 12f, -8f, 0.7f),
    CrystalSpot(1.85f, 0.14f, 0.38f, 0.09f, -8f, 14f, 1.9f),
  )

  // 4 adorable glowing Kuuhenki moon-spirit creatures orbiting behind Columbina
  private val spirits = listOf(
    SpiritConfig(
      orbitRadiusX = 1.18f, orbitRadiusZ = 0.56f, baseY = 1.14f,
      speed = 0.55f, phase = 0.2f, scale = 0.148f, centerZ = -0.92f,
      cheekR = 1.0f, cheekG = 0.68f, cheekB = 0.82f,
      earTintR = 0.88f, earTintG = 0.92f, earTintB = 1.0f,
    ),
    SpiritConfig(
      orbitRadiusX = 1.52f, orbitRadiusZ = 0.68f, baseY = 0.84f,
      speed = -0.44f, phase = 2.1f, scale = 0.132f, centerZ = -1.24f,
      cheekR = 0.84f, cheekG = 0.82f, cheekB = 1.0f,
      earTintR = 0.90f, earTintG = 0.84f, earTintB = 1.0f,
    ),
    SpiritConfig(
      orbitRadiusX = 0.92f, orbitRadiusZ = 0.44f, baseY = 1.56f,
      speed = 0.38f, phase = 4.0f, scale = 0.118f, centerZ = -1.08f,
      cheekR = 0.74f, cheekG = 0.95f, cheekB = 1.0f,
      earTintR = 0.82f, earTintG = 0.95f, earTintB = 1.0f,
    ),
    SpiritConfig(
      orbitRadiusX = 1.76f, orbitRadiusZ = 0.58f, baseY = 1.34f,
      speed = -0.34f, phase = 5.3f, scale = 0.128f, centerZ = -1.48f,
      cheekR = 1.0f, cheekG = 0.82f, cheekB = 0.76f,
      earTintR = 0.96f, earTintG = 0.92f, earTintB = 1.0f,
    ),
  )

  fun setMood(mood: ColumbinaMood) {
    currentMood = mood
  }

  fun setSpeakingLevel(level: Float) {
    speakingLevel = level.coerceIn(0f, 1f)
  }

  /** Normalized touch point (-1..1 X, -1..1 Y) so Columbina turns her head, looks at your finger, smiles & blushes. */
  fun setGazeTarget(normX: Float, normY: Float, isTouching: Boolean) {
    targetGazeX = normX.coerceIn(-1f, 1f)
    targetGazeY = normY.coerceIn(-1f, 1f)
    touchActive = isTouching
    if (isTouching) lastTouchNs = System.nanoTime()
  }

  fun applyPreset(preset: CameraPreset, isCall: Boolean) {
    inCallMode = isCall
    when (preset) {
      CameraPreset.FULL_SCENE -> {
        targetDistance = 3.55f
        targetLookY = 1.06f
        targetPitchDeg = 3f
      }
      CameraPreset.PORTRAIT -> {
        targetDistance = 1.48f
        targetLookY = 1.59f
        targetPitchDeg = 2.5f
      }
      CameraPreset.CLOSE_UP -> {
        targetDistance = 0.94f
        targetLookY = 1.69f
        targetPitchDeg = 1.8f
      }
    }
  }

  fun orbitBy(dx: Float, dy: Float) {
    targetYawDeg = (targetYawDeg - dx * 0.24f).coerceIn(-68f, 68f)
    targetPitchDeg = (targetPitchDeg + dy * 0.15f).coerceIn(-8f, 26f)
  }

  fun zoomBy(factor: Float) {
    targetDistance = (targetDistance / factor).coerceIn(0.84f, 5.2f)
  }

  fun resetCamera(isCall: Boolean) {
    targetYawDeg = if (isCall) 2f else 4f
    applyPreset(if (isCall) CameraPreset.PORTRAIT else CameraPreset.FULL_SCENE, isCall)
  }

  fun setPreloadedModel(model: LoadedGltfModel) {
    cachedModel = model
    pendingModel.set(model)
  }

  fun onSurfaceCreated() {
    GLES20.glClearColor(0.010f, 0.012f, 0.028f, 1.0f)
    GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    GLES20.glDepthFunc(GLES20.GL_LEQUAL)
    GLES20.glDisable(GLES20.GL_CULL_FACE)

    charProgram = buildProgram(CHAR_VS, CHAR_FS)
    solidProgram = buildProgram(SOLID_VS, SOLID_FS)
    groundProgram = buildProgram(GROUND_VS, GROUND_FS)
    moonProgram = buildProgram(MOON_VS, MOON_FS)
    starProgram = buildProgram(STAR_VS, STAR_FS)

    sphereMesh = MoonSceneGeometry.createSphere(12, 16)
    groundMesh = MoonSceneGeometry.createGroundDisc(18f, 84)
    quadMesh = MoonSceneGeometry.createQuad()
    torusMesh = MoonSceneGeometry.createTorus(1.0f, 0.032f, 48, 8)
    columnMesh = MoonSceneGeometry.createColumn(14)
    crystalMesh = MoonSceneGeometry.createCrystal(6)
    flowerMesh = MoonSceneGeometry.createFlowerBloom(6)
    stars = MoonSceneGeometry.createStars(520)
    motes = MoonSceneGeometry.createMotes(84)

    whiteTex = createSolidWhiteTexture()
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
    Matrix.perspectiveM(projMatrix, 0, 38f, aspect, 0.12f, 48f)
  }

  fun onDrawFrame() {
    pumpModelUpload()

    val now = System.nanoTime()
    val dt = ((now - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.06f)
    lastFrameNs = now
    val time = (now - startTimeNs) / 1_000_000_000f

    // Smooth camera & mood interpolations
    val lerp = (dt * 4.8f).coerceAtMost(1f)
    camYawDeg += (targetYawDeg - camYawDeg) * lerp
    camPitchDeg += (targetPitchDeg - camPitchDeg) * lerp
    camDistance += (targetDistance - camDistance) * lerp
    camLookY += (targetLookY - camLookY) * lerp
    smoothSpeak += (speakingLevel - smoothSpeak) * (dt * 16f).coerceAtMost(1f)

    // Smooth look-at gaze lingering slightly after user lifts finger
    val secsSinceTouch = (now - lastTouchNs) / 1_000_000_000f
    val goalGX = if (touchActive || secsSinceTouch < 1.8f) targetGazeX else sin(time * 0.31f) * 0.14f
    val goalGY = if (touchActive || secsSinceTouch < 1.8f) targetGazeY else sin(time * 0.23f) * 0.08f
    val gLerp = (dt * if (touchActive) 7.5f else 2.2f).coerceAtMost(1f)
    gazeX += (goalGX - gazeX) * gLerp
    gazeY += (goalGY - gazeY) * gLerp

    val goalJoy = if (touchActive || secsSinceTouch < 2.2f) 1.0f else 0.0f
    touchJoy += (goalJoy - touchJoy) * (dt * 3.5f).coerceAtMost(1f)

    // Mood-driven smile & rosy cheek blush
    val targetBlush = when (currentMood) {
      ColumbinaMood.HAPPY -> 0.72f
      ColumbinaMood.HUMMING -> 0.56f
      ColumbinaMood.SNARKY -> 0.50f
      ColumbinaMood.WEAK -> 0.16f
      ColumbinaMood.CALM -> 0.34f
    } + touchJoy * 0.28f + smoothSpeak * 0.14f
    val targetSmile = when (currentMood) {
      ColumbinaMood.HAPPY -> 0.92f
      ColumbinaMood.HUMMING -> 0.76f
      ColumbinaMood.SNARKY -> 0.62f
      ColumbinaMood.WEAK -> 0.12f
      ColumbinaMood.CALM -> 0.44f
    } + touchJoy * 0.25f

    smoothBlush += (targetBlush.coerceIn(0f, 1f) - smoothBlush) * (dt * 3.0f).coerceAtMost(1f)
    smoothSmile += (targetSmile.coerceIn(0f, 1f) - smoothSmile) * (dt * 3.0f).coerceAtMost(1f)

    val mLerp = (dt * 2.2f).coerceAtMost(1f)
    moodR += (currentMood.r - moodR) * mLerp
    moodG += (currentMood.g - moodG) * mLerp
    moodB += (currentMood.b - moodB) * mLerp

    // Subtle organic handheld video-call sway
    val swayAmt = if (inCallMode) 0.9f else 0.42f
    val autoYaw = sin(time * 0.40f) * 2.1f * swayAmt
    val autoPitch = cos(time * 0.34f) * 0.9f * swayAmt
    val breathLook = sin(time * 1.05f) * 0.012f * swayAmt

    val yawRad = Math.toRadians((camYawDeg + autoYaw).toDouble())
    val pitchRad = Math.toRadians((camPitchDeg + autoPitch).toDouble())
    val dist = camDistance - smoothSpeak * if (inCallMode) 0.04f else 0.018f

    camPos[0] = (sin(yawRad) * cos(pitchRad) * dist).toFloat()
    camPos[1] = (camLookY + (sin(pitchRad) * dist).toFloat() + breathLook).coerceAtLeast(0.18f)
    camPos[2] = (cos(yawRad) * cos(pitchRad) * dist).toFloat()

    Matrix.setLookAtM(
      viewMatrix, 0,
      camPos[0], camPos[1], camPos[2],
      0f, camLookY + breathLook * 0.35f, 0f,
      0f, 1f, 0f,
    )
    Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

    GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

    // 1. Pitch-black starry night sky
    drawPointCloud(stars, time, 1f, 0.96f, 0.98f, 1.0f, isRising = false)

    // 2. Giant glowing Moon + ethereal Milky Way haze behind Columbina
    drawMoonBackdrop(time)

    // 3. Celestial rotating astrolabe rings behind Columbina
    drawCelestialAstrolabe(time)

    // 4. White carved marble / alabaster moon-stone floor with veins, tiles & runes
    drawWhiteStoneGround(time)

    // 5. Ancient fluted white stone columns + glowing mood lanterns
    drawSanctuaryColumns(time)

    // 6. Faceted glowing frost crystal clusters
    drawFrostCrystals(time)

    // 7. Expanded mood-reactive Silvermoon Hall flowers
    drawMoodFlowers(time)

    // 8. 4 adorable floating 3D Kuuhenki moon-spirit creatures behind her
    drawKuuhenkiSpirits(time)

    // 9. Columbina 3D glTF model with fixed porcelain skin, head/eye tracking, arm/hand gestures, smile, blush & lip-sync!
    drawColumbina(time)

    // 10. Drifting luminous moon motes / petals
    drawPointCloud(motes, time, 0.88f, moodR * 0.55f + 0.45f, moodG * 0.55f + 0.45f, moodB * 0.55f + 0.45f, isRising = true)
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
          materialKind = p.materialKind,
          meshIndex = p.meshIndex,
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

    // Human floating grace + gentle weight shift + speaking bounce
    val floatY = sin(time * 1.15f) * 0.014f + smoothSpeak * 0.012f
    val swayRotY = sin(time * 0.52f) * 2.4f + gazeX * 5.0f
    val tiltZ = sin(time * 0.72f) * 0.9f - gazeX * 1.4f
    val breathScale = 1f + sin(time * 1.65f) * 0.005f + smoothSpeak * 0.008f

    Matrix.setIdentityM(modelMatrix, 0)
    Matrix.translateM(modelMatrix, 0, sin(time * 0.45f) * 0.012f, floatY, 0f)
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
    GLES20.glUniform1f(GLES20.glGetUniformLocation(charProgram, "uTime"), time)
    GLES20.glUniform1f(GLES20.glGetUniformLocation(charProgram, "uSpeak"), smoothSpeak)
    GLES20.glUniform1f(GLES20.glGetUniformLocation(charProgram, "uBlush"), smoothBlush)
    GLES20.glUniform1f(GLES20.glGetUniformLocation(charProgram, "uSmile"), smoothSmile)
    GLES20.glUniform1f(GLES20.glGetUniformLocation(charProgram, "uTouchJoy"), touchJoy)

    // Head look-at angles toward the user's touch point + gentle speech nod
    val headYaw = (gazeX * 0.34f).coerceIn(-0.42f, 0.42f)
    val headPitch = (-gazeY * 0.22f + sin(time * 3.8f) * smoothSpeak * 0.045f + touchJoy * 0.04f).coerceIn(-0.28f, 0.28f)
    val headRoll = sin(time * 0.85f) * 0.045f + touchJoy * 0.08f * (if (gazeX >= 0f) 1f else -1f)
    GLES20.glUniform3f(GLES20.glGetUniformLocation(charProgram, "uHeadAngles"), headPitch, headYaw, headRoll)

    GLES20.glEnableVertexAttribArray(aPos)
    GLES20.glEnableVertexAttribArray(aNorm)
    GLES20.glEnableVertexAttribArray(aUv)

    val uMatKind = GLES20.glGetUniformLocation(charProgram, "uMatKind")
    val uMeshIdx = GLES20.glGetUniformLocation(charProgram, "uMeshIdx")
    val uTex = GLES20.glGetUniformLocation(charProgram, "uTex")

    for (part in modelParts) {
      GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
      GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, part.textureId)
      GLES20.glUniform1i(uTex, 0)
      GLES20.glUniform1f(uMatKind, part.materialKind.toFloat())
      GLES20.glUniform1f(uMeshIdx, part.meshIndex.toFloat())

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
    Matrix.translateM(modelMatrix, 0, 0f, 3.05f, -12.6f)
    val s = 6.2f + sin(time * 0.72f) * 0.08f + smoothSpeak * 0.35f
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

  private fun drawCelestialAstrolabe(time: Float) {
    val torus = torusMesh ?: return
    GLES20.glUseProgram(solidProgram)

    // Outer thin tilted lunar ring
    Matrix.setIdentityM(modelMatrix, 0)
    Matrix.translateM(modelMatrix, 0, 0f, 1.55f, -2.15f)
    Matrix.rotateM(modelMatrix, 0, 74f, 1f, 0f, 0f)
    Matrix.rotateM(modelMatrix, 0, time * 7.5f, 0f, 1f, 0.25f)
    Matrix.scaleM(modelMatrix, 0, 1.65f, 1.65f, 1.65f)
    Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
    drawSolidObject(torus, moodR * 0.55f + 0.45f, moodG * 0.55f + 0.45f, moodB * 0.55f + 0.45f, 0.9f, glow = 0.88f)

    // Inner counter-rotating celestial ring
    Matrix.setIdentityM(modelMatrix, 0)
    Matrix.translateM(modelMatrix, 0, 0f, 1.58f, -2.18f)
    Matrix.rotateM(modelMatrix, 0, 96f, 1f, 0f, 0f)
    Matrix.rotateM(modelMatrix, 0, -time * 11f, 0.2f, 1f, 0f)
    Matrix.scaleM(modelMatrix, 0, 1.24f, 1.24f, 1.24f)
    Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
    drawSolidObject(torus, 0.92f, 0.95f, 1.0f, 0.85f, glow = 0.92f)
  }

  private fun drawWhiteStoneGround(time: Float) {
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

  private fun drawSanctuaryColumns(time: Float) {
    val col = columnMesh ?: return
    val sphere = sphereMesh ?: return
    val crystal = crystalMesh ?: return
    GLES20.glUseProgram(solidProgram)

    for (c in columns) {
      // Wide stone plinth base
      Matrix.setIdentityM(modelMatrix, 0)
      Matrix.translateM(modelMatrix, 0, c.x, 0f, c.z)
      Matrix.scaleM(modelMatrix, 0, c.radius * 1.48f, 0.14f, c.radius * 1.48f)
      Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
      drawSolidObject(col, 0.84f, 0.85f, 0.89f, 1.0f, glow = 0.08f)

      // Tall carved marble shaft
      Matrix.setIdentityM(modelMatrix, 0)
      Matrix.translateM(modelMatrix, 0, c.x, 0.14f, c.z)
      Matrix.scaleM(modelMatrix, 0, c.radius, c.height, c.radius)
      Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
      drawSolidObject(col, 0.90f, 0.91f, 0.94f, 1.0f, glow = 0.14f)

      // Stone capital lip
      Matrix.setIdentityM(modelMatrix, 0)
      Matrix.translateM(modelMatrix, 0, c.x, 0.14f + c.height, c.z)
      Matrix.scaleM(modelMatrix, 0, c.radius * 1.32f, 0.10f, c.radius * 1.32f)
      Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
      drawSolidObject(col, 0.92f, 0.93f, 0.96f, 1.0f, glow = 0.18f)

      // Floating glowing moon-crystal lantern above intact columns
      if (c.hasLantern) {
        val bob = sin(time * 1.6f + c.phase) * 0.06f
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, c.x, 0.42f + c.height + bob, c.z)
        Matrix.rotateM(modelMatrix, 0, time * 26f + c.phase * 40f, 0f, 1f, 0f)
        Matrix.scaleM(modelMatrix, 0, 0.10f, 0.30f, 0.10f)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        drawSolidObject(crystal, moodR * 0.65f + 0.35f, moodG * 0.65f + 0.35f, moodB * 0.65f + 0.35f, 1.0f, glow = 0.92f)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, c.x, 0.38f + c.height + bob, c.z)
        Matrix.scaleM(modelMatrix, 0, 0.07f, 0.07f, 0.07f)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        drawSolidObject(sphere, 0.98f, 0.99f, 1.0f, 1.0f, glow = 1.0f)
      }
    }
  }

  private fun drawFrostCrystals(time: Float) {
    val crystal = crystalMesh ?: return
    GLES20.glUseProgram(solidProgram)

    val shimmer = 0.68f + sin(time * 1.8f) * 0.10f + smoothSpeak * 0.16f
    for (cr in crystals) {
      Matrix.setIdentityM(modelMatrix, 0)
      Matrix.translateM(modelMatrix, 0, cr.x, 0f, cr.z)
      Matrix.rotateM(modelMatrix, 0, cr.rotY * 57.3f, 0f, 1f, 0f)
      Matrix.rotateM(modelMatrix, 0, cr.tiltX, 1f, 0f, 0f)
      Matrix.rotateM(modelMatrix, 0, cr.tiltZ, 0f, 0f, 1f)
      Matrix.scaleM(modelMatrix, 0, cr.radius, cr.height, cr.radius)
      Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
      drawSolidObject(
        crystal,
        moodR * 0.55f + 0.45f,
        moodG * 0.55f + 0.45f,
        moodB * 0.55f + 0.45f,
        1.0f,
        glow = shimmer,
      )
    }
  }

  private fun drawMoodFlowers(time: Float) {
    val f = flowerMesh ?: return
    val s = sphereMesh ?: return
    GLES20.glUseProgram(solidProgram)

    for (spot in flowers) {
      val sway = sin(time * 1.35f + spot.phase) * 0.012f
      val sc = spot.scale * (0.95f + sin(time * 1.75f + spot.phase) * 0.05f + smoothSpeak * 0.07f)

      // Subtle frosted silver-sage leaf cushion underneath
      Matrix.setIdentityM(modelMatrix, 0)
      Matrix.translateM(modelMatrix, 0, spot.x + sway * 0.5f, 0.008f, spot.z)
      Matrix.rotateM(modelMatrix, 0, spot.rotY * 57.3f + 28f, 0f, 1f, 0f)
      Matrix.scaleM(modelMatrix, 0, sc * 1.2f, 0.22f, sc * 1.2f)
      Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
      drawSolidObject(f, 0.56f, 0.66f, 0.72f, 1.0f, glow = 0.22f)

      // Mood-reactive glowing flower petals
      Matrix.setIdentityM(modelMatrix, 0)
      Matrix.translateM(modelMatrix, 0, spot.x + sway, 0.018f, spot.z)
      Matrix.rotateM(modelMatrix, 0, spot.rotY * 57.3f + time * 3.5f, 0f, 1f, 0f)
      Matrix.scaleM(modelMatrix, 0, sc, sc, sc)
      Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
      drawSolidObject(f, moodR, moodG, moodB, 1.0f, glow = 0.72f + smoothSpeak * 0.26f)

      // Luminous pearl core
      Matrix.setIdentityM(modelMatrix, 0)
      Matrix.translateM(modelMatrix, 0, spot.x + sway, 0.052f * sc, spot.z)
      Matrix.scaleM(modelMatrix, 0, 0.036f * sc, 0.032f * sc, 0.036f * sc)
      Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
      drawSolidObject(s, 0.99f, 0.99f, 1.0f, 1.0f, glow = 0.95f)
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
      val facingDeg = cos(angle) * 26f
      val r = sp.scale

      // Fluffy pearl body
      Matrix.setIdentityM(modelMatrix, 0)
      Matrix.translateM(modelMatrix, 0, x, y, z)
      Matrix.rotateM(modelMatrix, 0, facingDeg, 0f, 1f, 0f)
      Matrix.scaleM(modelMatrix, 0, r * 1.08f, r * 0.96f, r * 0.98f)
      Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
      drawSolidObject(sphere, 0.96f, 0.97f, 1.0f, 1.0f, glow = 0.56f + smoothSpeak * 0.16f)

      // Twin bouncy floppy bunny ears
      for (side in floatArrayOf(-1f, 1f)) {
        val earBob = sin(time * 3.0f + sp.phase + side) * 7f
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.rotateM(modelMatrix, 0, facingDeg, 0f, 1f, 0f)
        Matrix.translateM(modelMatrix, 0, side * r * 0.56f, r * 0.88f, -r * 0.08f)
        Matrix.rotateM(modelMatrix, 0, side * (22f + earBob), 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, r * 0.28f, r * 0.68f, r * 0.24f)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        drawSolidObject(sphere, sp.earTintR, sp.earTintG, sp.earTintB, 1.0f, glow = 0.50f)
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
        drawSolidObject(sphere, sp.cheekR, sp.cheekG, sp.cheekB, 1.0f, glow = 0.76f)
      }

      // Fluttering side wisp-wings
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
      drawSolidObject(torus, moodR * 0.5f + 0.5f, moodG * 0.5f + 0.5f, moodB * 0.5f + 0.5f, 1.0f, glow = 0.94f)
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
    val linkStatus = IntArray(1)
    GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, linkStatus, 0)
    if (linkStatus[0] == 0) {
      android.util.Log.e("MoonGL", "Program link failed: ${GLES20.glGetProgramInfoLog(prog)}")
    }
    return prog
  }

  private fun compileShader(type: Int, src: String): Int {
    val shader = GLES20.glCreateShader(type)
    GLES20.glShaderSource(shader, src)
    GLES20.glCompileShader(shader)
    val compiled = IntArray(1)
    GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
    if (compiled[0] == 0) {
      val kind = if (type == GLES20.GL_VERTEX_SHADER) "VS" else "FS"
      android.util.Log.e("MoonGL", "$kind compile failed: ${GLES20.glGetShaderInfoLog(shader)}")
    }
    return shader
  }

  private companion object {
    /**
     * Lifelike human procedural vertex shader for Columbina:
     * - Smooth head/neck look-at tracking toward user's finger touch (uHeadAngles)
     * - Independent left & right arm/hand conversational waving & reach gestures
     * - Subtle breathing chest rise, hip weight shift, flowing hair & skirt breeze
     * - Lip-sync jaw/lower-lip movement synced directly to real-time Gemini audio (uSpeak)
     */
    const val CHAR_VS = """
      uniform mat4 uMvp;
      uniform mat4 uModel;
      uniform mediump float uTime;
      uniform mediump float uSpeak;
      uniform mediump float uSmile;
      uniform mediump float uTouchJoy;
      uniform vec3 uHeadAngles;
      uniform mediump float uMatKind;
      uniform mediump float uMeshIdx;
      attribute vec3 aPos;
      attribute vec3 aNorm;
      attribute vec2 aUv;
      varying vec3 vWorldPos;
      varying vec3 vWorldNorm;
      varying vec2 vUv;
      varying vec3 vLocalPos;

      mat3 rotX(float a) { float c = cos(a); float s = sin(a); return mat3(1.0,0.0,0.0, 0.0,c,-s, 0.0,s,c); }
      mat3 rotY(float a) { float c = cos(a); float s = sin(a); return mat3(c,0.0,s, 0.0,1.0,0.0, -s,0.0,c); }
      mat3 rotZ(float a) { float c = cos(a); float s = sin(a); return mat3(c,-s,0.0, s,c,0.0, 0.0,0.0,1.0); }

      void main() {
        vec3 p = aPos;
        vec3 n = aNorm;

        // 1. Gentle human breathing chest rise (upper torso Y=1.18..1.52)
        float chestW = smoothstep(1.12, 1.38, p.y) * (1.0 - smoothstep(1.50, 1.66, p.y));
        float breath = sin(uTime * 1.65) * 0.5 + 0.5;
        p.z += chestW * (0.008 + 0.006 * uSpeak) * breath;
        p.y += chestW * 0.005 * breath;

        // 2. Smooth human head/neck look-at tracking toward user's finger (pivot at neck Y=1.58)
        float isHeadPart = 0.0;
        if (abs(uMeshIdx - 0.0) < 0.1 || abs(uMeshIdx - 4.0) < 0.1 || abs(uMeshIdx - 6.0) < 0.1 ||
            abs(uMeshIdx - 7.0) < 0.1 || abs(uMeshIdx - 8.0) < 0.1 || abs(uMeshIdx - 9.0) < 0.1 ||
            abs(uMeshIdx - 11.0) < 0.1 || abs(uMeshIdx - 13.0) < 0.1) {
          isHeadPart = 1.0;
        }
        float headW = smoothstep(1.50, 1.67, p.y) * mix(0.68, 1.0, isHeadPart);
        if (abs(uMeshIdx - 1.0) < 0.1) {
          headW = smoothstep(1.42, 1.72, p.y);
        }
        vec3 neckPivot = vec3(0.0, 1.58, 0.02);
        mat3 headRot = rotY(uHeadAngles.y * headW) * rotX(uHeadAngles.x * headW) * rotZ(uHeadAngles.z * headW);
        p = neckPivot + headRot * (p - neckPivot);
        n = headRot * n;

        // 3. Natural talking lip/chin movement & gentle smile curve on face meshes (matKind == 3)
        if (abs(uMatKind - 3.0) < 0.25) {
          float lipW = smoothstep(0.63, 0.68, aUv.y) * (1.0 - smoothstep(0.70, 0.77, aUv.y)) *
                       (1.0 - smoothstep(0.0, 0.14, abs(aUv.x - 0.50)));
          float jawDrop = uSpeak * (0.012 + 0.006 * abs(sin(uTime * 19.0)));
          p.y -= lipW * jawDrop;
          p.z -= lipW * jawDrop * 0.25;
          float cornerW = smoothstep(0.02, 0.09, abs(aUv.x - 0.50)) * (1.0 - smoothstep(0.12, 0.20, abs(aUv.x - 0.50))) *
                          smoothstep(0.60, 0.68, aUv.y) * (1.0 - smoothstep(0.72, 0.78, aUv.y));
          p.y += cornerW * uSmile * 0.0055;
        }

        // 4. Expressive human Left & Right Arm / Hand gestures (pivoted around shoulders X=+-0.19, Y=1.44)
        if (abs(uMatKind - 1.0) < 0.25 || abs(uMatKind - 2.0) < 0.25) {
          float armZone = smoothstep(0.20, 0.34, abs(p.x)) * smoothstep(0.58, 1.05, p.y) * (1.0 - smoothstep(1.44, 1.56, p.y));
          if (armZone > 0.001) {
            float side = p.x >= 0.0 ? 1.0 : -1.0;
            vec3 shPivot = vec3(side * 0.19, 1.44, 0.0);
            float wave = sin(uTime * (1.8 + uSpeak * 1.4) + side * 1.4) * (0.045 + uSpeak * 0.095 + uTouchJoy * 0.065);
            float lift = (sin(uTime * 1.2 + side * 0.8) * 0.035 + uSpeak * 0.06 + uTouchJoy * 0.11) * side;
            float wristX = cos(uTime * 2.1 + side) * (0.035 + uSpeak * 0.055);
            mat3 armRot = rotZ((wave + lift) * armZone) * rotX(wristX * armZone);
            p = shPivot + armRot * (p - shPivot);
            n = armRot * n;
          }
        }

        // 5. Flowing ethereal moon breeze on long back hair (mesh 1) and lower skirt/veil (Y < 0.95)
        if (abs(uMeshIdx - 1.0) < 0.1) {
          float hairW = 1.0 - smoothstep(0.55, 1.55, aPos.y);
          p.x += sin(uTime * 1.55 + aPos.y * 3.1) * 0.026 * hairW;
          p.z += cos(uTime * 1.25 + aPos.y * 2.5) * 0.018 * hairW;
        } else if (abs(uMatKind - 2.0) < 0.25 || abs(uMeshIdx - 12.0) < 0.1) {
          float skirtW = 1.0 - smoothstep(0.18, 0.95, aPos.y);
          p.x += sin(uTime * 1.35 + aPos.y * 2.8 + aPos.x * 2.0) * 0.018 * skirtW;
          p.z += cos(uTime * 1.1 + aPos.y * 2.4) * 0.014 * skirtW;
        }

        vec4 wp = uModel * vec4(p, 1.0);
        mat3 model3 = mat3(uModel[0].xyz, uModel[1].xyz, uModel[2].xyz);
        vWorldPos = wp.xyz;
        vWorldNorm = normalize(model3 * n);
        vUv = aUv;
        vLocalPos = aPos;
        gl_Position = uMvp * vec4(p, 1.0);
      }
    """

    /**
     * Calibrated Genshin Impact porcelain skin & material shader:
     * - Fixes the previous washed-out/blue-grey skin cast by balancing warm-neutral lighting (~0.95..1.05)
     * - Harmonizes eye-mask peach background (uMatKind == 4) to blend seamlessly with her porcelain face (#FBF3EE)
     * - Renders soft rosy cheek blush (uBlush), gentle smiling mouth curve, & audio-synced animated lip-sync mouth
     * - Preserves deep velvety burgundy-rose hair contrast with silky anime highlight ribbon
     */
    const val CHAR_FS = """
      precision mediump float;
      uniform sampler2D uTex;
      uniform vec3 uCamPos;
      uniform vec3 uMoodColor;
      uniform float uTime;
      uniform float uSpeak;
      uniform float uBlush;
      uniform float uSmile;
      uniform float uTouchJoy;
      uniform mediump float uMatKind;
      varying vec3 vWorldPos;
      varying vec3 vWorldNorm;
      varying vec2 vUv;
      varying vec3 vLocalPos;

      void main() {
        vec4 tex = texture2D(uTex, vUv);
        if (tex.a < 0.15) discard;
        vec3 baseCol = tex.rgb;

        // Material 4: lace diamond mask — gently harmonize warm peach bg to match Columbina's porcelain face
        if (abs(uMatKind - 4.0) < 0.25) {
          float redness = baseCol.r - baseCol.b;
          if (redness > 0.10 && baseCol.r > 0.80) {
            baseCol = mix(baseCol, vec3(0.985, 0.945, 0.925), 0.72);
          }
        }

        // Material 3: Face — add dynamic rosy cheek blush, gentle smile line, & real-time talking mouth animation
        if (abs(uMatKind - 3.0) < 0.25) {
          vec2 cL = (vUv - vec2(0.315, 0.562)) * vec2(11.5, 19.0);
          vec2 cR = (vUv - vec2(0.685, 0.562)) * vec2(11.5, 19.0);
          float blushAmt = (exp(-dot(cL, cL)) + exp(-dot(cR, cR))) * uBlush * 0.28;
          baseCol = mix(baseCol, vec3(0.98, 0.56, 0.62), clamp(blushAmt, 0.0, 0.34));

          float openAmt = clamp(uSpeak * 0.95 * (0.45 + 0.55 * abs(sin(uTime * 17.5))), 0.0, 1.0);
          float dx = (vUv.x - 0.50) * 32.0;
          float smileCurve = -(dx * dx) * 0.0022 * (0.35 + uSmile * 0.85);
          float dy = (vUv.y - (0.676 + smileCurve)) * 38.0;

          if (openAmt > 0.05) {
            float halfH = 0.10 + openAmt * 0.44;
            float halfW = 0.62 + openAmt * 0.42;
            float mDist = (dx * dx) / (halfW * halfW) + (dy * dy) / (halfH * halfH);
            if (mDist < 1.0) {
              float edge = 1.0 - smoothstep(0.42, 1.0, mDist);
              vec3 innerCol = mix(vec3(0.46, 0.16, 0.21), vec3(0.76, 0.32, 0.38), smoothstep(-0.2, 0.65, dy / halfH));
              baseCol = mix(baseCol, innerCol, edge * clamp(openAmt * 1.15, 0.0, 0.92));
            }
          } else if (uSmile > 0.30) {
            float line = exp(-dy * dy * 14.0) * (1.0 - smoothstep(0.1, 1.45, abs(dx)));
            baseCol = mix(baseCol, vec3(0.84, 0.52, 0.52), line * (uSmile - 0.25) * 0.42);
          }
        }

        vec3 N = normalize(vWorldNorm);
        vec3 V = normalize(uCamPos - vWorldPos);
        if (dot(N, V) < 0.0) N = -N;

        vec3 Lkey = normalize(vec3(0.28, 0.65, 0.72));
        float ndl = dot(N, Lkey) * 0.5 + 0.5;
        float fresnel = pow(max(0.0001, 1.0 - clamp(dot(N, V), 0.0, 1.0)), 3.2);

        vec3 outColor;
        if (abs(uMatKind - 3.0) < 0.25 || abs(uMatKind - 4.0) < 0.25) {
          float soft = smoothstep(0.25, 0.85, ndl);
          vec3 light = mix(vec3(0.90, 0.83, 0.82), vec3(1.02, 0.99, 0.98), soft);
          vec3 rim = mix(vec3(0.98, 0.93, 0.96), uMoodColor, 0.32) * fresnel * (0.14 + uSpeak * 0.14);
          outColor = baseCol * light + rim;
        } else if (abs(uMatKind - 1.0) < 0.25) {
          float soft = smoothstep(0.28, 0.82, ndl);
          vec3 light = mix(vec3(0.84, 0.78, 0.80), vec3(1.02, 0.99, 0.98), soft);
          vec3 rim = mix(vec3(0.86, 0.88, 1.0), uMoodColor, 0.45) * fresnel * (0.24 + uSpeak * 0.20);
          outColor = baseCol * light + rim;
        } else if (abs(uMatKind - 0.0) < 0.25) {
          float cel = smoothstep(0.32, 0.72, ndl);
          float hairSpec = pow(max(0.0001, 1.0 - abs(dot(N, normalize(vec3(0.2, 0.88, 0.42))) - 0.56) * 4.5), 2.5) * 0.18;
          vec3 light = mix(vec3(0.68, 0.66, 0.74), vec3(1.04, 1.00, 1.02), cel);
          vec3 rim = mix(vec3(0.92, 0.68, 0.84), uMoodColor, 0.45) * fresnel * (0.38 + uSpeak * 0.26);
          outColor = baseCol * light + vec3(hairSpec * 0.95, hairSpec * 0.78, hairSpec * 0.88) + rim;
        } else {
          float cel = smoothstep(0.34, 0.70, ndl);
          vec3 light = mix(vec3(0.76, 0.78, 0.88), vec3(1.02, 1.01, 1.03), cel);
          vec3 rim = mix(vec3(0.82, 0.88, 1.0), uMoodColor, 0.55) * fresnel * (0.30 + uSpeak * 0.24);
          outColor = baseCol * light + rim;
        }

        gl_FragColor = vec4(clamp(outColor, 0.0, 1.0), 1.0);
      }
    """

    const val SOLID_VS = """
      uniform mat4 uMvp;
      uniform mat4 uModel;
      attribute vec3 aPos;
      attribute vec3 aNorm;
      varying vec3 vNorm;
      void main() {
        mat3 model3 = mat3(uModel[0].xyz, uModel[1].xyz, uModel[2].xyz);
        vNorm = normalize(model3 * aNorm);
        gl_Position = uMvp * vec4(aPos, 1.0);
      }
    """

    const val SOLID_FS = """
      precision mediump float;
      uniform vec4 uColor;
      uniform float uGlow;
      varying vec3 vNorm;
      void main() {
        vec3 N = normalize(vNorm);
        float l = max(dot(N, normalize(vec3(0.32, 0.78, 0.55))), 0.0);
        float rim = pow(max(0.0001, 1.0 - abs(N.z)), 2.5) * 0.22;
        float shade = mix(0.54 + 0.46 * l + rim, 1.0, uGlow);
        gl_FragColor = vec4(uColor.rgb * shade, uColor.a);
      }
    """

    /**
     * White carved marble / alabaster moon-stone sanctuary floor shader:
     * Not flat pure white — layered marble veins, concentric carved stone tiles, mortar grooves,
     * micro stone grain, glowing celestial runes, and soft shadows beneath Columbina & columns.
     */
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

      float hash21(vec2 p) {
        p = fract(p * vec2(123.34, 456.21));
        p += dot(p, p + 45.32);
        return fract(p.x * p.y);
      }

      float noise(vec2 p) {
        vec2 i = floor(p);
        vec2 f = fract(p);
        f = f * f * (3.0 - 2.0 * f);
        float a = hash21(i);
        float b = hash21(i + vec2(1.0, 0.0));
        float c = hash21(i + vec2(0.0, 1.0));
        float d = hash21(i + vec2(1.0, 1.0));
        return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
      }

      float fbm(vec2 p) {
        float v = 0.0;
        float a = 0.5;
        for (int i = 0; i < 4; i++) {
          v += a * noise(p);
          p *= 2.05;
          a *= 0.5;
        }
        return v;
      }

      void main() {
        float r = length(vXZ);
        float ang = atan(vXZ.y, vXZ.x);
        float fade = 1.0 - smoothstep(3.2, 13.5, r);

        // White alabaster / marble stone texture with flowing pale silver-grey veins
        float nBase = fbm(vXZ * 1.15);
        float vein = sin((vXZ.x * 1.7 + vXZ.y * 0.9) + fbm(vXZ * 1.9) * 5.2);
        float veinMask = smoothstep(0.76, 0.98, abs(vein));
        float fineGrain = (noise(vXZ * 18.0) - 0.5) * 0.045;

        // Carved radial concentric temple flagstone slabs & mortar lines
        float radGroove = 1.0 - smoothstep(0.0, 0.028, abs(fract(r * 0.82) - 0.5));
        float segCount = floor(6.0 + floor(r * 0.82) * 6.0);
        float angGroove = 1.0 - smoothstep(0.0, 0.032, abs(fract((ang + 3.14159) * segCount / 6.28318) - 0.5));
        float mortar = clamp(radGroove * 0.75 + angGroove * smoothstep(0.75, 1.15, r) * 0.65, 0.0, 1.0);

        // Slight per-tile tonal variation so it feels like real hand-cut white stone
        float tileId = hash21(vec2(floor(r * 0.82), floor((ang + 3.14159) * segCount / 6.28318)));
        vec3 stoneLight = vec3(0.92, 0.93, 0.96);
        vec3 stoneCool = vec3(0.77, 0.79, 0.85);
        vec3 col = mix(stoneCool, stoneLight, 0.42 + 0.45 * nBase + (tileId - 0.5) * 0.14) + fineGrain;
        col = mix(col, vec3(0.66, 0.69, 0.76), veinMask * 0.52);
        col = mix(col, vec3(0.50, 0.53, 0.62), mortar * 0.62);

        // Carved glowing silver lunar rings & gentle voice ripple
        float ring1 = 1.0 - smoothstep(0.0, 0.034, abs(r - 1.32));
        float ring2 = 1.0 - smoothstep(0.0, 0.026, abs(r - 2.38));
        float ring3 = 1.0 - smoothstep(0.0, 0.030, abs(r - 3.65));
        float pulseR = mod(uTime * 0.65, 3.8);
        float pulse = (1.0 - smoothstep(0.0, 0.18, abs(r - pulseR))) * (1.0 - pulseR / 3.8) * (0.22 + uSpeak * 0.52);

        // Subtle soft radial contact shadow directly beneath Columbina's feet
        float footShadow = smoothstep(0.08, 0.68, r);
        col *= (0.72 + 0.28 * footShadow);
        // Subtle moonlight shimmer specular near outer edge
        float outerDark = mix(1.0, 0.68, smoothstep(2.8, 9.5, r));
        col *= outerDark;
        col = mix(col, mix(vec3(0.98, 0.99, 1.0), uMoodColor, 0.58), (ring1 * 0.48 + ring2 * 0.30 + ring3 * 0.36 + pulse) * 0.78);

        gl_FragColor = vec4(col, fade * 0.98);
      }
    """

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
        float outerHalo = exp(-d * 2.35) * (0.50 + uSpeak * 0.16);
        float innerGlow = exp(-d * 6.2) * 0.58;
        float disc = 1.0 - smoothstep(0.278, 0.30, d);

        float maria = 0.055 * sin(p.x * 16.0 + 1.1) * cos(p.y * 14.0 - 0.5)
                    + 0.035 * cos((p.x + p.y) * 26.0)
                    + 0.025 * sin((p.x - p.y) * 34.0);
        vec3 moonCol = vec3(0.95, 0.96, 1.0) - vec3(maria * 0.9, maria * 0.75, maria * 0.5);
        vec3 haloCol = mix(vec3(0.68, 0.79, 1.0), uMoodColor, 0.52);

        vec3 finalCol = haloCol * (outerHalo + innerGlow) + moonCol * disc;
        float alpha = clamp(outerHalo + innerGlow * 0.72 + disc, 0.0, 1.0);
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
          float cycle = mod(p.y + uTime * 0.14 + aPhase * 0.2, 2.9);
          p.y = cycle + 0.08;
          p.x += sin(uTime * 0.55 + aPhase) * 0.18;
          p.z += cos(uTime * 0.48 + aPhase) * 0.18;
          vTwinkle = sin(cycle / 2.9 * 3.14159) * (0.55 + 0.45 * sin(uTime * 2.2 + aPhase));
        } else {
          vTwinkle = 0.38 + 0.62 * sin(uTime * 1.45 + aPhase);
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
        float core = 1.0 - smoothstep(0.0, 0.5, d);
        gl_FragColor = vec4(uColor.rgb, core * core * vTwinkle * uColor.a);
      }
    """
  }
}
