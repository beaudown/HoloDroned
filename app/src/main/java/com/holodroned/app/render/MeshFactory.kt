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

/**
 * Procedural unit-cube mesh builder with proper per-face TBN tangent quaternions
 * so Filament lit materials shade smoothly with soft 3D lighting.
 */
class MeshFactory(private val engine: Engine) {
    private val cubeVb: VertexBuffer
    private val cubeIb: IndexBuffer

    init {
        val positions = floatArrayOf(
            // Front (+Z)
            -0.5f, -0.5f,  0.5f,   0.5f, -0.5f,  0.5f,   0.5f,  0.5f,  0.5f,  -0.5f,  0.5f,  0.5f,
            // Back (-Z)
             0.5f, -0.5f, -0.5f,  -0.5f, -0.5f, -0.5f,  -0.5f,  0.5f, -0.5f,   0.5f,  0.5f, -0.5f,
            // Top (+Y)
            -0.5f,  0.5f,  0.5f,   0.5f,  0.5f,  0.5f,   0.5f,  0.5f, -0.5f,  -0.5f,  0.5f, -0.5f,
            // Bottom (-Y)
            -0.5f, -0.5f, -0.5f,   0.5f, -0.5f, -0.5f,   0.5f, -0.5f,  0.5f,  -0.5f, -0.5f,  0.5f,
            // Right (+X)
             0.5f, -0.5f,  0.5f,   0.5f, -0.5f, -0.5f,   0.5f,  0.5f, -0.5f,   0.5f,  0.5f,  0.5f,
            // Left (-X)
            -0.5f, -0.5f, -0.5f,  -0.5f, -0.5f,  0.5f,  -0.5f,  0.5f,  0.5f,  -0.5f,  0.5f, -0.5f
        )

        val h = 0.70710677f
        val faceQuats = arrayOf(
            floatArrayOf(0f, 0f, 0f, 1f),   // Front (+Z)
            floatArrayOf(0f, 1f, 0f, 0f),   // Back (-Z)
            floatArrayOf(-h, 0f, 0f, h),    // Top (+Y)
            floatArrayOf(h, 0f, 0f, h),     // Bottom (-Y)
            floatArrayOf(0f, h, 0f, h),     // Right (+X)
            floatArrayOf(0f, -h, 0f, h)     // Left (-X)
        )
        val tangents = FloatArray(24 * 4)
        for (face in 0 until 6) {
            val q = faceQuats[face]
            for (v in 0 until 4) {
                val base = (face * 4 + v) * 4
                tangents[base] = q[0]
                tangents[base + 1] = q[1]
                tangents[base + 2] = q[2]
                tangents[base + 3] = q[3]
            }
        }

        val indices = shortArrayOf(
            0, 1, 2, 0, 2, 3,
            4, 5, 6, 4, 6, 7,
            8, 9, 10, 8, 10, 11,
            12, 13, 14, 12, 14, 15,
            16, 17, 18, 16, 18, 19,
            20, 21, 22, 20, 22, 23
        )
        val vBuf = ByteBuffer.allocateDirect(positions.size * 4).order(ByteOrder.nativeOrder()).apply {
            asFloatBuffer().put(positions)
        }
        val tBuf = ByteBuffer.allocateDirect(tangents.size * 4).order(ByteOrder.nativeOrder()).apply {
            asFloatBuffer().put(tangents)
        }
        val iBuf = ByteBuffer.allocateDirect(indices.size * 2).order(ByteOrder.nativeOrder()).apply {
            asShortBuffer().put(indices)
        }
        cubeVb = VertexBuffer.Builder()
            .vertexCount(24)
            .bufferCount(2)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 12)
            .attribute(VertexBuffer.VertexAttribute.TANGENTS, 1, VertexBuffer.AttributeType.FLOAT4, 0, 16)
            .build(engine)
        cubeVb.setBufferAt(engine, 0, vBuf)
        cubeVb.setBufferAt(engine, 1, tBuf)

        cubeIb = IndexBuffer.Builder()
            .indexCount(indices.size)
            .bufferType(IndexBuffer.Builder.IndexType.USHORT)
            .build(engine)
        cubeIb.setBuffer(engine, iBuf)
    }

    fun createBoxEntity(
        materialInstance: MaterialInstance,
        castShadows: Boolean = true,
        receiveShadows: Boolean = true
    ): Int {
        val entity = EntityManager.get().create()
        RenderableManager.Builder(1)
            .boundingBox(Box(0f, 0f, 0f, 0.5f, 0.5f, 0.5f))
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, cubeVb, cubeIb)
            .material(0, materialInstance)
            .castShadows(castShadows)
            .receiveShadows(receiveShadows)
            .build(engine, entity)
        engine.transformManager.create(entity)
        return entity
    }

    fun destroy() {
        engine.destroyVertexBuffer(cubeVb)
        engine.destroyIndexBuffer(cubeIb)
    }
}
