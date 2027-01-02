package dev.kurucan.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONObject

/** Bundled V9 sprites, already aligned to a shared floor pivot. GL-thread texture cache. */
class V9Library(private val context:Context){
    private val dir="minerva_v9"
    val clips:Map<String,V9Clip> = runCatching {
        val json=JSONObject(context.assets.open("$dir/manifest.json").bufferedReader().use{it.readText()})
        val data=json.getJSONObject("clips")
        data.keys().asSequence().associateWith { id ->
            require(id.matches(Regex("[a-z0-9_]+")))
            val v=data.getJSONObject(id)
            V9Clip(id,v.getString("name"),v.getString("category"),v.getString("mode"),v.getString("kind"),v.getDouble("fps").toFloat().coerceIn(1f,12f))
        }
    }.getOrDefault(emptyMap()) + runCatching {
        val data=JSONObject(context.assets.open("$dir/extended/manifest.json").bufferedReader().use{it.readText()}).getJSONObject("clips")
        data.keys().asSequence().associateWith { id ->
            require(id.matches(Regex("rc28_[a-z0-9_]+")))
            val v=data.getJSONObject(id)
            val times=v.getJSONArray("timing")
            require(times.length() in 1..120)
            val timing=(0 until times.length()).map{times.getInt(it).coerceIn(80,5000)}
            V9Clip(id,v.getString("name"),v.getString("category"),"once","full",4f,timing)
        }
    }.getOrDefault(emptyMap())
    var available=clips.containsKey("idle")&&clips.containsKey("sit_floor");private set
    private var idle=intArrayOf()
    private var active=intArrayOf()
    private var loaded=""
    private var extendedPage=""
    var extendedSample=1
        private set
    fun constrain(heat:Int,lowMemory:Boolean){
        extendedSample=V9SpriteBudget.sample(heat,lowMemory)
    }
    private var extendedTextures=intArrayOf()
    private val masks=mutableMapOf<Int,V9HitMask>()
    private val thumbnails=linkedMapOf<String,Int>()
    private val decodeGuard=V9DecodeGuard()
    private fun now()=android.os.SystemClock.uptimeMillis()
    fun clearThumbnails(){thumbnails.values.forEach(Gl::delete);thumbnails.clear()}
    private fun spriteTexture(cell:Bitmap):Int{
        val id=Gl.texture(cell)
        val tiny=Bitmap.createScaledBitmap(cell,48,56,false)
        try{
            val pixels=IntArray(48*56)
            tiny.getPixels(pixels,0,48,0,0,48,56)
            masks[id]=V9HitMask(48,56,BooleanArray(pixels.size){(pixels[it] ushr 24)>=48})
        }finally{if(tiny!==cell)tiny.recycle()}
        return id
    }
    private var retained=0
    private var retired=false
    fun retainSprite(id:Int){
        if(retained==id)return
        clearRetainedSprite()
        retained=id
    }
    fun clearRetainedSprite(){
        if(retired&&retained!=0){masks.remove(retained);Gl.delete(retained)}
        retained=0;retired=false
    }
    private fun releaseSprite(id:Int){
        if(id==retained){retired=true;return}
        masks.remove(id);Gl.delete(id)
    }
    /** Called only while the actor is invisible and its outgoing transition is cleared. */
    fun trimWorldSprites(){
        clearRetainedSprite()
        active.forEach(::releaseSprite);active=intArrayOf();loaded=""
        extendedTextures.forEach(::releaseSprite);extendedTextures=intArrayOf();extendedPage=""
        // Keep the eight small idle frames for a cheap wake-up.
    }
    fun hit(tex:Int,u:Float,v:Float,mirrored:Boolean):Boolean=
        masks[tex]?.contains(u,v,mirrored)?:false
    /** Independent small preview cache: never evicts active character frames. */
    fun thumbnail(id:String):Int{
        thumbnails[id]?.let{return it}
        val clip=clips[id]?:return 0
        val guardKey="thumb/$id"
        if(!decodeGuard.allowed(guardKey,now()))return 0
        val file=if(clip.timing.isNotEmpty())"$dir/extended/$id/0.webp" else "$dir/atlases/$id.webp"
        return runCatching{
            val opts=BitmapFactory.Options().apply{inSampleSize=2}
            val atlas=context.assets.open(file).use{BitmapFactory.decodeStream(it,null,opts)}?:throw IllegalStateException("Unreadable thumbnail atlas")
            try{
                val w=atlas.width/4;val h=atlas.height/2
                val cell=Bitmap.createBitmap(atlas,w*2,0,w,h)
                try{
                    val preview=Bitmap.createScaledBitmap(cell,96,110,true)
                    try{Gl.texture(preview).also{thumbnails[id]=it}}finally{if(preview!==cell)preview.recycle()}
                }finally{cell.recycle()}
            }finally{atlas.recycle()}
        }.getOrDefault(0).also{if(it==0)decodeGuard.failure(guardKey,now()) else decodeGuard.success(guardKey)}
    }
    private var previewKey=""
    private var previewPage=intArrayOf()
    fun clearPreview(){previewPage.forEach(Gl::delete);previewPage=intArrayOf();previewKey=""}
    /** A single low-resolution page, independent of the world sprite cache. */
    fun previewTexture(id:String,frame:Int):Int{
        val clip=clips[id]?:return 0
        val count=if(clip.timing.isEmpty())8 else clip.timing.size
        val index=frame.coerceIn(0,count-1);val page=index/8;val key="$id/$page"
        if(previewKey!=key){
            val guardKey="preview/$key"
            if(!decodeGuard.allowed(guardKey,now()))return 0
            val next=mutableListOf<Int>()
            try{
                val file=if(clip.timing.isEmpty())"$dir/atlases/$id.webp" else "$dir/extended/$id/$page.webp"
                val opts=BitmapFactory.Options().apply{inSampleSize=if(clip.timing.isEmpty())2 else 4}
                val atlas=context.assets.open(file).use{BitmapFactory.decodeStream(it,null,opts)}?:throw IllegalStateException("Unreadable sprite atlas")
                try{
                    val w=atlas.width/4;val h=atlas.height/2
                    for(i in 0 until minOf(8,count-page*8)){
                        val cell=Bitmap.createBitmap(atlas,i%4*w,i/4*h,w,h)
                        try{next.add(Gl.texture(cell))}finally{cell.recycle()}
                    }
                }finally{atlas.recycle()}
                clearPreview();previewPage=next.toIntArray();previewKey=key;decodeGuard.success(guardKey)
            }catch(e:Exception){next.forEach(Gl::delete);decodeGuard.failure(guardKey,now());return 0}
        }
        return previewPage.getOrElse(index%8){0}
    }
    private fun extendedTexture(id:String,frame:Int):Int{
        val count=clips[id]?.timing?.size?:return 0
        val index=frame.coerceIn(0,count-1)
        val page=index/8
        val sample=extendedSample
        val key=V9SpriteBudget.pageKey(id,page,sample)
        if(extendedPage!=key){
            val guardKey="hd/$key"
            if(!decodeGuard.allowed(guardKey,now()))return 0
            val next=mutableListOf<Int>()
            try{
                val opts=BitmapFactory.Options().apply{inSampleSize=sample}
                val bitmap=context.assets.open("$dir/extended/$id/$page.webp").use{BitmapFactory.decodeStream(it,null,opts)}?:throw IllegalStateException("Unreadable sprite atlas")
                try{
                    val w=bitmap.width/4;val h=bitmap.height/2
                    require(w==640/sample&&h==736/sample)
                    for(i in 0 until minOf(8,count-page*8)){
                        val cell=Bitmap.createBitmap(bitmap,i%4*w,i/4*h,w,h)
                        try{next.add(spriteTexture(cell))}finally{cell.recycle()}
                    }
                }finally{bitmap.recycle()}
                extendedTextures.forEach(::releaseSprite)
                extendedTextures=next.toIntArray();extendedPage=key;decodeGuard.success(guardKey)
            }catch(e:Exception){next.forEach(::releaseSprite);decodeGuard.failure(guardKey,now());return 0}
        }
        return extendedTextures.getOrElse(index%8){0}
    }
    private fun load(id:String):IntArray{
        val ids=mutableListOf<Int>()
        return try {
            val atlas=context.assets.open("$dir/atlases/$id.webp").use{BitmapFactory.decodeStream(it)}?:return intArrayOf()
            try{
                val w=V9LibraryGeometry.CELL_W;val h=V9LibraryGeometry.CELL_H
                require(atlas.width==w*4&&atlas.height==h*2)
                for(i in 0..7){
                    val cell=Bitmap.createBitmap(atlas,i%4*w,i/4*h,w,h)
                    try{ids.add(spriteTexture(cell))}finally{cell.recycle()}
                }
            }finally{atlas.recycle()}
            ids.toIntArray()
        }catch(e:Exception){ids.forEach(::releaseSprite);intArrayOf()}
    }
    fun texture(id:String,frame:Int):Int{
        if(!available)return 0
        if(idle.isEmpty()){idle=load("idle");if(idle.isEmpty()){available=false;return 0}}
        if(clips[id]?.timing?.isNotEmpty()==true){
            val tex=extendedTexture(id,frame)
            return if(tex!=0)tex else idle[0]
        }
        if(extendedTextures.isNotEmpty()){extendedTextures.forEach(::releaseSprite);extendedTextures=intArrayOf();extendedPage=""}
        if(id=="idle"||id !in clips)return idle[frame.coerceIn(0,7)]
        if(loaded!=id){
            val guardKey="base/$id"
            if(!decodeGuard.allowed(guardKey,now()))return idle[frame.coerceIn(0,7)]
            val next=load(id)
            if(next.isEmpty()){decodeGuard.failure(guardKey,now());return idle[frame.coerceIn(0,7)]}
            decodeGuard.success(guardKey)
            active.forEach(::releaseSprite);active=next;loaded=id
        }
        return active.getOrElse(frame.coerceIn(0,7)){idle[0]}
    }
}
