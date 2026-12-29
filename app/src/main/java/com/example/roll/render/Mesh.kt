package com.example.roll.render

import android.opengl.GLES30
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer

/**
 * Reusable GPU mesh backed by a VAO, VBO, and IBO.
 * Vertex layout: either pos(3) + normal(3) + uv(2) (stride 8) or pos(3) + uv(2) (stride 5) or pos(2) (stride 2).
 */
class Mesh private constructor(
    private val vaoId: Int,
    private val vboId: Int,
    private val iboId: Int,
    val indexCount: Int,
    private val vertexCount: Int,
    private val hasIndices: Boolean,
) {
    fun draw(mode: Int = GLES30.GL_TRIANGLES) {
        GLES30.glBindVertexArray(vaoId)
        if (hasIndices) {
            GLES30.glDrawElements(mode, indexCount, GLES30.GL_UNSIGNED_SHORT, 0)
        } else {
            GLES30.glDrawArrays(mode, 0, vertexCount)
        }
    }

    fun release() {
        val bufs = intArrayOf(vboId, iboId)
        GLES30.glDeleteBuffers(if (iboId != 0) 2 else 1, bufs, 0)
        val vaos = intArrayOf(vaoId)
        GLES30.glDeleteVertexArrays(1, vaos, 0)
    }

    companion object {
        fun createLit(vertices: FloatArray, indices: ShortArray): Mesh {
            val vaos = IntArray(1)
            GLES30.glGenVertexArrays(1, vaos, 0)
            GLES30.glBindVertexArray(vaos[0])

            val vbos = IntArray(2)
            GLES30.glGenBuffers(2, vbos, 0)

            val vBuf: FloatBuffer = ByteBuffer.allocateDirect(vertices.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .apply {
                    put(vertices)
                    position(0)
                }

            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbos[0])
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vertices.size * 4, vBuf, GLES30.GL_STATIC_DRAW)

            val iBuf: ShortBuffer = ByteBuffer.allocateDirect(indices.size * 2)
                .order(ByteOrder.nativeOrder())
                .asShortBuffer()
                .apply {
                    put(indices)
                    position(0)
                }

            GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, vbos[1])
            GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, indices.size * 2, iBuf, GLES30.GL_STATIC_DRAW)

            val stride = 8 * 4
            GLES30.glEnableVertexAttribArray(0)
            GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
            GLES30.glEnableVertexAttribArray(1)
            GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * 4)
            GLES30.glEnableVertexAttribArray(2)
            GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, stride, 6 * 4)

            GLES30.glBindVertexArray(0)
            return Mesh(vaos[0], vbos[0], vbos[1], indices.size, vertices.size / 8, true)
        }

        fun createUnlitQuad(vertices: FloatArray, indices: ShortArray): Mesh {
            val vaos = IntArray(1)
            GLES30.glGenVertexArrays(1, vaos, 0)
            GLES30.glBindVertexArray(vaos[0])

            val vbos = IntArray(2)
            GLES30.glGenBuffers(2, vbos, 0)

            val vBuf = ByteBuffer.allocateDirect(vertices.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .apply { put(vertices); position(0) }
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbos[0])
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vertices.size * 4, vBuf, GLES30.GL_STATIC_DRAW)

            val iBuf = ByteBuffer.allocateDirect(indices.size * 2)
                .order(ByteOrder.nativeOrder())
                .asShortBuffer()
                .apply { put(indices); position(0) }
            GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, vbos[1])
            GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, indices.size * 2, iBuf, GLES30.GL_STATIC_DRAW)

            val stride = 5 * 4
            GLES30.glEnableVertexAttribArray(0)
            GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
            GLES30.glEnableVertexAttribArray(1)
            GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, stride, 3 * 4)

            GLES30.glBindVertexArray(0)
            return Mesh(vaos[0], vbos[0], vbos[1], indices.size, vertices.size / 5, true)
        }

        fun createSkyQuad(): Mesh {
            val verts = floatArrayOf(
                -1f, -1f,
                1f, -1f,
                1f, 1f,
                -1f, 1f,
            )
            val idx = shortArrayOf(0, 1, 2, 0, 2, 3)

            val vaos = IntArray(1)
            GLES30.glGenVertexArrays(1, vaos, 0)
            GLES30.glBindVertexArray(vaos[0])

            val vbos = IntArray(2)
            GLES30.glGenBuffers(2, vbos, 0)

            val vBuf = ByteBuffer.allocateDirect(verts.size * 4)
                .order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(verts); position(0) }
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbos[0])
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, verts.size * 4, vBuf, GLES30.GL_STATIC_DRAW)

            val iBuf = ByteBuffer.allocateDirect(idx.size * 2)
                .order(ByteOrder.nativeOrder()).asShortBuffer().apply { put(idx); position(0) }
            GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, vbos[1])
            GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, idx.size * 2, iBuf, GLES30.GL_STATIC_DRAW)

            GLES30.glEnableVertexAttribArray(0)
            GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 2 * 4, 0)
            GLES30.glBindVertexArray(0)
            return Mesh(vaos[0], vbos[0], vbos[1], idx.size, 4, true)
        }
    }
}

/**
 * Dynamic VBO/IBO mesh for seamless curved & tapering track deck segments without per-frame allocation.
 */
class DynamicLitMesh(
    private val maxVertices: Int,
    private val maxIndices: Int,
    private val ringSlots: Int = 4,
) {
    private val vaoIds = IntArray(ringSlots)
    private val vboIds = IntArray(ringSlots)
    private val iboIds = IntArray(ringSlots)
    private var slot = 0

    private val vertexArray = FloatArray(maxVertices * 8)
    private val indexArray = ShortArray(maxIndices)
    private val vertexBuffer: FloatBuffer
    private val indexBuffer: ShortBuffer
    var vertexCount = 0
        private set
    var indexCount = 0
        private set

    init {
        vertexBuffer = ByteBuffer.allocateDirect(vertexArray.size * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer()
        indexBuffer = ByteBuffer.allocateDirect(indexArray.size * 2)
            .order(ByteOrder.nativeOrder()).asShortBuffer()

        GLES30.glGenVertexArrays(ringSlots, vaoIds, 0)
        val bufs = IntArray(ringSlots * 2)
        GLES30.glGenBuffers(ringSlots * 2, bufs, 0)

        val stride = 8 * 4
        for (i in 0 until ringSlots) {
            val vbo = bufs[i * 2]
            val ibo = bufs[i * 2 + 1]
            vboIds[i] = vbo
            iboIds[i] = ibo

            GLES30.glBindVertexArray(vaoIds[i])
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vertexArray.size * 4, null, GLES30.GL_STREAM_DRAW)

            GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo)
            GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, indexArray.size * 2, null, GLES30.GL_STREAM_DRAW)

            GLES30.glEnableVertexAttribArray(0)
            GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
            GLES30.glEnableVertexAttribArray(1)
            GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * 4)
            GLES30.glEnableVertexAttribArray(2)
            GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, stride, 6 * 4)
        }
        GLES30.glBindVertexArray(0)
    }

    fun reset() {
        vertexCount = 0
        indexCount = 0
    }

    fun canFit(extraVertices: Int, extraIndices: Int): Boolean =
        vertexCount + extraVertices <= maxVertices &&
            vertexCount + extraVertices <= 32767 &&
            indexCount + extraIndices <= maxIndices

    fun addVertex(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, u: Float, v: Float): Short {
        if (vertexCount >= maxVertices || vertexCount >= 32767) return (vertexCount - 1).coerceAtLeast(0).toShort()
        val base = vertexCount * 8
        vertexArray[base] = x
        vertexArray[base + 1] = y
        vertexArray[base + 2] = z
        vertexArray[base + 3] = nx
        vertexArray[base + 4] = ny
        vertexArray[base + 5] = nz
        vertexArray[base + 6] = u
        vertexArray[base + 7] = v
        return (vertexCount++).toShort()
    }

    fun addTri(a: Short, b: Short, c: Short) {
        if (indexCount + 3 > maxIndices) return
        indexArray[indexCount++] = a
        indexArray[indexCount++] = b
        indexArray[indexCount++] = c
    }

    fun addQuad(a: Short, b: Short, c: Short, d: Short) {
        if (indexCount + 6 > maxIndices) return
        indexArray[indexCount++] = a
        indexArray[indexCount++] = b
        indexArray[indexCount++] = c
        indexArray[indexCount++] = a
        indexArray[indexCount++] = c
        indexArray[indexCount++] = d
    }

    /**
     * Uploads the accumulated vertex/index batch into the next ring slot ONCE and binds its VAO.
     * Returns false if empty. Pair with [drawRange] to issue multiple material/uniform slices
     * from a single GPU upload per frame (zero mid-frame VBO overwrites or TBDR stalls).
     */
    fun uploadOnly(): Boolean {
        if (indexCount == 0 || vertexCount == 0) return false
        val curSlot = slot
        slot = (slot + 1) % ringSlots

        vertexBuffer.position(0)
        vertexBuffer.put(vertexArray, 0, vertexCount * 8)
        vertexBuffer.position(0)

        indexBuffer.position(0)
        indexBuffer.put(indexArray, 0, indexCount)
        indexBuffer.position(0)

        GLES30.glBindVertexArray(vaoIds[curSlot])
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboIds[curSlot])
        GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, vertexCount * 8 * 4, vertexBuffer)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, iboIds[curSlot])
        GLES30.glBufferSubData(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0, indexCount * 2, indexBuffer)
        return true
    }

    fun drawRange(startIndex: Int, count: Int) {
        if (count <= 0) return
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, count, GLES30.GL_UNSIGNED_SHORT, startIndex * 2)
    }

    fun uploadAndDraw() {
        if (uploadOnly()) {
            GLES30.glDrawElements(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_SHORT, 0)
        }
    }

    fun release() {
        GLES30.glDeleteBuffers(ringSlots, vboIds, 0)
        GLES30.glDeleteBuffers(ringSlots, iboIds, 0)
        GLES30.glDeleteVertexArrays(ringSlots, vaoIds, 0)
    }
}

/**
 * Ring-buffered batched quad mesh for rendering all active weather particles in a single draw call.
 * Vertex layout: pos(3) + uv(2) + color(3) + alpha(1) = 9 floats per vertex.
 */
class DynamicWeatherMesh(maxQuads: Int = 144, private val ringSlots: Int = 6) {
    private val vaoIds = IntArray(ringSlots)
    private val vboIds = IntArray(ringSlots)
    private val iboId: Int
    private var slot = 0

    private val maxVertices = maxQuads * 4
    private val vertexArray = FloatArray(maxVertices * 9)
    private val vertexBuffer: FloatBuffer
    private var quadCount = 0

    init {
        vertexBuffer = ByteBuffer.allocateDirect(vertexArray.size * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer()

        val indices = ShortArray(maxQuads * 6)
        for (q in 0 until maxQuads) {
            val v = (q * 4).toShort()
            val idx = q * 6
            indices[idx] = v
            indices[idx + 1] = (v + 1).toShort()
            indices[idx + 2] = (v + 2).toShort()
            indices[idx + 3] = v
            indices[idx + 4] = (v + 2).toShort()
            indices[idx + 5] = (v + 3).toShort()
        }
        val iBuf = ByteBuffer.allocateDirect(indices.size * 2)
            .order(ByteOrder.nativeOrder()).asShortBuffer().apply {
                put(indices)
                position(0)
            }

        val iboArr = IntArray(1)
        GLES30.glGenBuffers(1, iboArr, 0)
        iboId = iboArr[0]

        GLES30.glGenVertexArrays(ringSlots, vaoIds, 0)
        GLES30.glGenBuffers(ringSlots, vboIds, 0)

        val stride = 9 * 4
        for (i in 0 until ringSlots) {
            GLES30.glBindVertexArray(vaoIds[i])
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboIds[i])
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vertexArray.size * 4, null, GLES30.GL_STREAM_DRAW)

            GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, iboId)
            if (i == 0) {
                GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, indices.size * 2, iBuf, GLES30.GL_STATIC_DRAW)
            }

            GLES30.glEnableVertexAttribArray(0)
            GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
            GLES30.glEnableVertexAttribArray(1)
            GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, stride, 3 * 4)
            GLES30.glEnableVertexAttribArray(2)
            GLES30.glVertexAttribPointer(2, 3, GLES30.GL_FLOAT, false, stride, 5 * 4)
            GLES30.glEnableVertexAttribArray(3)
            GLES30.glVertexAttribPointer(3, 1, GLES30.GL_FLOAT, false, stride, 8 * 4)
        }
        GLES30.glBindVertexArray(0)
    }

    fun reset() {
        quadCount = 0
    }

    fun addQuad(
        cx: Float, cy: Float, cz: Float,
        ux: Float, uy: Float, uz: Float,
        vx: Float, vy: Float, vz: Float,
        r: Float, g: Float, b: Float, alpha: Float,
    ) {
        val base = quadCount * 36
        if (base + 36 > vertexArray.size) return

        // v0: bottom-left
        vertexArray[base] = cx - ux - vx
        vertexArray[base + 1] = cy - uy - vy
        vertexArray[base + 2] = cz - uz - vz
        vertexArray[base + 3] = 0f; vertexArray[base + 4] = 0f
        vertexArray[base + 5] = r; vertexArray[base + 6] = g; vertexArray[base + 7] = b; vertexArray[base + 8] = alpha

        // v1: bottom-right
        vertexArray[base + 9] = cx + ux - vx
        vertexArray[base + 10] = cy + uy - vy
        vertexArray[base + 11] = cz + uz - vz
        vertexArray[base + 12] = 1f; vertexArray[base + 13] = 0f
        vertexArray[base + 14] = r; vertexArray[base + 15] = g; vertexArray[base + 16] = b; vertexArray[base + 17] = alpha

        // v2: top-right
        vertexArray[base + 18] = cx + ux + vx
        vertexArray[base + 19] = cy + uy + vy
        vertexArray[base + 20] = cz + uz + vz
        vertexArray[base + 21] = 1f; vertexArray[base + 22] = 1f
        vertexArray[base + 23] = r; vertexArray[base + 24] = g; vertexArray[base + 25] = b; vertexArray[base + 26] = alpha

        // v3: top-left
        vertexArray[base + 27] = cx - ux + vx
        vertexArray[base + 28] = cy - uy + vy
        vertexArray[base + 29] = cz - uz + vz
        vertexArray[base + 30] = 0f; vertexArray[base + 31] = 1f
        vertexArray[base + 32] = r; vertexArray[base + 33] = g; vertexArray[base + 34] = b; vertexArray[base + 35] = alpha

        quadCount++
    }

    fun uploadAndDraw() {
        if (quadCount == 0) return
        val curSlot = slot
        slot = (slot + 1) % ringSlots

        val floatCount = quadCount * 36
        vertexBuffer.position(0)
        vertexBuffer.put(vertexArray, 0, floatCount)
        vertexBuffer.position(0)

        GLES30.glBindVertexArray(vaoIds[curSlot])
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboIds[curSlot])
        GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, floatCount * 4, vertexBuffer)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, quadCount * 6, GLES30.GL_UNSIGNED_SHORT, 0)
    }

    fun release() {
        GLES30.glDeleteBuffers(ringSlots, vboIds, 0)
        GLES30.glDeleteBuffers(1, intArrayOf(iboId), 0)
        GLES30.glDeleteVertexArrays(ringSlots, vaoIds, 0)
    }
}
