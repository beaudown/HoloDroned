package com.holodroned.app.render

import com.google.android.filament.Box
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndexBuffer
import com.google.android.filament.MaterialInstance
import com.google.android.filament.RenderableManager
import com.google.android.filament.VertexBuffer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Procedural high-resolution 3D mesh factory with exact per-vertex TBN tangent
 * quaternions for crisp Filament PBR shading, specular bevel highlights, and SSAO.
 */
class MeshFactory(private val engine: Engine) {

    private data class MeshBuffers(
        val vb: VertexBuffer,
        val ib: IndexBuffer,
        val bounds: Box
    )

    private val cubeMesh: MeshBuffers = buildBox()
    private val roundedBoxMesh: MeshBuffers = buildRoundedBox(subdiv = 5, radius = 0.14f)
    private val sphereMesh: MeshBuffers = buildSphere(stacks = 16, slices = 24)
    private val cylinderMesh: MeshBuffers = buildCylinder(slices = 32)
    private val torusMesh: MeshBuffers = buildTorus(majorSegs = 40, minorSegs = 14, majorR = 0.5f, minorR = 0.026f)

    fun createBoxEntity(
        materialInstance: MaterialInstance,
        castShadows: Boolean = true,
        receiveShadows: Boolean = true
    ): Int = createEntity(cubeMesh, materialInstance, castShadows, receiveShadows)

    fun createRoundedBoxEntity(
        materialInstance: MaterialInstance,
        castShadows: Boolean = true,
        receiveShadows: Boolean = true
    ): Int = createEntity(roundedBoxMesh, materialInstance, castShadows, receiveShadows)

    fun createSphereEntity(
        materialInstance: MaterialInstance,
        castShadows: Boolean = true,
        receiveShadows: Boolean = true
    ): Int = createEntity(sphereMesh, materialInstance, castShadows, receiveShadows)

    fun createCylinderEntity(
        materialInstance: MaterialInstance,
        castShadows: Boolean = true,
        receiveShadows: Boolean = true
    ): Int = createEntity(cylinderMesh, materialInstance, castShadows, receiveShadows)

    fun createTorusEntity(
        materialInstance: MaterialInstance,
        castShadows: Boolean = false,
        receiveShadows: Boolean = false
    ): Int = createEntity(torusMesh, materialInstance, castShadows, receiveShadows)

    private fun createEntity(
        mesh: MeshBuffers,
        materialInstance: MaterialInstance,
        castShadows: Boolean,
        receiveShadows: Boolean
    ): Int {
        val entity = EntityManager.get().create()
        RenderableManager.Builder(1)
            .boundingBox(mesh.bounds)
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, mesh.vb, mesh.ib)
            .material(0, materialInstance)
            .castShadows(castShadows)
            .receiveShadows(receiveShadows)
            .build(engine, entity)
        engine.transformManager.create(entity)
        return entity
    }

    private fun uploadMesh(
        positions: FloatArray,
        normals: FloatArray,
        indices: ShortArray,
        bounds: Box
    ): MeshBuffers {
        val vCount = positions.size / 3
        val tangents = FloatArray(vCount * 4)
        for (i in 0 until vCount) {
            normalToTangentQuat(
                normals[i * 3],
                normals[i * 3 + 1],
                normals[i * 3 + 2],
                tangents,
                i * 4
            )
        }
        val vBuf = ByteBuffer.allocateDirect(positions.size * 4).order(ByteOrder.nativeOrder()).apply {
            asFloatBuffer().put(positions)
        }
        val tBuf = ByteBuffer.allocateDirect(tangents.size * 4).order(ByteOrder.nativeOrder()).apply {
            asFloatBuffer().put(tangents)
        }
        val iBuf = ByteBuffer.allocateDirect(indices.size * 2).order(ByteOrder.nativeOrder()).apply {
            asShortBuffer().put(indices)
        }
        val vb = VertexBuffer.Builder()
            .vertexCount(vCount)
            .bufferCount(2)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 12)
            .attribute(VertexBuffer.VertexAttribute.TANGENTS, 1, VertexBuffer.AttributeType.FLOAT4, 0, 16)
            .build(engine)
        vb.setBufferAt(engine, 0, vBuf)
        vb.setBufferAt(engine, 1, tBuf)

        val ib = IndexBuffer.Builder()
            .indexCount(indices.size)
            .bufferType(IndexBuffer.Builder.IndexType.USHORT)
            .build(engine)
        ib.setBuffer(engine, iBuf)
        return MeshBuffers(vb, ib, bounds)
    }

    /**
     * Converts a unit surface normal N into a right-handed TBN rotation quaternion (x, y, z, w)
     * as expected by Filament's VertexAttribute.TANGENTS.
     */
    private fun normalToTangentQuat(nxIn: Float, nyIn: Float, nzIn: Float, out: FloatArray, off: Int) {
        val nLen = sqrt(nxIn * nxIn + nyIn * nyIn + nzIn * nzIn).coerceAtLeast(1e-6f)
        val nx = nxIn / nLen
        val ny = nyIn / nLen
        val nz = nzIn / nLen

        // Choose a non-parallel reference axis for tangent T
        val upX: Float; val upY: Float; val upZ: Float
        if (abs(ny) < 0.99f) { upX = 0f; upY = 1f; upZ = 0f }
        else { upX = 1f; upY = 0f; upZ = 0f }

        // T = normalize(up x N)
        var tx = upY * nz - upZ * ny
        var ty = upZ * nx - upX * nz
        var tz = upX * ny - upY * nx
        val tLen = sqrt(tx * tx + ty * ty + tz * tz).coerceAtLeast(1e-6f)
        tx /= tLen; ty /= tLen; tz /= tLen

        // B = N x T
        val bx = ny * tz - nz * ty
        val by = nz * tx - nx * tz
        val bz = nx * ty - ny * tx

        // Rotation matrix columns: [T, B, N]
        val m00 = tx; val m01 = bx; val m02 = nx
        val m10 = ty; val m11 = by; val m12 = ny
        val m20 = tz; val m21 = bz; val m22 = nz

        val trace = m00 + m11 + m22
        var qx: Float; var qy: Float; var qz: Float; var qw: Float
        if (trace > 0f) {
            val s = sqrt(trace + 1f) * 2f
            qw = 0.25f * s
            qx = (m21 - m12) / s
            qy = (m02 - m20) / s
            qz = (m10 - m01) / s
        } else if (m00 > m11 && m00 > m22) {
            val s = sqrt(1f + m00 - m11 - m22) * 2f
            qw = (m21 - m12) / s
            qx = 0.25f * s
            qy = (m01 + m10) / s
            qz = (m02 + m20) / s
        } else if (m11 > m22) {
            val s = sqrt(1f + m11 - m00 - m22) * 2f
            qw = (m02 - m20) / s
            qx = (m01 + m10) / s
            qy = 0.25f * s
            qz = (m12 + m21) / s
        } else {
            val s = sqrt(1f + m22 - m00 - m11) * 2f
            qw = (m10 - m01) / s
            qx = (m02 + m20) / s
            qy = (m12 + m21) / s
            qz = 0.25f * s
        }
        val qLen = sqrt(qx * qx + qy * qy + qz * qz + qw * qw).coerceAtLeast(1e-6f)
        out[off] = qx / qLen
        out[off + 1] = qy / qLen
        out[off + 2] = qz / qLen
        out[off + 3] = qw / qLen
    }

    private fun buildBox(): MeshBuffers {
        val positions = floatArrayOf(
            -0.5f, -0.5f,  0.5f,   0.5f, -0.5f,  0.5f,   0.5f,  0.5f,  0.5f,  -0.5f,  0.5f,  0.5f,
             0.5f, -0.5f, -0.5f,  -0.5f, -0.5f, -0.5f,  -0.5f,  0.5f, -0.5f,   0.5f,  0.5f, -0.5f,
            -0.5f,  0.5f,  0.5f,   0.5f,  0.5f,  0.5f,   0.5f,  0.5f, -0.5f,  -0.5f,  0.5f, -0.5f,
            -0.5f, -0.5f, -0.5f,   0.5f, -0.5f, -0.5f,   0.5f, -0.5f,  0.5f,  -0.5f, -0.5f,  0.5f,
             0.5f, -0.5f,  0.5f,   0.5f, -0.5f, -0.5f,   0.5f,  0.5f, -0.5f,   0.5f,  0.5f,  0.5f,
            -0.5f, -0.5f, -0.5f,  -0.5f, -0.5f,  0.5f,  -0.5f,  0.5f,  0.5f,  -0.5f,  0.5f, -0.5f
        )
        val normals = floatArrayOf(
            0f, 0f, 1f,  0f, 0f, 1f,  0f, 0f, 1f,  0f, 0f, 1f,
            0f, 0f, -1f, 0f, 0f, -1f, 0f, 0f, -1f, 0f, 0f, -1f,
            0f, 1f, 0f,  0f, 1f, 0f,  0f, 1f, 0f,  0f, 1f, 0f,
            0f, -1f, 0f, 0f, -1f, 0f, 0f, -1f, 0f, 0f, -1f, 0f,
            1f, 0f, 0f,  1f, 0f, 0f,  1f, 0f, 0f,  1f, 0f, 0f,
            -1f, 0f, 0f, -1f, 0f, 0f, -1f, 0f, 0f, -1f, 0f, 0f
        )
        val indices = shortArrayOf(
            0, 1, 2, 0, 2, 3,
            4, 5, 6, 4, 6, 7,
            8, 9, 10, 8, 10, 11,
            12, 13, 14, 12, 14, 15,
            16, 17, 18, 16, 18, 19,
            20, 21, 22, 20, 22, 23
        )
        return uploadMesh(positions, normals, indices, Box(0f, 0f, 0f, 0.5f, 0.5f, 0.5f))
    }

    /**
     * Subdivided unit cube projected onto a smooth beveled box of corner radius `radius`.
     * Flat centers remain sharp while all 12 edges and 8 corners catch soft specular highlights.
     */
    private fun buildRoundedBox(subdiv: Int, radius: Float): MeshBuffers {
        val grid = subdiv + 1
        val posList = ArrayList<Float>(6 * grid * grid * 3)
        val normList = ArrayList<Float>(6 * grid * grid * 3)
        val idxList = ArrayList<Short>(6 * subdiv * subdiv * 6)
        val inner = 0.5f - radius

        // Each face: (origin, uAxis, vAxis)
        val faces = arrayOf(
            arrayOf(floatArrayOf(0f, 0f, 0.5f),  floatArrayOf(1f, 0f, 0f),  floatArrayOf(0f, 1f, 0f)),  // +Z
            arrayOf(floatArrayOf(0f, 0f, -0.5f), floatArrayOf(-1f, 0f, 0f), floatArrayOf(0f, 1f, 0f)),  // -Z
            arrayOf(floatArrayOf(0f, 0.5f, 0f),  floatArrayOf(1f, 0f, 0f),  floatArrayOf(0f, 0f, -1f)), // +Y
            arrayOf(floatArrayOf(0f, -0.5f, 0f), floatArrayOf(1f, 0f, 0f),  floatArrayOf(0f, 0f, 1f)),  // -Y
            arrayOf(floatArrayOf(0.5f, 0f, 0f),  floatArrayOf(0f, 0f, -1f), floatArrayOf(0f, 1f, 0f)),  // +X
            arrayOf(floatArrayOf(-0.5f, 0f, 0f), floatArrayOf(0f, 0f, 1f),  floatArrayOf(0f, 1f, 0f))   // -X
        )

        for (f in faces.indices) {
            val baseVertex = f * grid * grid
            val o = faces[f][0]
            val uA = faces[f][1]
            val vA = faces[f][2]
            for (iy in 0 until grid) {
                val v = (iy.toFloat() / subdiv) - 0.5f
                for (ix in 0 until grid) {
                    val u = (ix.toFloat() / subdiv) - 0.5f
                    val px = o[0] + u * uA[0] + v * vA[0]
                    val py = o[1] + u * uA[1] + v * vA[1]
                    val pz = o[2] + u * uA[2] + v * vA[2]

                    val cx = px.coerceIn(-inner, inner)
                    val cy = py.coerceIn(-inner, inner)
                    val cz = pz.coerceIn(-inner, inner)

                    val dx = px - cx
                    val dy = py - cy
                    val dz = pz - cz
                    val dLen = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-6f)
                    val nx = dx / dLen
                    val ny = dy / dLen
                    val nz = dz / dLen

                    posList.add(cx + nx * radius)
                    posList.add(cy + ny * radius)
                    posList.add(cz + nz * radius)
                    normList.add(nx)
                    normList.add(ny)
                    normList.add(nz)
                }
            }
            for (iy in 0 until subdiv) {
                for (ix in 0 until subdiv) {
                    val a = (baseVertex + iy * grid + ix).toShort()
                    val b = (baseVertex + iy * grid + ix + 1).toShort()
                    val c = (baseVertex + (iy + 1) * grid + ix + 1).toShort()
                    val d = (baseVertex + (iy + 1) * grid + ix).toShort()
                    idxList.add(a); idxList.add(b); idxList.add(c)
                    idxList.add(a); idxList.add(c); idxList.add(d)
                }
            }
        }
        return uploadMesh(
            posList.toFloatArray(),
            normList.toFloatArray(),
            idxList.toShortArray(),
            Box(0f, 0f, 0f, 0.5f, 0.5f, 0.5f)
        )
    }

    private fun buildSphere(stacks: Int, slices: Int): MeshBuffers {
        val posList = ArrayList<Float>()
        val normList = ArrayList<Float>()
        val idxList = ArrayList<Short>()

        for (i in 0..stacks) {
            val phi = PI * i / stacks
            val sinP = sin(phi).toFloat()
            val cosP = cos(phi).toFloat()
            for (j in 0..slices) {
                val theta = 2.0 * PI * j / slices
                val nx = sinP * cos(theta).toFloat()
                val ny = cosP
                val nz = sinP * sin(theta).toFloat()
                posList.add(nx * 0.5f); posList.add(ny * 0.5f); posList.add(nz * 0.5f)
                normList.add(nx); normList.add(ny); normList.add(nz)
            }
        }
        val stride = slices + 1
        for (i in 0 until stacks) {
            for (j in 0 until slices) {
                val a = (i * stride + j).toShort()
                val b = ((i + 1) * stride + j).toShort()
                val c = ((i + 1) * stride + j + 1).toShort()
                val d = (i * stride + j + 1).toShort()
                idxList.add(a); idxList.add(d); idxList.add(b)
                idxList.add(b); idxList.add(d); idxList.add(c)
            }
        }
        return uploadMesh(
            posList.toFloatArray(),
            normList.toFloatArray(),
            idxList.toShortArray(),
            Box(0f, 0f, 0f, 0.5f, 0.5f, 0.5f)
        )
    }

    private fun buildCylinder(slices: Int): MeshBuffers {
        val posList = ArrayList<Float>()
        val normList = ArrayList<Float>()
        val idxList = ArrayList<Short>()

        // Side wall
        val sideBase = 0
        for (i in 0..slices) {
            val a = (2.0 * PI * i / slices).toFloat()
            val nx = cos(a)
            val nz = sin(a)
            posList.add(nx * 0.5f); posList.add(-0.5f); posList.add(nz * 0.5f)
            normList.add(nx); normList.add(0f); normList.add(nz)
            posList.add(nx * 0.5f); posList.add(0.5f); posList.add(nz * 0.5f)
            normList.add(nx); normList.add(0f); normList.add(nz)
        }
        for (i in 0 until slices) {
            val b0 = (sideBase + i * 2).toShort()
            val t0 = (sideBase + i * 2 + 1).toShort()
            val b1 = (sideBase + (i + 1) * 2).toShort()
            val t1 = (sideBase + (i + 1) * 2 + 1).toShort()
            idxList.add(b0); idxList.add(t0); idxList.add(b1)
            idxList.add(b1); idxList.add(t0); idxList.add(t1)
        }

        // Top cap (+Y)
        val topCenter = (posList.size / 3).toShort()
        posList.add(0f); posList.add(0.5f); posList.add(0f)
        normList.add(0f); normList.add(1f); normList.add(0f)
        val topRing = posList.size / 3
        for (i in 0..slices) {
            val a = (2.0 * PI * i / slices).toFloat()
            posList.add(cos(a) * 0.5f); posList.add(0.5f); posList.add(sin(a) * 0.5f)
            normList.add(0f); normList.add(1f); normList.add(0f)
        }
        for (i in 0 until slices) {
            idxList.add(topCenter)
            idxList.add((topRing + i + 1).toShort())
            idxList.add((topRing + i).toShort())
        }

        // Bottom cap (-Y)
        val botCenter = (posList.size / 3).toShort()
        posList.add(0f); posList.add(-0.5f); posList.add(0f)
        normList.add(0f); normList.add(-1f); normList.add(0f)
        val botRing = posList.size / 3
        for (i in 0..slices) {
            val a = (2.0 * PI * i / slices).toFloat()
            posList.add(cos(a) * 0.5f); posList.add(-0.5f); posList.add(sin(a) * 0.5f)
            normList.add(0f); normList.add(-1f); normList.add(0f)
        }
        for (i in 0 until slices) {
            idxList.add(botCenter)
            idxList.add((botRing + i).toShort())
            idxList.add((botRing + i + 1).toShort())
        }

        return uploadMesh(
            posList.toFloatArray(),
            normList.toFloatArray(),
            idxList.toShortArray(),
            Box(0f, 0f, 0f, 0.5f, 0.5f, 0.5f)
        )
    }

    private fun buildTorus(majorSegs: Int, minorSegs: Int, majorR: Float, minorR: Float): MeshBuffers {
        val posList = ArrayList<Float>()
        val normList = ArrayList<Float>()
        val idxList = ArrayList<Short>()

        for (i in 0..majorSegs) {
            val u = (2.0 * PI * i / majorSegs).toFloat()
            val cosU = cos(u)
            val sinU = sin(u)
            for (j in 0..minorSegs) {
                val v = (2.0 * PI * j / minorSegs).toFloat()
                val cosV = cos(v)
                val sinV = sin(v)
                val r = majorR + minorR * cosV
                posList.add(r * cosU)
                posList.add(minorR * sinV)
                posList.add(r * sinU)
                normList.add(cosV * cosU)
                normList.add(sinV)
                normList.add(cosV * sinU)
            }
        }
        val stride = minorSegs + 1
        for (i in 0 until majorSegs) {
            for (j in 0 until minorSegs) {
                val a = (i * stride + j).toShort()
                val b = ((i + 1) * stride + j).toShort()
                val c = ((i + 1) * stride + j + 1).toShort()
                val d = (i * stride + j + 1).toShort()
                idxList.add(a); idxList.add(b); idxList.add(c)
                idxList.add(a); idxList.add(c); idxList.add(d)
            }
        }
        val ext = majorR + minorR
        return uploadMesh(
            posList.toFloatArray(),
            normList.toFloatArray(),
            idxList.toShortArray(),
            Box(0f, 0f, 0f, ext, minorR, ext)
        )
    }

    fun destroy() {
        listOf(cubeMesh, roundedBoxMesh, sphereMesh, cylinderMesh, torusMesh).forEach {
            engine.destroyVertexBuffer(it.vb)
            engine.destroyIndexBuffer(it.ib)
        }
    }
}
