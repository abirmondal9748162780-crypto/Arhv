package com.example.scene3d

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import kotlin.math.sqrt

data class GltfMeshPart(
  val name: String,
  val texturePath: String,
  val positions: FloatBuffer,
  val normals: FloatBuffer,
  val uvs: FloatBuffer,
  val indices: ShortBuffer,
  val indexCount: Int,
  val materialKind: Int,
  val meshIndex: Int,
)

data class LoadedGltfModel(
  val parts: List<GltfMeshPart>,
  val textures: Map<String, Bitmap>,
  val minY: Float,
  val maxY: Float,
)

object GltfModelLoader {

  fun loadFromAssets(context: Context, baseDir: String = "columbina"): LoadedGltfModel {
    val jsonText = context.assets.open("$baseDir/scene.gltf").bufferedReader().use { it.readText() }
    val root = JSONObject(jsonText)

    val binBytes = context.assets.open("$baseDir/scene.bin").use { it.readBytes() }
    val binBuffer = ByteBuffer.wrap(binBytes).order(ByteOrder.LITTLE_ENDIAN)

    val accessors = root.getJSONArray("accessors")
    val bufferViews = root.getJSONArray("bufferViews")
    val meshes = root.getJSONArray("meshes")
    val nodes = root.getJSONArray("nodes")
    val materials = root.optJSONArray("materials") ?: JSONArray()
    val texturesArr = root.optJSONArray("textures") ?: JSONArray()
    val imagesArr = root.optJSONArray("images") ?: JSONArray()

    // Compute world matrices for every node
    val worldMatrices = HashMap<Int, FloatArray>()
    val identity = identityMatrix()

    fun visit(nodeIdx: Int, parent: FloatArray) {
      val node = nodes.getJSONObject(nodeIdx)
      val local = node.optJSONArray("matrix")?.let { arr ->
        FloatArray(16) { i -> arr.getDouble(i).toFloat() }
      } ?: identity
      val world = multiplyMatrix4(parent, local)
      worldMatrices[nodeIdx] = world
      val children = node.optJSONArray("children") ?: return
      for (i in 0 until children.length()) {
        visit(children.getInt(i), world)
      }
    }

    val defaultSceneIdx = root.optInt("scene", 0)
    val sceneRoots = root.getJSONArray("scenes").getJSONObject(defaultSceneIdx).getJSONArray("nodes")
    for (i in 0 until sceneRoots.length()) {
      visit(sceneRoots.getInt(i), identity)
    }

    // First pass: collect raw transformed bounds to normalize cleanly (feet on Y=0, height=2.0)
    var minY = Float.POSITIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY
    var headSumX = 0.0
    var headSumZ = 0.0
    var headCount = 0

    for (ni in 0 until nodes.length()) {
      val node = nodes.getJSONObject(ni)
      if (!node.has("mesh")) continue
      val wm = worldMatrices[ni] ?: identity
      val mesh = meshes.getJSONObject(node.getInt("mesh"))
      val prims = mesh.getJSONArray("primitives")
      for (pi in 0 until prims.length()) {
        val posAcc = accessors.getJSONObject(prims.getJSONObject(pi).getJSONObject("attributes").getInt("POSITION"))
        val bv = bufferViews.getJSONObject(posAcc.getInt("bufferView"))
        val baseOff = bv.optInt("byteOffset", 0) + posAcc.optInt("byteOffset", 0)
        val stride = bv.optInt("byteStride", 12)
        val count = posAcc.getInt("count")
        for (i in 0 until count) {
          val off = baseOff + i * stride
          val lx = binBuffer.getFloat(off)
          val ly = binBuffer.getFloat(off + 4)
          val lz = binBuffer.getFloat(off + 8)
          val wx = wm[0] * lx + wm[4] * ly + wm[8] * lz + wm[12]
          val wy = wm[1] * lx + wm[5] * ly + wm[9] * lz + wm[13]
          val wz = wm[2] * lx + wm[6] * ly + wm[10] * lz + wm[14]
          if (wy < minY) minY = wy
          if (wy > maxY) maxY = wy
          if (wy in 3.65f..4.15f) {
            headSumX += wx
            headSumZ += wz
            headCount++
          }
        }
      }
    }

    val rawHeight = (maxY - minY).coerceAtLeast(0.001f)
    val scale = 2.0f / rawHeight
    val centerX = if (headCount > 0) (headSumX / headCount).toFloat() else 0f
    val centerZ = if (headCount > 0) (headSumZ / headCount).toFloat() else 0f

    // Load unique textures referenced by materials
    val textureMap = LinkedHashMap<String, Bitmap>()
    fun resolveTexturePath(matIdx: Int): String {
      if (matIdx < 0 || matIdx >= materials.length()) return ""
      val mat = materials.getJSONObject(matIdx)
      val pbr = mat.optJSONObject("pbrMetallicRoughness") ?: return ""
      val baseTex = pbr.optJSONObject("baseColorTexture") ?: return ""
      val texIdx = baseTex.optInt("index", -1)
      if (texIdx < 0 || texIdx >= texturesArr.length()) return ""
      val srcIdx = texturesArr.getJSONObject(texIdx).optInt("source", -1)
      if (srcIdx < 0 || srcIdx >= imagesArr.length()) return ""
      return imagesArr.getJSONObject(srcIdx).optString("uri", "")
    }

    for (mi in 0 until materials.length()) {
      val uri = resolveTexturePath(mi)
      if (uri.isNotEmpty() && !textureMap.containsKey(uri)) {
        val opts = BitmapFactory.Options().apply {
          inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bmp = context.assets.open("$baseDir/$uri").use { stream ->
          BitmapFactory.decodeStream(stream, null, opts)
        }
        if (bmp != null) textureMap[uri] = bmp
      }
    }

    // Second pass: build normalized direct buffers for OpenGL ES
    val parts = ArrayList<GltfMeshPart>()
    for (ni in 0 until nodes.length()) {
      val node = nodes.getJSONObject(ni)
      if (!node.has("mesh")) continue
      val wm = worldMatrices[ni] ?: identity
      val meshIdx = node.getInt("mesh")
      val mesh = meshes.getJSONObject(meshIdx)
      val meshName = mesh.optString("name", "mesh_$meshIdx")
      val prims = mesh.getJSONArray("primitives")

      for (pi in 0 until prims.length()) {
        val prim = prims.getJSONObject(pi)
        val attrs = prim.getJSONObject("attributes")
        val matIdx = prim.optInt("material", -1)
        val texPath = resolveTexturePath(matIdx)

        // Position
        val posAcc = accessors.getJSONObject(attrs.getInt("POSITION"))
        val posBv = bufferViews.getJSONObject(posAcc.getInt("bufferView"))
        val posOff = posBv.optInt("byteOffset", 0) + posAcc.optInt("byteOffset", 0)
        val posStride = posBv.optInt("byteStride", 12)
        val vCount = posAcc.getInt("count")

        val posBuf = ByteBuffer.allocateDirect(vCount * 3 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        for (i in 0 until vCount) {
          val off = posOff + i * posStride
          val lx = binBuffer.getFloat(off)
          val ly = binBuffer.getFloat(off + 4)
          val lz = binBuffer.getFloat(off + 8)
          val wx = wm[0] * lx + wm[4] * ly + wm[8] * lz + wm[12]
          val wy = wm[1] * lx + wm[5] * ly + wm[9] * lz + wm[13]
          val wz = wm[2] * lx + wm[6] * ly + wm[10] * lz + wm[14]
          posBuf.put((wx - centerX) * scale)
          posBuf.put((wy - minY) * scale)
          posBuf.put((wz - centerZ) * scale)
        }
        posBuf.position(0)

        // Normal
        val normBuf = ByteBuffer.allocateDirect(vCount * 3 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        if (attrs.has("NORMAL")) {
          val normAcc = accessors.getJSONObject(attrs.getInt("NORMAL"))
          val normBv = bufferViews.getJSONObject(normAcc.getInt("bufferView"))
          val normOff = normBv.optInt("byteOffset", 0) + normAcc.optInt("byteOffset", 0)
          val normStride = normBv.optInt("byteStride", 12)
          for (i in 0 until vCount) {
            val off = normOff + i * normStride
            val lx = binBuffer.getFloat(off)
            val ly = binBuffer.getFloat(off + 4)
            val lz = binBuffer.getFloat(off + 8)
            val wx = wm[0] * lx + wm[4] * ly + wm[8] * lz
            val wy = wm[1] * lx + wm[5] * ly + wm[9] * lz
            val wz = wm[2] * lx + wm[6] * ly + wm[10] * lz
            val len = sqrt(wx * wx + wy * wy + wz * wz).coerceAtLeast(1e-6f)
            normBuf.put(wx / len)
            normBuf.put(wy / len)
            normBuf.put(wz / len)
          }
        } else {
          repeat(vCount) { normBuf.put(0f); normBuf.put(1f); normBuf.put(0f) }
        }
        normBuf.position(0)

        // UV
        val uvBuf = ByteBuffer.allocateDirect(vCount * 2 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        if (attrs.has("TEXCOORD_0")) {
          val uvAcc = accessors.getJSONObject(attrs.getInt("TEXCOORD_0"))
          val uvBv = bufferViews.getJSONObject(uvAcc.getInt("bufferView"))
          val uvOff = uvBv.optInt("byteOffset", 0) + uvAcc.optInt("byteOffset", 0)
          val uvStride = uvBv.optInt("byteStride", 8)
          for (i in 0 until vCount) {
            val off = uvOff + i * uvStride
            uvBuf.put(binBuffer.getFloat(off))
            uvBuf.put(binBuffer.getFloat(off + 4))
          }
        } else {
          repeat(vCount) { uvBuf.put(0f); uvBuf.put(0f) }
        }
        uvBuf.position(0)

        // Indices
        val idxAcc = accessors.getJSONObject(prim.getInt("indices"))
        val idxBv = bufferViews.getJSONObject(idxAcc.getInt("bufferView"))
        val idxOff = idxBv.optInt("byteOffset", 0) + idxAcc.optInt("byteOffset", 0)
        val idxCount = idxAcc.getInt("count")
        val compType = idxAcc.getInt("componentType")
        val idxBuf = ByteBuffer.allocateDirect(idxCount * 2).order(ByteOrder.nativeOrder()).asShortBuffer()
        when (compType) {
          5125 -> { // UNSIGNED_INT -> safe downcast (max vertex count per mesh is 12,665 < 65,535)
            for (i in 0 until idxCount) idxBuf.put(binBuffer.getInt(idxOff + i * 4).toShort())
          }
          5123 -> { // UNSIGNED_SHORT
            for (i in 0 until idxCount) idxBuf.put(binBuffer.getShort(idxOff + i * 2))
          }
          else -> { // UNSIGNED_BYTE
            for (i in 0 until idxCount) idxBuf.put((binBuffer.get(idxOff + i).toInt() and 0xFF).toShort())
          }
        }
        idxBuf.position(0)

        // materialKind: 0=hair, 1=body skin/veil, 2=dress, 3=face/eyes/mouth, 4=eye mask
        val matKind = when (matIdx) {
          0 -> 0
          1 -> 1
          2 -> 2
          3 -> 3
          4 -> 4
          else -> 2
        }
        parts.add(
          GltfMeshPart(
            name = meshName,
            texturePath = texPath,
            positions = posBuf,
            normals = normBuf,
            uvs = uvBuf,
            indices = idxBuf,
            indexCount = idxCount,
            materialKind = matKind,
            meshIndex = meshIdx,
          ),
        )
      }
    }

    return LoadedGltfModel(
      parts = parts,
      textures = textureMap,
      minY = 0f,
      maxY = 2.0f,
    )
  }

  private fun identityMatrix(): FloatArray = floatArrayOf(
    1f, 0f, 0f, 0f,
    0f, 1f, 0f, 0f,
    0f, 0f, 1f, 0f,
    0f, 0f, 0f, 1f,
  )

  private fun multiplyMatrix4(a: FloatArray, b: FloatArray): FloatArray {
    val out = FloatArray(16)
    for (c in 0 until 4) {
      for (r in 0 until 4) {
        var sum = 0f
        for (k in 0 until 4) {
          sum += a[k * 4 + r] * b[c * 4 + k]
        }
        out[c * 4 + r] = sum
      }
    }
    return out
  }
}
