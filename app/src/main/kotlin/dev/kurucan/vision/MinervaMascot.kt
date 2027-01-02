package dev.kurucan.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.AtomicFile
import java.io.File

/** Optional user-imported 4-pose transparent atlas. No network or background permissions. */
object MinervaMascot {
    const val WIDTH=256
    const val HEIGHT=832
    const val COUNT=4
    private const val MAX_BYTES=8*1024*1024
    private fun file(context:Context)=File(context.filesDir,"minerva_poses.png")
    fun available(context:Context)=file(context).isFile
    fun import(context:Context,uri:Uri):Boolean=runCatching {
        val bytes=context.contentResolver.openInputStream(uri)?.use { it.readNBytes(MAX_BYTES+1) } ?: return false
        if(bytes.size>MAX_BYTES) return false
        val info=BitmapFactory.Options().apply { inJustDecodeBounds=true }
        BitmapFactory.decodeByteArray(bytes,0,bytes.size,info)
        if(info.outWidth!=WIDTH*COUNT || info.outHeight!=HEIGHT || info.outMimeType!="image/png") return false
        val bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.size) ?: return false
        val alpha=bitmap.hasAlpha(); bitmap.recycle()
        if(!alpha) return false
        val atomic=AtomicFile(file(context)); val output=atomic.startWrite()
        try { output.write(bytes); atomic.finishWrite(output) } catch(e:Exception) { atomic.failWrite(output); throw e }
        true
    }.getOrDefault(false)
    fun textures(context:Context):IntArray {
        val atlas=runCatching { BitmapFactory.decodeFile(file(context).absolutePath) }.getOrNull() ?: return intArrayOf()
        if(atlas.width!=WIDTH*COUNT || atlas.height!=HEIGHT) { atlas.recycle();return intArrayOf() }
        return try {
            IntArray(COUNT) { i ->
                val bitmap=Bitmap.createBitmap(atlas,i*WIDTH,0,WIDTH,HEIGHT)
                try { Gl.texture(bitmap) } finally { bitmap.recycle() }
            }
        } finally { atlas.recycle() }
    }
    fun visible(enabled:Boolean,available:Boolean,home:Boolean,scan:Boolean,cinema:Boolean,focus:Boolean,menu:Boolean)=
        enabled && available && !home && !scan && !cinema && !focus && !menu
}
