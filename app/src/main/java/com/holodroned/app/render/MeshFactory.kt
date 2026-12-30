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
 * Minimal procedural mesh builder (unit cube + plane) so Tinyfolk-style
 * procedural puppets, lanterns, and stage floors render cleanly with zero external mesh files.
 */
class MeshFactory(private val engine: Engine) {
    private val cubeVb: VertexBuffer
    private val cubeIb: IndexBuffer

    init {
        // 24 vertices (pos xyz + tangents/normals packed as 4-float quaternion -> using simple pos+normal)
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
        val iBuf = ByteBuffer.allocateDirect(indices.size * 2).order(ByteOrder.nativeOrder()).apply {
            asShortBuffer().put(indices)
        }
        cubeVb = VertexBuffer.Builder()
            .vertexCount(24)
            .bufferCount(1)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 12)
            .build(engine)
        cubeVb.setBufferAt(engine, 0, vBuf)

        cubeIb = IndexBuffer.Builder()
            .indexCount(indices.size)
            .bufferType(IndexBuffer.Builder.IndexType.USHORT)
            .build(engine)
        cubeIb.setBuffer(engine, iBuf)
    }

    fun createBoxEntity(materialInstance: MaterialInstance, castShadows: Boolean = true): Int {
        val entity = EntityManager.get().create()
        RenderableManager.Builder(1)
            .boundingBox(Box(0f, 0f, 0f, 0.5f, 0.5f, 0.5f))
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, cubeVb, cubeIb)
            .material(0, materialInstance)
            .castShadows(castShadows)
            .receiveShadows(true)
            .build(engine, entity)
        engine.transformManager.create(entity)
        return entity
    }

    fun destroy() {
        engine.destroyVertexBuffer(cubeVb)
        engine.destroyIndexBuffer(cubeIb)
    }
}
