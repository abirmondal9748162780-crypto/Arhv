package com.example.scene3d

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class SimpleMesh(
  val positions: FloatBuffer,
  val normals: FloatBuffer,
  val uvs: FloatBuffer,
  val vertexCount: Int,
)

class PointCloud(
  val positions: FloatBuffer,
  val sizes: FloatBuffer,
  val phases: FloatBuffer,
  val count: Int,
)

object MoonSceneGeometry {

  /** Unit sphere centered at origin, radius = 1. */
  fun createSphere(latBands: Int = 14, lonBands: Int = 20): SimpleMesh {
    val pos = ArrayList<Float>()
    val norm = ArrayList<Float>()
    val uv = ArrayList<Float>()

    fun addVert(lat: Int, lon: Int) {
      val theta = lat * PI / latBands
      val phi = lon * 2.0 * PI / lonBands
      val sinT = sin(theta).toFloat()
      val cosT = cos(theta).toFloat()
      val sinP = sin(phi).toFloat()
      val cosP = cos(phi).toFloat()
      val x = cosP * sinT
      val y = cosT
      val z = sinP * sinT
      pos.add(x); pos.add(y); pos.add(z)
      norm.add(x); norm.add(y); norm.add(z)
      uv.add(lon.toFloat() / lonBands)
      uv.add(lat.toFloat() / latBands)
    }

    for (lat in 0 until latBands) {
      for (lon in 0 until lonBands) {
        addVert(lat, lon); addVert(lat + 1, lon); addVert(lat + 1, lon + 1)
        addVert(lat, lon); addVert(lat + 1, lon + 1); addVert(lat, lon + 1)
      }
    }
    return SimpleMesh(toFloatBuffer(pos), toFloatBuffer(norm), toFloatBuffer(uv), pos.size / 3)
  }

  /** Flat white marble/alabaster moon-stone ground disc lying on Y = 0. */
  fun createGroundDisc(radius: Float = 18f, segments: Int = 84): SimpleMesh {
    val pos = ArrayList<Float>()
    val norm = ArrayList<Float>()
    val uv = ArrayList<Float>()

    for (i in 0 until segments) {
      val a0 = (i * 2.0 * PI / segments).toFloat()
      val a1 = ((i + 1) * 2.0 * PI / segments).toFloat()
      pos.add(0f); pos.add(0f); pos.add(0f)
      norm.add(0f); norm.add(1f); norm.add(0f)
      uv.add(0.5f); uv.add(0.5f)
      val x0 = cos(a0); val z0 = sin(a0)
      pos.add(x0 * radius); pos.add(0f); pos.add(z0 * radius)
      norm.add(0f); norm.add(1f); norm.add(0f)
      uv.add(0.5f + x0 * 0.5f); uv.add(0.5f + z0 * 0.5f)
      val x1 = cos(a1); val z1 = sin(a1)
      pos.add(x1 * radius); pos.add(0f); pos.add(z1 * radius)
      norm.add(0f); norm.add(1f); norm.add(0f)
      uv.add(0.5f + x1 * 0.5f); uv.add(0.5f + z1 * 0.5f)
    }
    return SimpleMesh(toFloatBuffer(pos), toFloatBuffer(norm), toFloatBuffer(uv), pos.size / 3)
  }

  /** Simple quad facing +Z with UVs [0..1] for moon glow billboards and halos. */
  fun createQuad(): SimpleMesh {
    val p = floatArrayOf(
      -1f, -1f, 0f, 1f, -1f, 0f, 1f, 1f, 0f,
      -1f, -1f, 0f, 1f, 1f, 0f, -1f, 1f, 0f,
    )
    val n = floatArrayOf(
      0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f,
      0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f,
    )
    val u = floatArrayOf(
      0f, 1f, 1f, 1f, 1f, 0f,
      0f, 1f, 1f, 0f, 0f, 0f,
    )
    return SimpleMesh(toFloatBuffer(p), toFloatBuffer(n), toFloatBuffer(u), 6)
  }

  /** Thin torus ring used for Kuuhenki halos and celestial astrolabe rings behind Columbina. */
  fun createTorus(majorRadius: Float = 1f, minorRadius: Float = 0.08f, majorSegs: Int = 36, minorSegs: Int = 8): SimpleMesh {
    val pos = ArrayList<Float>()
    val norm = ArrayList<Float>()
    val uv = ArrayList<Float>()

    fun addV(i: Int, j: Int) {
      val u = (i * 2.0 * PI / majorSegs).toFloat()
      val v = (j * 2.0 * PI / minorSegs).toFloat()
      val cu = cos(u); val su = sin(u)
      val cv = cos(v); val sv = sin(v)
      val x = (majorRadius + minorRadius * cv) * cu
      val y = minorRadius * sv
      val z = (majorRadius + minorRadius * cv) * su
      pos.add(x); pos.add(y); pos.add(z)
      norm.add(cv * cu); norm.add(sv); norm.add(cv * su)
      uv.add(i.toFloat() / majorSegs); uv.add(j.toFloat() / minorSegs)
    }

    for (i in 0 until majorSegs) {
      for (j in 0 until minorSegs) {
        addV(i, j); addV(i + 1, j); addV(i + 1, j + 1)
        addV(i, j); addV(i + 1, j + 1); addV(i, j + 1)
      }
    }
    return SimpleMesh(toFloatBuffer(pos), toFloatBuffer(norm), toFloatBuffer(uv), pos.size / 3)
  }

  /** Carved fluted stone column cylinder from Y=0 to Y=1 (radius=1). */
  fun createColumn(sides: Int = 14): SimpleMesh {
    val pos = ArrayList<Float>()
    val norm = ArrayList<Float>()
    val uv = ArrayList<Float>()

    for (i in 0 until sides) {
      val a0 = (i * 2.0 * PI / sides).toFloat()
      val a1 = ((i + 1) * 2.0 * PI / sides).toFloat()
      val x0 = cos(a0); val z0 = sin(a0)
      val x1 = cos(a1); val z1 = sin(a1)
      // subtle taper & fluting feel
      val rTop = 0.88f
      fun emit(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, u: Float, v: Float) {
        pos.add(x); pos.add(y); pos.add(z)
        norm.add(nx); norm.add(ny); norm.add(nz)
        uv.add(u); uv.add(v)
      }
      // Side quad
      emit(x0, 0f, z0, x0, 0f, z0, i.toFloat() / sides, 0f)
      emit(x1, 0f, z1, x1, 0f, z1, (i + 1).toFloat() / sides, 0f)
      emit(x1 * rTop, 1f, z1 * rTop, x1, 0.1f, z1, (i + 1).toFloat() / sides, 1f)

      emit(x0, 0f, z0, x0, 0f, z0, i.toFloat() / sides, 0f)
      emit(x1 * rTop, 1f, z1 * rTop, x1, 0.1f, z1, (i + 1).toFloat() / sides, 1f)
      emit(x0 * rTop, 1f, z0 * rTop, x0, 0.1f, z0, i.toFloat() / sides, 1f)

      // Top cap
      emit(0f, 1f, 0f, 0f, 1f, 0f, 0.5f, 0.5f)
      emit(x0 * rTop, 1f, z0 * rTop, 0f, 1f, 0f, 0.5f + x0 * 0.5f, 0.5f + z0 * 0.5f)
      emit(x1 * rTop, 1f, z1 * rTop, 0f, 1f, 0f, 0.5f + x1 * 0.5f, 0.5f + z1 * 0.5f)
    }
    return SimpleMesh(toFloatBuffer(pos), toFloatBuffer(norm), toFloatBuffer(uv), pos.size / 3)
  }

  /** Faceted frost quartz crystal shard rising from Y=0 to Y=1. */
  fun createCrystal(sides: Int = 6): SimpleMesh {
    val pos = ArrayList<Float>()
    val norm = ArrayList<Float>()
    val uv = ArrayList<Float>()

    for (i in 0 until sides) {
      val a0 = (i * 2.0 * PI / sides).toFloat()
      val a1 = ((i + 1) * 2.0 * PI / sides).toFloat()
      val x0 = cos(a0); val z0 = sin(a0)
      val x1 = cos(a1); val z1 = sin(a1)
      val mx = (x0 + x1) * 0.5f; val mz = (z0 + z1) * 0.5f
      fun emit(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float) {
        pos.add(x); pos.add(y); pos.add(z)
        norm.add(nx); norm.add(ny); norm.add(nz)
        uv.add(0.5f); uv.add(y)
      }
      // Body prism
      emit(x0 * 0.65f, 0f, z0 * 0.65f, x0, 0.1f, z0)
      emit(x1 * 0.65f, 0f, z1 * 0.65f, x1, 0.1f, z1)
      emit(x1 * 0.48f, 0.68f, z1 * 0.48f, x1, 0.25f, z1)

      emit(x0 * 0.65f, 0f, z0 * 0.65f, x0, 0.1f, z0)
      emit(x1 * 0.48f, 0.68f, z1 * 0.48f, x1, 0.25f, z1)
      emit(x0 * 0.48f, 0.68f, z0 * 0.48f, x0, 0.25f, z0)

      // Tapered crystal spire tip
      emit(x0 * 0.48f, 0.68f, z0 * 0.48f, mx, 0.65f, mz)
      emit(x1 * 0.48f, 0.68f, z1 * 0.48f, mx, 0.65f, mz)
      emit(0f, 1.0f, 0f, mx, 0.78f, mz)
    }
    return SimpleMesh(toFloatBuffer(pos), toFloatBuffer(norm), toFloatBuffer(uv), pos.size / 3)
  }

  /** 6-petal Silvermoon Hall lotus blossom mesh centered at origin. */
  fun createFlowerBloom(petalCount: Int = 6): SimpleMesh {
    val pos = ArrayList<Float>()
    val norm = ArrayList<Float>()
    val uv = ArrayList<Float>()

    for (i in 0 until petalCount) {
      val angle = (i * 2.0 * PI / petalCount).toFloat()
      val ca = cos(angle); val sa = sin(angle)
      val px = -sa; val pz = ca
      val len = 0.145f
      val halfW = 0.048f
      val lift = 0.072f
      val bx = ca * 0.015f; val bz = sa * 0.015f
      val mlX = ca * 0.078f - px * halfW; val mlZ = sa * 0.078f - pz * halfW
      val mrX = ca * 0.078f + px * halfW; val mrZ = sa * 0.078f + pz * halfW
      val tipX = ca * len; val tipZ = sa * len

      fun emit(x: Float, y: Float, z: Float, u: Float, v: Float) {
        pos.add(x); pos.add(y); pos.add(z)
        norm.add(ca * 0.25f); norm.add(0.96f); norm.add(sa * 0.25f)
        uv.add(u); uv.add(v)
      }
      emit(bx, 0.01f, bz, 0.5f, 0f)
      emit(mlX, 0.045f, mlZ, 0f, 0.55f)
      emit(tipX, lift, tipZ, 0.5f, 1f)
      emit(bx, 0.01f, bz, 0.5f, 0f)
      emit(tipX, lift, tipZ, 0.5f, 1f)
      emit(mrX, 0.045f, mrZ, 1f, 0.55f)
    }
    return SimpleMesh(toFloatBuffer(pos), toFloatBuffer(norm), toFloatBuffer(uv), pos.size / 3)
  }

  /** Starfield scattered across the black night sky. */
  fun createStars(count: Int = 520): PointCloud {
    val rng = Random(4217)
    val pos = FloatArray(count * 3)
    val sizes = FloatArray(count)
    val phases = FloatArray(count)

    for (i in 0 until count) {
      val azimuth = rng.nextFloat() * 2f * PI.toFloat()
      val elev = 0.03f + rng.nextFloat() * (PI.toFloat() * 0.47f)
      val r = 18f + rng.nextFloat() * 9f
      val cosE = cos(elev)
      pos[i * 3] = cos(azimuth) * cosE * r
      pos[i * 3 + 1] = sin(elev) * r + 0.2f
      pos[i * 3 + 2] = sin(azimuth) * cosE * r
      sizes[i] = 2.0f + rng.nextFloat() * rng.nextFloat() * 8.2f
      phases[i] = rng.nextFloat() * 6.283f
    }
    return PointCloud(toFloatBuffer(pos), toFloatBuffer(sizes), toFloatBuffer(phases), count)
  }

  /** Floating luminous moon motes / petals drifting softly around Columbina. */
  fun createMotes(count: Int = 84): PointCloud {
    val rng = Random(9182)
    val pos = FloatArray(count * 3)
    val sizes = FloatArray(count)
    val phases = FloatArray(count)

    for (i in 0 until count) {
      val angle = rng.nextFloat() * 2f * PI.toFloat()
      val dist = 0.45f + rng.nextFloat() * 3.8f
      pos[i * 3] = cos(angle) * dist
      pos[i * 3 + 1] = rng.nextFloat() * 2.9f + 0.08f
      pos[i * 3 + 2] = sin(angle) * dist
      sizes[i] = 3.2f + rng.nextFloat() * 9.0f
      phases[i] = rng.nextFloat() * 6.283f
    }
    return PointCloud(toFloatBuffer(pos), toFloatBuffer(sizes), toFloatBuffer(phases), count)
  }

  private fun toFloatBuffer(list: List<Float>): FloatBuffer =
    toFloatBuffer(FloatArray(list.size) { list[it] })

  private fun toFloatBuffer(arr: FloatArray): FloatBuffer =
    ByteBuffer.allocateDirect(arr.size * 4)
      .order(ByteOrder.nativeOrder())
      .asFloatBuffer()
      .apply { put(arr); position(0) }
}
