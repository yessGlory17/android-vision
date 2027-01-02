package dev.kurucan.vision

import android.content.Context
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import java.io.File

/** Opt-in personal device configuration. Never embed a shared API key in the APK. */
object FishVoice {
    const val DEFAULT_VOICE_ID="ea3bf7f7c7af4b59be4715013e1c4428"
    class Config(val key:String,val voice:String,val model:String)
    private fun prefs(c:Context)=c.getSharedPreferences("minerva_fish_voice",Context.MODE_PRIVATE)
    fun config(c:Context):Config?{
        val p=prefs(c)
        val key=p.getString("key","").orEmpty()
        val voice=p.getString("voice",DEFAULT_VOICE_ID).orEmpty().ifBlank{DEFAULT_VOICE_ID}
        val model=p.getString("model","s3-pro-free").orEmpty()
        return if(valid(key,voice,model))Config(key,voice,model) else null
    }
    private fun valid(key:String,voice:String,model:String)=key.length in 16..512&&key.all{it.isLetterOrDigit()||it in "-_."}&&voice.matches(Regex("[a-fA-F0-9]{32}"))&&model in listOf("s3-pro","s3-pro-free")
    fun save(c:Context,key:String,voice:String,model:String):Boolean{
        val k=key.trim();val v=voice.trim().ifBlank{DEFAULT_VOICE_ID}
        if(!valid(k,v,model))return false
        prefs(c).edit().putString("key",k).putString("voice",v).putString("model",model).apply()
        return true
    }
    fun clear(c:Context){prefs(c).edit().clear().apply()}
    fun synthesize(c:Context,config:Config,text:String):File?{
        var connection:HttpsURLConnection?=null
        var output:File?=null
        var success=false
        try{
            val conn=URL("https://api.fish.audio/v1/tts").openConnection() as HttpsURLConnection
            connection=conn;conn.instanceFollowRedirects=false
            conn.connectTimeout=10000;conn.readTimeout=30000;conn.requestMethod="POST";conn.doOutput=true
            conn.setRequestProperty("Authorization","Bearer "+config.key)
            conn.setRequestProperty("Content-Type","application/json")
            conn.setRequestProperty("model",config.model)
            val body=JSONObject().put("text",text.take(2200)).put("reference_id",config.voice).put("format","mp3").toString().toByteArray(Charsets.UTF_8)
            conn.setFixedLengthStreamingMode(body.size);conn.outputStream.use{it.write(body)}
            if(conn.responseCode!=200)return null
            val file=File.createTempFile("minerva_voice_",".mp3",c.cacheDir);output=file
            conn.inputStream.use{input->file.outputStream().use{out->
                val buffer=ByteArray(8192);var total=0
                while(true){
                    if(Thread.currentThread().isInterrupted)return null
                    val n=input.read(buffer);if(n<0)break
                    total+=n;if(total>8*1024*1024)return null
                    out.write(buffer,0,n)
                }
            }}
            success=file.length()>0
            return if(success)file else null
        }catch(_:Exception){return null}
        finally{connection?.disconnect();if(!success)output?.delete()}
    }
}
