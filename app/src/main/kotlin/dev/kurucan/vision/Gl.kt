package dev.kurucan.vision

import android.graphics.Bitmap
import android.opengl.GLES11Ext
import android.opengl.GLES30.*
import android.opengl.GLUtils
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

class Program(vertex: String, fragment: String) {
    val id: Int = glCreateProgram()
    private val locations = HashMap<String, Int>()

    init {
        val v = compile(GL_VERTEX_SHADER, vertex)
        val f = compile(GL_FRAGMENT_SHADER, fragment)
        glAttachShader(id, v)
        glAttachShader(id, f)
        glBindAttribLocation(id, 0, "aPos")
        glBindAttribLocation(id, 1, "aUv")
        glLinkProgram(id)
        val ok = IntArray(1)
        glGetProgramiv(id, GL_LINK_STATUS, ok, 0)
        check(ok[0] != 0) { "link: " + glGetProgramInfoLog(id) }
        glDeleteShader(v)
        glDeleteShader(f)
    }

    fun use() = glUseProgram(id)
    operator fun get(name: String): Int = locations.getOrPut(name) { glGetUniformLocation(id, name) }

    private fun compile(type: Int, source: String): Int {
        val shader = glCreateShader(type)
        glShaderSource(shader, source)
        glCompileShader(shader)
        val ok = IntArray(1)
        glGetShaderiv(shader, GL_COMPILE_STATUS, ok, 0)
        check(ok[0] != 0) { "compile: " + glGetShaderInfoLog(shader) }
        return shader
    }
}

/** Render target backed by a color texture. */
class Target(val width: Int, val height: Int, mipmaps: Boolean = false, repeat: Boolean = false) {
    val tex = Gl.texture(mipmaps, repeat)
    private val fbo: Int

    init {
        val levels = if (mipmaps) 32 - Integer.numberOfLeadingZeros(maxOf(width, height)) else 1
        glTexStorage2D(GL_TEXTURE_2D, levels, GL_RGBA8, width, height)
        val ids = IntArray(1)
        glGenFramebuffers(1, ids, 0)
        fbo = ids[0]
        glBindFramebuffer(GL_FRAMEBUFFER, fbo)
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, tex, 0)
        val status = glCheckFramebufferStatus(GL_FRAMEBUFFER)
        if (status != GL_FRAMEBUFFER_COMPLETE) Log.e("Vision", "incomplete FBO: $status")
        glBindFramebuffer(GL_FRAMEBUFFER, 0)
    }

    fun bind() {
        glBindFramebuffer(GL_FRAMEBUFFER, fbo)
        glViewport(0, 0, width, height)
    }

    fun releaseFramebuffer() { glDeleteFramebuffers(1, intArrayOf(fbo), 0) }
    fun release() {
        releaseFramebuffer()
        Gl.delete(tex)
    }
}

object Gl {
    fun texture(mipmaps: Boolean = false, repeat: Boolean = false): Int {
        val ids = IntArray(1)
        glGenTextures(1, ids, 0)
        glBindTexture(GL_TEXTURE_2D, ids[0])
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, if (mipmaps) GL_LINEAR_MIPMAP_LINEAR else GL_LINEAR)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, if (repeat) GL_REPEAT else GL_CLAMP_TO_EDGE)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)
        return ids[0]
    }

    fun texture(bitmap: Bitmap): Int {
        val id = texture(mipmaps = true)
        GLUtils.texImage2D(GL_TEXTURE_2D, 0, bitmap, 0)
        glGenerateMipmap(GL_TEXTURE_2D)
        return id
    }

    fun externalTexture(): Int {
        val ids = IntArray(1)
        glGenTextures(1, ids, 0)
        glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, ids[0])
        for (p in intArrayOf(GL_TEXTURE_MIN_FILTER, GL_TEXTURE_MAG_FILTER))
            glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, p, GL_LINEAR)
        for (p in intArrayOf(GL_TEXTURE_WRAP_S, GL_TEXTURE_WRAP_T))
            glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, p, GL_CLAMP_TO_EDGE)
        return ids[0]
    }

    fun delete(tex: Int) = glDeleteTextures(1, intArrayOf(tex), 0)

    fun bind(unit: Int, tex: Int, target: Int = GL_TEXTURE_2D) {
        glActiveTexture(GL_TEXTURE0 + unit)
        glBindTexture(target, tex)
    }

    fun floats(data: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(data).apply { position(0) }

    fun buffer(data: FloatArray): Int {
        val ids = IntArray(1)
        glGenBuffers(1, ids, 0)
        glBindBuffer(GL_ARRAY_BUFFER, ids[0])
        glBufferData(GL_ARRAY_BUFFER, data.size * 4, floats(data), GL_STATIC_DRAW)
        return ids[0]
    }
}
