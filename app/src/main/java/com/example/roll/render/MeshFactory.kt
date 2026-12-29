package com.example.roll.render

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object MeshFactory {

    /**
     * Smooth UV Sphere built with primitive arrays (zero Float boxing) for fast startup.
     */
    fun createUvSphere(radius: Float = 1f, slices: Int = 24, stacks: Int = 18): Mesh {
        val vertCount = (stacks + 1) * (slices + 1)
        val idxCount = stacks * slices * 6
        val verts = FloatArray(vertCount * 8)
        val inds = ShortArray(idxCount)

        var vp = 0
        for (stack in 0..stacks) {
            val phi = PI * stack / stacks
            val sinPhi = sin(phi).toFloat()
            val cosPhi = cos(phi).toFloat()
            val v = stack.toFloat() / stacks

            for (slice in 0..slices) {
                val theta = 2.0 * PI * slice / slices
                val sinTheta = sin(theta).toFloat()
                val cosTheta = cos(theta).toFloat()
                val u = slice.toFloat() / slices

                val nx = sinPhi * cosTheta
                val ny = cosPhi
                val nz = sinPhi * sinTheta
                verts[vp++] = nx * radius
                verts[vp++] = ny * radius
                verts[vp++] = nz * radius
                verts[vp++] = nx
                verts[vp++] = ny
                verts[vp++] = nz
                verts[vp++] = u
                verts[vp++] = v
            }
        }

        val ring = slices + 1
        var ip = 0
        for (stack in 0 until stacks) {
            for (slice in 0 until slices) {
                val a = (stack * ring + slice).toShort()
                val b = ((stack + 1) * ring + slice).toShort()
                val c = ((stack + 1) * ring + slice + 1).toShort()
                val d = (stack * ring + slice + 1).toShort()
                inds[ip++] = a; inds[ip++] = d; inds[ip++] = b
                inds[ip++] = b; inds[ip++] = d; inds[ip++] = c
            }
        }

        return Mesh.createLit(verts, inds)
    }

    /**
     * Unit cube centered at origin with flat normals.
     */
    fun createBox(): Mesh {
        val h = 0.5f
        val verts = floatArrayOf(
            // +Z
            -h, -h, h, 0f, 0f, 1f, 0f, 0f,
            h, -h, h, 0f, 0f, 1f, 1f, 0f,
            h, h, h, 0f, 0f, 1f, 1f, 1f,
            -h, h, h, 0f, 0f, 1f, 0f, 1f,
            // -Z
            h, -h, -h, 0f, 0f, -1f, 0f, 0f,
            -h, -h, -h, 0f, 0f, -1f, 1f, 0f,
            -h, h, -h, 0f, 0f, -1f, 1f, 1f,
            h, h, -h, 0f, 0f, -1f, 0f, 1f,
            // +X
            h, -h, h, 1f, 0f, 0f, 0f, 0f,
            h, -h, -h, 1f, 0f, 0f, 1f, 0f,
            h, h, -h, 1f, 0f, 0f, 1f, 1f,
            h, h, h, 1f, 0f, 0f, 0f, 1f,
            // -X
            -h, -h, -h, -1f, 0f, 0f, 0f, 0f,
            -h, -h, h, -1f, 0f, 0f, 1f, 0f,
            -h, h, h, -1f, 0f, 0f, 1f, 1f,
            -h, h, -h, -1f, 0f, 0f, 0f, 1f,
            // +Y
            -h, h, h, 0f, 1f, 0f, 0f, 0f,
            h, h, h, 0f, 1f, 0f, 1f, 0f,
            h, h, -h, 0f, 1f, 0f, 1f, 1f,
            -h, h, -h, 0f, 1f, 0f, 0f, 1f,
            // -Y
            -h, -h, -h, 0f, -1f, 0f, 0f, 0f,
            h, -h, -h, 0f, -1f, 0f, 1f, 0f,
            h, -h, h, 0f, -1f, 0f, 1f, 1f,
            -h, -h, h, 0f, -1f, 0f, 0f, 1f,
        )
        val inds = ShortArray(36)
        for (f in 0 until 6) {
            val v = (f * 4).toShort()
            val i = f * 6
            inds[i] = v
            inds[i + 1] = (v + 1).toShort()
            inds[i + 2] = (v + 2).toShort()
            inds[i + 3] = v
            inds[i + 4] = (v + 2).toShort()
            inds[i + 5] = (v + 3).toShort()
        }
        return Mesh.createLit(verts, inds)
    }

    /**
     * Soft-edged beveled architectural prism using primitive arrays and compact seg=2 subdivision.
     */
    fun createBeveledBox(bevel: Float = 0.09f): Mesh {
        val h = 0.5f
        val inner = h - bevel
        val seg = 2
        val row = seg + 1
        val vertsPerFace = row * row
        val idxPerFace = seg * seg * 6
        val verts = FloatArray(6 * vertsPerFace * 8)
        val inds = ShortArray(6 * idxPerFace)

        val normals = arrayOf(
            floatArrayOf(0f, 0f, 1f),
            floatArrayOf(0f, 0f, -1f),
            floatArrayOf(1f, 0f, 0f),
            floatArrayOf(-1f, 0f, 0f),
            floatArrayOf(0f, 1f, 0f),
            floatArrayOf(0f, -1f, 0f),
        )
        val us = arrayOf(
            floatArrayOf(1f, 0f, 0f),
            floatArrayOf(-1f, 0f, 0f),
            floatArrayOf(0f, 0f, -1f),
            floatArrayOf(0f, 0f, 1f),
            floatArrayOf(1f, 0f, 0f),
            floatArrayOf(1f, 0f, 0f),
        )
        val vs = arrayOf(
            floatArrayOf(0f, 1f, 0f),
            floatArrayOf(0f, 1f, 0f),
            floatArrayOf(0f, 1f, 0f),
            floatArrayOf(0f, 1f, 0f),
            floatArrayOf(0f, 0f, -1f),
            floatArrayOf(0f, 0f, 1f),
        )

        var vp = 0
        var ip = 0
        for (f in 0 until 6) {
            val n = normals[f]
            val u = us[f]
            val v = vs[f]
            val baseIdx = f * vertsPerFace

            for (iy in 0..seg) {
                val tv = iy.toFloat() / seg
                val fy = (tv * 2f - 1f) * h
                for (ix in 0..seg) {
                    val tu = ix.toFloat() / seg
                    val fx = (tu * 2f - 1f) * h
                    val px = n[0] * h + u[0] * fx + v[0] * fy
                    val py = n[1] * h + u[1] * fx + v[1] * fy
                    val pz = n[2] * h + u[2] * fx + v[2] * fy

                    val cx = px.coerceIn(-inner, inner)
                    val cy = py.coerceIn(-inner, inner)
                    val cz = pz.coerceIn(-inner, inner)
                    var dx = px - cx
                    var dy = py - cy
                    var dz = pz - cz
                    val len = sqrt(dx * dx + dy * dy + dz * dz)
                    if (len > 1e-5f) {
                        dx /= len; dy /= len; dz /= len
                        verts[vp++] = cx + dx * bevel
                        verts[vp++] = cy + dy * bevel
                        verts[vp++] = cz + dz * bevel
                        verts[vp++] = dx
                        verts[vp++] = dy
                        verts[vp++] = dz
                    } else {
                        verts[vp++] = px
                        verts[vp++] = py
                        verts[vp++] = pz
                        verts[vp++] = n[0]
                        verts[vp++] = n[1]
                        verts[vp++] = n[2]
                    }
                    verts[vp++] = tu
                    verts[vp++] = tv
                }
            }

            for (iy in 0 until seg) {
                for (ix in 0 until seg) {
                    val a = (baseIdx + iy * row + ix).toShort()
                    val b = (baseIdx + iy * row + ix + 1).toShort()
                    val c = (baseIdx + (iy + 1) * row + ix + 1).toShort()
                    val d = (baseIdx + (iy + 1) * row + ix).toShort()
                    inds[ip++] = a; inds[ip++] = b; inds[ip++] = c
                    inds[ip++] = a; inds[ip++] = c; inds[ip++] = d
                }
            }
        }
        return Mesh.createLit(verts, inds)
    }

    /**
     * Launch ramp wedge: x in [-0.5, 0.5], y in [0, 1], z in [-0.5, 0.5] sloping upward toward +Z.
     */
    fun createRamp(): Mesh {
        val h = 0.5f
        val slopeLen = sqrt(2f)
        val sny = 1f / slopeLen
        val snz = -1f / slopeLen
        val verts = floatArrayOf(
            -h, 0f, -h, 0f, sny, snz, 0f, 0f,
            h, 0f, -h, 0f, sny, snz, 1f, 0f,
            h, 1f, h, 0f, sny, snz, 1f, 1f,
            -h, 1f, h, 0f, sny, snz, 0f, 1f,

            -h, 0f, h, 0f, 0f, 1f, 0f, 0f,
            -h, 1f, h, 0f, 0f, 1f, 0f, 1f,
            h, 1f, h, 0f, 0f, 1f, 1f, 1f,
            h, 0f, h, 0f, 0f, 1f, 1f, 0f,

            h, 0f, -h, 1f, 0f, 0f, 0f, 0f,
            h, 0f, h, 1f, 0f, 0f, 1f, 0f,
            h, 1f, h, 1f, 0f, 0f, 1f, 1f,

            -h, 0f, -h, -1f, 0f, 0f, 0f, 0f,
            -h, 1f, h, -1f, 0f, 0f, 1f, 1f,
            -h, 0f, h, -1f, 0f, 0f, 1f, 0f,
        )
        val inds = shortArrayOf(
            0, 2, 1, 0, 3, 2,
            4, 6, 5, 4, 7, 6,
            8, 10, 9,
            11, 13, 12,
        )
        return Mesh.createLit(verts, inds)
    }

    /**
     * Faceted octahedral crystal with primitive arrays.
     */
    fun createCrystal(): Mesh {
        val r = 0.55f
        val hTop = 1.05f
        val hBot = -0.95f
        val top = floatArrayOf(0f, hTop, 0f)
        val bot = floatArrayOf(0f, hBot, 0f)
        val ring = Array(6) { i ->
            val a = i * (PI / 3.0)
            floatArrayOf(cos(a).toFloat() * r, 0f, sin(a).toFloat() * r)
        }
        val verts = FloatArray(12 * 3 * 8)
        val inds = ShortArray(12 * 3)
        var vp = 0
        var ip = 0

        fun addTri(p0: FloatArray, p1: FloatArray, p2: FloatArray) {
            val e1x = p1[0] - p0[0]; val e1y = p1[1] - p0[1]; val e1z = p1[2] - p0[2]
            val e2x = p2[0] - p0[0]; val e2y = p2[1] - p0[1]; val e2z = p2[2] - p0[2]
            var nx = e1y * e2z - e1z * e2y
            var ny = e1z * e2x - e1x * e2z
            var nz = e1x * e2y - e1y * e2x
            val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
            nx /= len; ny /= len; nz /= len
            val idx = ip.toShort()
            verts[vp++] = p0[0]; verts[vp++] = p0[1]; verts[vp++] = p0[2]; verts[vp++] = nx; verts[vp++] = ny; verts[vp++] = nz; verts[vp++] = 0.5f; verts[vp++] = 1f
            verts[vp++] = p1[0]; verts[vp++] = p1[1]; verts[vp++] = p1[2]; verts[vp++] = nx; verts[vp++] = ny; verts[vp++] = nz; verts[vp++] = 0f; verts[vp++] = 0f
            verts[vp++] = p2[0]; verts[vp++] = p2[1]; verts[vp++] = p2[2]; verts[vp++] = nx; verts[vp++] = ny; verts[vp++] = nz; verts[vp++] = 1f; verts[vp++] = 0f
            inds[ip++] = idx
            inds[ip++] = (idx + 1).toShort()
            inds[ip++] = (idx + 2).toShort()
        }

        for (i in 0 until 6) {
            val a = ring[i]
            val b = ring[(i + 1) % 6]
            addTri(top, b, a)
            addTri(bot, a, b)
        }
        return Mesh.createLit(verts, inds)
    }

    fun createParticleQuad(): Mesh {
        val verts = floatArrayOf(
            -0.5f, -0.5f, 0f, 0f, 0f,
            0.5f, -0.5f, 0f, 1f, 0f,
            0.5f, 0.5f, 0f, 1f, 1f,
            -0.5f, 0.5f, 0f, 0f, 1f,
        )
        val inds = shortArrayOf(0, 1, 2, 0, 2, 3)
        return Mesh.createUnlitQuad(verts, inds)
    }

    fun createHorizontalQuad(): Mesh {
        val verts = floatArrayOf(
            -0.5f, 0f, -0.5f, 0f, 0f,
            0.5f, 0f, -0.5f, 1f, 0f,
            0.5f, 0f, 0.5f, 1f, 1f,
            -0.5f, 0f, 0.5f, 0f, 1f,
        )
        val inds = shortArrayOf(0, 2, 1, 0, 3, 2)
        return Mesh.createUnlitQuad(verts, inds)
    }

    /**
     * Inward-facing 3D vertical pit/sewer shaft cylinder from y=+0.02 down to y=-9.5 (unit diameter 1.0).
     */
    fun createPitShaft(segments: Int = 24): Mesh {
        val ring = segments + 1
        val verts = FloatArray(ring * 2 * 8)
        val inds = ShortArray(segments * 6)
        val r = 0.50f
        var vp = 0
        for (row in 0..1) {
            val y = if (row == 0) 0.02f else -9.5f
            val v = if (row == 0) 0f else 1f
            for (s in 0..segments) {
                val u = s.toFloat() / segments
                val a = (2.0 * PI * u)
                val ca = cos(a).toFloat()
                val sa = sin(a).toFloat()
                // Inward-facing normals (-ca, 0.15, -sa) catch grazing sunlight slightly down the throat
                verts[vp++] = ca * r
                verts[vp++] = y
                verts[vp++] = sa * r
                verts[vp++] = -ca * 0.98f
                verts[vp++] = 0.18f
                verts[vp++] = -sa * 0.98f
                verts[vp++] = u
                verts[vp++] = v
            }
        }
        var ip = 0
        for (s in 0 until segments) {
            val a = s.toShort()
            val b = (s + 1).toShort()
            val c = (ring + s + 1).toShort()
            val d = (ring + s).toShort()
            // Inward-facing CCW winding
            inds[ip++] = a; inds[ip++] = b; inds[ip++] = c
            inds[ip++] = a; inds[ip++] = c; inds[ip++] = d
        }
        return Mesh.createLit(verts, inds)
    }

    /**
     * Raised beveled circular rim collar framing a road pit or cast-iron city sewer manhole.
     */
    fun createPitRim(segments: Int = 24, innerR: Float = 0.485f, outerR: Float = 0.625f, rimH: Float = 0.044f): Mesh {
        val ring = segments + 1
        // 3 profile rings: inner bottom, inner top bevel, outer flat edge
        val verts = FloatArray(ring * 3 * 8)
        val inds = ShortArray(segments * 2 * 6)
        var vp = 0
        for (p in 0..2) {
            val rad = when (p) {
                0 -> innerR
                1 -> innerR + 0.032f
                else -> outerR
            }
            val y = when (p) {
                0 -> 0.005f
                1 -> rimH
                else -> 0.006f
            }
            val ny = when (p) {
                0 -> 0.35f
                1 -> 0.98f
                else -> 0.62f
            }
            val nr = when (p) {
                0 -> -0.94f
                1 -> 0.15f
                else -> 0.78f
            }
            for (s in 0..segments) {
                val u = s.toFloat() / segments
                val a = 2.0 * PI * u
                val ca = cos(a).toFloat()
                val sa = sin(a).toFloat()
                verts[vp++] = ca * rad
                verts[vp++] = y
                verts[vp++] = sa * rad
                verts[vp++] = ca * nr
                verts[vp++] = ny
                verts[vp++] = sa * nr
                verts[vp++] = u
                verts[vp++] = p * 0.5f
            }
        }
        var ip = 0
        for (p in 0..1) {
            val base0 = p * ring
            val base1 = (p + 1) * ring
            for (s in 0 until segments) {
                val a = (base0 + s).toShort()
                val b = (base0 + s + 1).toShort()
                val c = (base1 + s + 1).toShort()
                val d = (base1 + s).toShort()
                // Upward/outward CCW winding
                inds[ip++] = a; inds[ip++] = b; inds[ip++] = c
                inds[ip++] = a; inds[ip++] = c; inds[ip++] = d
            }
        }
        return Mesh.createLit(verts, inds)
    }
}
