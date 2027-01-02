package dev.kurucan.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.net.Uri
import android.util.AtomicFile
import java.io.File

/** Only one clip's eight textures are held by the scene at a time. */
object MascotAnimationAtlas {
    private const val MAX_BYTES=8*1024*1024
    private fun file(context:Context,extra:Boolean=false)=File(context.filesDir,if(extra) "minerva_animations_extra.png" else "minerva_animations.png")
    fun available(context:Context,extra:Boolean=false)=file(context,extra).isFile
    fun supports(context:Context,clip:MascotMotion.Clip)=available(context,clip.ordinal>=5)
    fun import(context:Context,uri:Uri,extra:Boolean=false):Boolean=runCatching {
        val bytes=context.contentResolver.openInputStream(uri)?.use { it.readNBytes(MAX_BYTES+1) } ?: return false
        if(bytes.size>MAX_BYTES) return false
        val info=BitmapFactory.Options().apply { inJustDecodeBounds=true }
        BitmapFactory.decodeByteArray(bytes,0,bytes.size,info)
        if(info.outWidth!=MascotMotion.WIDTH*MascotMotion.FRAMES || info.outHeight!=MascotMotion.HEIGHT*5 || info.outMimeType!="image/png") return false
        val atomic=AtomicFile(file(context,extra)); val output=atomic.startWrite()
        try { output.write(bytes);atomic.finishWrite(output) } catch(e:Exception) {atomic.failWrite(output);throw e}
        true
    }.getOrDefault(false)
    fun textures(context:Context,clip:MascotMotion.Clip):IntArray {
        val ids=mutableListOf<Int>()
        return try {
            val decoder=BitmapRegionDecoder.newInstance(file(context,clip.ordinal>=5).absolutePath,false) ?: return intArrayOf()
            try {
                val w=MascotMotion.WIDTH;val h=MascotMotion.HEIGHT;val y=(clip.ordinal%5)*h
                val row=decoder.decodeRegion(Rect(0,y,w*MascotMotion.FRAMES,y+h),BitmapFactory.Options()) ?: return intArrayOf()
                try {
                    for(i in 0 until MascotMotion.FRAMES) {
                        val bitmap=Bitmap.createBitmap(row,i*w,0,w,h)
                        try { ids.add(Gl.texture(bitmap)) } finally { bitmap.recycle() }
                    }
                } finally { row.recycle() }
            } finally { decoder.recycle() }
            ids.toIntArray()
        } catch(e:Exception) { ids.forEach(Gl::delete);intArrayOf() }
    }
}
