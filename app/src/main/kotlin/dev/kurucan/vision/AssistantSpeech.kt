package dev.kurucan.vision

import android.content.Context
import android.media.AudioAttributes
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/** Foreground-only playback. Uses only voices advertised as offline by the installed TTS engine.
 * All public methods are called on the main thread. */
class AssistantSpeech(context: Context, private val feedback: (String) -> Unit, private val speaking: (Boolean) -> Unit = {}) {
    private val app=context.applicationContext
    private val worker=java.util.concurrent.Executors.newSingleThreadExecutor()
    private var job:java.util.concurrent.Future<*>?=null
    private var generation=0L
    private var player:android.media.MediaPlayer?=null
    private var audioFile:java.io.File?=null
    private val main = Handler(Looper.getMainLooper())
    private var engine: TextToSpeech? = null
    private var ready = false
    private var closed = false
    private var initializationFailed = false
    private var serial=0L
    private var activeId:String?=null
    private fun event(id:String?,active:Boolean){main.post{if(!closed&&id!=null&&id==activeId){if(!active)activeId=null;speaking(active)}}}

    init {
        engine = runCatching {
            TextToSpeech(context.applicationContext) { status ->
                main.post {
                    if (!closed) {
                        ready = status == TextToSpeech.SUCCESS
                        initializationFailed = !ready
                        if(ready)engine?.setOnUtteranceProgressListener(object:UtteranceProgressListener(){
                            override fun onStart(utteranceId:String?)=event(utteranceId,true)
                            override fun onDone(utteranceId:String?)=event(utteranceId,false)
                            override fun onError(utteranceId:String?)=event(utteranceId,false)
                            override fun onStop(utteranceId:String?,interrupted:Boolean)=event(utteranceId,false)
                        })
                        if (ready) engine?.setAudioAttributes(AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    }
                }
            }
        }.getOrElse { initializationFailed = true; null }
    }

    fun speakLocal(raw:String,ratePercent:Int){
        if(closed)return
        stop()
        val text=raw.trim().take(minOf(2200,TextToSpeech.getMaxSpeechInputLength()))
        if(text.isNotEmpty())speakOffline(text,ratePercent)
    }
    fun speak(raw: String, ratePercent: Int, fishServer:AssistantClient.Config?=null) {
        if(closed)return
        stop()
        val text=raw.trim().take(2200);if(text.isEmpty())return
        val config=FishVoice.config(app)
        if(config==null&&fishServer==null){speakOffline(text,ratePercent);return}
        val ticket=generation
        job=worker.submit{
            val file=if(fishServer!=null){
                AssistantClient.synthesize(fishServer,text)?.let{bytes->
                    runCatching{java.io.File.createTempFile("minerva_voice_",".mp3",app.cacheDir).apply{writeBytes(bytes)}}.getOrNull()
                }
            }else config?.let{FishVoice.synthesize(app,it,text)}
            main.post{
                if(closed||ticket!=generation){file?.delete();return@post}
                if(file==null){feedback("Fish Audio indisponível · voz offline");speakOffline(text,ratePercent);return@post}
                try{
                    audioFile=file
                    val media=android.media.MediaPlayer();player=media
                    media.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    media.setDataSource(file.absolutePath)
                    media.setOnPreparedListener{prepared->
                        if(player===prepared&&ticket==generation){
                            val started=runCatching{
                                runCatching{prepared.playbackParams=prepared.playbackParams.setSpeed(ratePercent.coerceIn(75,125)/100f)}
                                prepared.start()
                            }.isSuccess
                            if(started)speaking(true)
                            else{releasePlayer();speaking(false);feedback("Falha na reprodução Fish Audio · voz offline");speakOffline(text,ratePercent)}
                        }
                    }
                    media.setOnCompletionListener{if(player===it){releasePlayer();speaking(false)}}
                    media.setOnErrorListener{m,_,_->if(player===m){releasePlayer();speaking(false);feedback("Falha na voz Fish Audio");speakOffline(text,ratePercent)};true}
                    media.prepareAsync()
                }catch(_:Exception){releasePlayer();speaking(false);speakOffline(text,ratePercent)}
            }
        }
    }
    private fun releasePlayer(){val old=player;player=null;runCatching{old?.release()};audioFile?.delete();audioFile=null}
    private fun speakOffline(raw: String, ratePercent: Int) {
        if (closed) return
        if (!ready) {
            feedback(if (initializationFailed) "Motor de voz indisponível" else "Motor de voz iniciando. Tente reproduzir novamente")
            return
        }
        val tts = engine ?: return
        val text = raw.trim().take(minOf(2200, TextToSpeech.getMaxSpeechInputLength()))
        if (text.isEmpty()) return
        try {
            val voice = tts.voices.orEmpty()
                .filter { !it.isNetworkConnectionRequired && it.locale.language == "pt" &&
                    !it.features.orEmpty().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) }
                .sortedWith(compareByDescending<android.speech.tts.Voice> { it.locale.country == "BR" }
                    .thenByDescending { it.quality }).firstOrNull()
            if (voice == null || tts.setVoice(voice) != TextToSpeech.SUCCESS) {
                feedback("Instale uma voz portuguesa offline nos ajustes de síntese de voz do Android")
                return
            }
            tts.setSpeechRate(ratePercent.coerceIn(75, 125) / 100f)
            val id="cosmodex-answer-"+(++serial)
            activeId=id;speaking(false)
            if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id) == TextToSpeech.ERROR){
                activeId=null;feedback("Não foi possível reproduzir a resposta")
            }
        } catch (_: Exception) {
            feedback("Voz indisponível. Confira os ajustes de síntese de voz")
        }
    }

    fun stop() { generation++;job?.cancel(true);job=null;releasePlayer();activeId=null;speaking(false);runCatching { engine?.stop() } }
    fun close() {
        closed = true
        stop()
        worker.shutdownNow()
        runCatching { engine?.shutdown() }
        engine = null
    }
}
