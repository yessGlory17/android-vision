package dev.kurucan.vision

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.*

/** Quiet, seamless generated stereo ambience. No network, microphone or audio focus takeover. */
object V9AmbientSound {
    fun mode(enabled:Boolean,world:Int,rain:Int,heat:Int,busy:Boolean):Int =
        if(!enabled||heat>=2||busy||world !in listOf(WorldCatalog.BEACH,WorldCatalog.LOFT))0
        else if(world==WorldCatalog.BEACH&&rain>0)2 else 1
    fun samples(mode:Int,rate:Int=16000):ShortArray{
        val size=rate*8
        val data=ShortArray(size*2)
        val rng=kotlin.random.Random(42)
        var slow=0f;var fast=0f
        for(i in 0 until size){
            val noise=rng.nextFloat()*2f-1f
            slow=slow*.985f+noise*.015f
            fast=fast*.62f+noise*.38f
            val phase=i.toDouble()/size*2.0*PI
            val wave=(.42+.30*sin(phase)+.15*sin(phase*2.0+.7)).toFloat()
            val edge=min(1f,min(i,size-1-i)/(rate*.08f))
            val value=(slow*wave*3f+if(mode==2)fast*.23f else fast*.045f)*edge
            val pan=(.12*sin(phase)).toFloat()
            data[i*2]=(value*(1f-pan)*14000f).coerceIn(-32767f,32767f).toInt().toShort()
            data[i*2+1]=(value*(1f+pan)*14000f).coerceIn(-32767f,32767f).toInt().toShort()
        }
        return data
    }
    class Player {
        private var track:AudioTrack?=null
        private var current=0
        fun update(mode:Int,volume:Int){
            if(mode==current){runCatching{track?.setVolume(volume.coerceIn(0,100)/100f*.35f)};return}
            stop()
            if(mode==0)return
            runCatching {
                val pcm=samples(mode)
                val t=AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(16000).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                    .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(pcm.size*2).build()
                track=t
                check(t.write(pcm,0,pcm.size)==pcm.size)
                check(t.setLoopPoints(0,pcm.size/2,-1)==AudioTrack.SUCCESS)
                t.setVolume(volume.coerceIn(0,100)/100f*.35f)
                t.play();current=mode
            }.onFailure{stop()}
        }
        fun stop(){val old=track;track=null;current=0;runCatching{old?.release()}}
    }
}
