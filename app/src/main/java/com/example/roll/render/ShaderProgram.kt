package com.example.roll.render

import android.opengl.GLES30
import android.util.Log

class ShaderProgram(vertexSource: String, fragmentSource: String) {
    var programId: Int = 0
        private set

    private val uniformCache = HashMap<String, Int>(24)

    init {
        val vert = compile(GLES30.GL_VERTEX_SHADER, vertexSource)
        val frag = compile(GLES30.GL_FRAGMENT_SHADER, fragmentSource)
        programId = GLES30.glCreateProgram()
        GLES30.glAttachShader(programId, vert)
        GLES30.glAttachShader(programId, frag)
        GLES30.glLinkProgram(programId)

        val linkStatus = IntArray(1)
        GLES30.glGetProgramiv(programId, GLES30.GL_LINK_STATUS, linkStatus, 0)
        if (linkStatus[0] == 0) {
            val info = GLES30.glGetProgramInfoLog(programId)
            Log.e(TAG, "Shader link failed: $info")
            GLES30.glDeleteProgram(programId)
            programId = 0
        }
        GLES30.glDeleteShader(vert)
        GLES30.glDeleteShader(frag)
    }

    private fun compile(type: Int, source: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            val info = GLES30.glGetShaderInfoLog(shader)
            Log.e(TAG, "Shader compile failed ($type): $info")
            GLES30.glDeleteShader(shader)
            return 0
        }
        return shader
    }

    fun use() {
        GLES30.glUseProgram(programId)
    }

    fun uniformLocation(name: String): Int {
        return uniformCache.getOrPut(name) {
            GLES30.glGetUniformLocation(programId, name)
        }
    }

    fun release() {
        if (programId != 0) {
            GLES30.glDeleteProgram(programId)
            programId = 0
        }
        uniformCache.clear()
    }

    companion object {
        private const val TAG = "RollShader"
    }
}
