package dev.kurucan.vision

data class V9Clip(val id:String,val title:String,val category:String,val mode:String,val kind:String,val fps:Float,val timing:List<Int> = emptyList())

/** State machine matching the V9.1 preview. All times count only while eligible. */
class V9Behavior(private val clips:Map<String,V9Clip>){
    enum class Phase { IDLE, ACTION, WALK, SIT_DOWN, HOLD, STAND, SEATED }
    private data class Request(val id:String,val auto:Boolean,val pose:Int=0)
    var phase=Phase.IDLE;private set
    var key="idle";private set
    var frame=0;private set
    var mirrored=false;private set
    var point=V9Navigation.spots[0].point;private set
    var manual=false;private set
    private var automatic=false
    private var elapsed=0f
    private var wait=18000f
    private var routineIndex=0
    private val personality=V9Personality()
    var learnedPreferences:Map<String,Int> = emptyMap()
    val disposition=V9Disposition()
    private var danceIndex=0
    private val dancePlaylist=clips.values.filter{it.category=="Danças HD"&&it.kind=="full"&&it.mode!="poses"}.map{it.id}
    var danceLoop=false;private set
    private var playlistIndex=0
    private var activePlaylist=dancePlaylist
    fun startDanceLoop(obstacles:List<V9Navigation.Obstacle>,favorites:Set<String>?=null):Boolean{
        val selected=V9DanceSequence.select(dancePlaylist,favorites)
        if(selected.isEmpty())return false
        resumeRoutine(obstacles);activePlaylist=selected;playlistIndex=0;danceLoop=true;return true
    }
    fun stopDanceLoop(){playlistPausedForDialogue=false;if(danceLoop){danceLoop=false;if(automatic&&key in dancePlaylist)idle()}}
    private var musicWait=0f
    private var danceClearWait=0f
    private var manualGrace=0f
    private var watching=false
    private var cinemaApproach=false
    private var pendingReply=false
    private var conversationClip:String?=null
    private var conversationElapsed=0f
    private var speechElapsed=0f
    private var speechState=false
    private val restPolicy=V9RestPolicy()
    private var virtualClock=0L
    private var autonomousRest=false
    val recoveringEnergy get()=autonomousRest&&(phase==Phase.HOLD||phase==Phase.SIT_DOWN)
    val dancing get()=phase==Phase.ACTION&&(key in dances||key in dancePlaylist)
    private var dialogueRequested=false
    private var playlistPausedForDialogue=false
    val danceSequenceActive get()=danceLoop||playlistPausedForDialogue
    val danceSequencePaused get()=playlistPausedForDialogue
    val danceSequenceSize get()=if(danceSequenceActive)activePlaylist.size else 0
    val danceSequencePosition get()=if(danceSequenceActive&&activePlaylist.isNotEmpty()&&playlistIndex>0)(playlistIndex-1)%activePlaylist.size+1 else 0
    fun skipDance():Boolean{
        if(!danceLoop||activePlaylist.isEmpty())return false
        if(phase==Phase.ACTION&&key in dancePlaylist)idle()
        danceClearWait=0f
        return true
    }
    private var socialIndex=0
    private var expressionIndex=0
    private val dances=listOf("rc28_pop_groove","rc28_samba","rc28_jamal","rc28_diva_pop","rc28_danca_divertida")
    private var pose=0
    private var queued:Request?=null
    private var seatNext:Request?=null
    private var standFrom=7
    private var path=mutableListOf<V9Navigation.Point>()
    private var target:V9Navigation.Spot?=null
    private var lastSpot:String?="direita"
    private var restAfterWalk=false
    private var walkSpeed=0f
    private var walkDistance=0f
    private var replanDelay=0f
    val seated get()=phase==Phase.HOLD||phase==Phase.SEATED
    fun reset(left:Boolean){
        playlistPausedForDialogue=false;danceLoop=false
        point=V9Navigation.spots[if(left)1 else 0].point;lastSpot=V9Navigation.spots[if(left)1 else 0].id
        manual=false;restPolicy.cancel();autonomousRest=false;dialogueRequested=false;virtualClock=0L;wait=18000f;routineIndex=0;personality.reset();disposition.reset();socialIndex=0;expressionIndex=0;danceIndex=0;musicWait=0f;manualGrace=0f;watching=false;cinemaApproach=false;pendingReply=false;idle()
    }
    private fun idle(){conversationClip=null;phase=Phase.IDLE;key="idle";frame=0;elapsed=0f;mirrored=false;automatic=false;queued=null;seatNext=null;path.clear();target=null;restAfterWalk=false;cinemaApproach=false;walkSpeed=0f;walkDistance=0f;replanDelay=0f}
    private fun begin(id:String,auto:Boolean,newPhase:Phase,newFrame:Int=0){
        key=id;phase=newPhase;automatic=auto;elapsed=0f;frame=newFrame;mirrored=false
    }
    fun resumeRoutine(obstacles:List<V9Navigation.Obstacle>){playlistPausedForDialogue=false;restPolicy.cancel();autonomousRest=false;danceLoop=false;wait=18000f;routineIndex=0;play("idle",true,obstacles)}
    fun play(id:String,auto:Boolean,obstacles:List<V9Navigation.Obstacle>,selectedPose:Int=0):Boolean{
        val c=clips[id]?:return false
        if(c.kind=="bust")return false
        conversationClip=null
        manual=!auto;if(!auto){playlistPausedForDialogue=false;restPolicy.cancel();autonomousRest=false;danceLoop=false;wait=18000f;manualGrace=12000f}
        val req=Request(id,auto,selectedPose.coerceIn(0,7))
        if(phase==Phase.STAND){queued=req;automatic=auto;return true}
        if(seated||phase==Phase.SIT_DOWN){
            if(seated&&c.kind=="seated"){begin(id,auto,Phase.SEATED);return true}
            if(seated&&id=="sit_floor"){begin(id,auto,Phase.HOLD,7);return true}
            standFrom=if(phase==Phase.SIT_DOWN)frame else 7
            queued=req;seatNext=null;begin("sit_floor",auto,Phase.STAND,standFrom);return true
        }
        if(id=="idle"){idle();return true}
        if(id=="walk"||id=="walk_back"){
            val dest=V9Navigation.choose(point,obstacles,lastSpot)?:run{idle();wait=8000f;return false}
            target=dest.first;path=dest.second.toMutableList();restAfterWalk=auto
            walkSpeed=0f;walkDistance=0f;replanDelay=0f
            begin(id,auto,Phase.WALK);return true
        }
        path.clear();target=null
        if(c.kind=="seated"){seatNext=req;begin("sit_floor",auto,Phase.SIT_DOWN);return true}
        if(id=="sit_floor"){seatNext=null;begin(id,auto,Phase.SIT_DOWN);return true}
        pose=req.pose;begin(id,auto,Phase.ACTION,if(c.mode=="poses")pose else 0);return true
    }
    /** Direct manipulation stays on the floor and cannot cross a blocked segment. */
    fun relocate(destination:V9Navigation.Point,obstacles:List<V9Navigation.Obstacle>):Boolean{
        if(!destination.x.isFinite()||!destination.z.isFinite())return false
        if(!V9Navigation.clear(point,destination,obstacles))return false
        if(V9Navigation.distance(point,destination)<.001f)return true
        playlistPausedForDialogue=false;danceLoop=false;idle();point=destination;lastSpot=null;watching=false
        manual=true;manualGrace=3000f;wait=8000f
        return true
    }
    /** Approach an explicit floor target without teleporting or forcing a seated sprite to walk. */
    fun approaching(destination:V9Navigation.Point):Boolean=phase==Phase.WALK&&target?.let{it.id=="user"&&V9Navigation.distance(it.point,destination)<.25f}==true
    fun approach(destination:V9Navigation.Point,obstacles:List<V9Navigation.Obstacle>):Boolean{
        if(!destination.x.isFinite()||!destination.z.isFinite()||"walk" !in clips)return false
        if(phase==Phase.STAND)return false
        if(seated||phase==Phase.SIT_DOWN){play("idle",true,obstacles);return false}
        if(V9Navigation.distance(point,destination)<.12f)return true
        if(phase==Phase.WALK&&target?.id=="user"&&V9Navigation.distance(target!!.point,destination)<.25f)return true
        val route=V9Navigation.route(point,destination,obstacles)?:return false
        playlistPausedForDialogue=false;danceLoop=false;idle();manual=false;watching=false
        target=V9Navigation.Spot("user",destination);path=route.toMutableList()
        begin("walk",true,Phase.WALK)
        return true
    }
    fun finishApproach(){if(phase==Phase.WALK&&target?.id=="user"&&path.lastOrNull()?.let{V9Navigation.distance(point,it)<.16f}==true)idle()}
    fun acknowledgeArrival(obstacles:List<V9Navigation.Obstacle>):Boolean{
        if(manual||danceLoop||phase!=Phase.IDLE)return false
        val id=listOf("wave","greeting","rc28_aceno").firstOrNull{it in clips}?:return false
        wait=maxOf(wait,12000f)
        return play(id,true,obstacles)
    }
    fun socialReady():Boolean=phase==Phase.IDLE&&!manual&&!pendingReply
    fun reactSocial(event:V9Social.Event,obstacles:List<V9Navigation.Obstacle>):Boolean{
        if(!socialReady())return false
        val choices=(if(event==V9Social.Event.NEAR)listOf("rc28_aceno","wave","greeting") else listOf("shy","wave","think","heart")).filter{it in clips}
        if(choices.isEmpty())return false
        val id=choices[socialIndex++%choices.size]
        wait=maxOf(wait,10000f)
        disposition.greet()
        return play(id,true,obstacles)
    }
    fun express(expression:String,obstacles:List<V9Navigation.Obstacle>):Boolean{
        if(!socialReady()||danceLoop)return false
        val choices=V9Conversation.gesture(expression).filter{it in clips}
        if(choices.isEmpty())return false
        val id=choices[expressionIndex++%choices.size]
        disposition.respond(expression)
        return play(id,true,obstacles)
    }
    fun onAssistantReply(){pendingReply=true}
    fun conversation(state:V9Conversation.State,obstacles:List<V9Navigation.Obstacle>,expression:String?=null){
        val speaking=state==V9Conversation.State.SPEAKING
        if(speaking!=speechState){speechState=speaking;speechElapsed=0f}
        val desired=if(speaking)V9Conversation.speakingClip(expression,speechElapsed,clips.keys) else V9Conversation.clip(state)
        dialogueRequested=desired!=null
        if(desired!=null&&danceLoop&&!manual){
            playlistPausedForDialogue=true;danceLoop=false
            if(phase==Phase.ACTION&&key in dancePlaylist)idle()
        }
        if(desired==null&&playlistPausedForDialogue){playlistPausedForDialogue=false;danceLoop=true}
        if(conversationClip!=null&&conversationClip!=desired)idle()
        if(desired==null||danceLoop||manual||desired !in clips)return
        // Stand naturally before speaking; never replace a manually selected seated pose.
        if(autonomousRest&&(phase==Phase.HOLD||phase==Phase.SIT_DOWN)){
            restPolicy.cancel();autonomousRest=false;play("idle",true,obstacles);return
        }
        // Spoken dialogue takes priority over an automatic standing gesture, never manual poses or locomotion.
        if(phase==Phase.ACTION&&automatic&&conversationClip==null)idle()
        if(phase!=Phase.IDLE)return
        if(play(desired,true,obstacles)){conversationClip=desired;conversationElapsed=0f}
    }
    fun tick(dtMs:Float,eligible:Boolean,quiet:Boolean,routine:Boolean,obstacles:List<V9Navigation.Obstacle>,music:Boolean=false,cinema:Boolean=false,stay:Boolean=false,busy:Boolean=false,allowAutoDance:Boolean=true,routineScale:Float=1f){
        if(!eligible||!dtMs.isFinite())return
        val dt=dtMs.coerceIn(0f,100f)
        virtualClock+=dt.toLong()
        if(speechState)speechElapsed=(speechElapsed+dt).coerceAtMost(1200f)
        danceClearWait=(danceClearWait-dt).coerceAtLeast(0f)
        if(automatic&&phase==Phase.ACTION&&(key in dances||key in dancePlaylist)&&(!allowAutoDance||(!music&&!danceLoop))){idle();return}
        if(danceLoop&&allowAutoDance&&quiet&&!manual&&phase==Phase.IDLE&&danceClearWait==0f){
            val clear=V9Navigation.clear(point,point,obstacles)&&listOf(-.65f,0f,.65f).all{x->listOf(-.65f,0f,.65f).all{z->V9Navigation.clear(point,V9Navigation.Point(point.x+x,point.z+z),obstacles)}}
            if(clear){watching=false;play(activePlaylist[playlistIndex++%activePlaylist.size],true,obstacles)}else danceClearWait=1500f
            return
        }
        disposition.tick(dt,phase==Phase.WALK||key in dances||key in dancePlaylist,phase==Phase.HOLD||phase==Phase.SEATED||key=="sleep",music)
        val restNow=restPolicy.update(virtualClock,disposition.energy,routine&&quiet&&!manual&&!music&&!danceLoop&&!cinema&&!dialogueRequested&&conversationClip==null&&"sit_floor" in clips)
        if(restNow&&phase==Phase.IDLE){autonomousRest=play("sit_floor",true,obstacles)}
        if(!restNow&&autonomousRest){autonomousRest=false;if(phase==Phase.HOLD||phase==Phase.SIT_DOWN)play("idle",true,obstacles)}
        musicWait=(musicWait-dt).coerceAtLeast(0f)
        if(phase==Phase.IDLE&&manual){
            manualGrace=(manualGrace-dt).coerceAtLeast(0f)
            if(manualGrace==0f)manual=false
        }
        if(!cinema&&watching){
            watching=false
            if(!manual&&(phase==Phase.HOLD||phase==Phase.SIT_DOWN))play("idle",true,obstacles)
        }
        if(cinema&&!music&&!danceLoop&&routine&&quiet&&!manual&&phase==Phase.IDLE&&stay){
            if(V9Navigation.clear(point,point,obstacles))watching=play("sit_floor",true,obstacles)
        }
        if(cinema&&!music&&routine&&quiet&&!manual&&phase==Phase.IDLE&&!stay){
            val rest=V9Navigation.restSpot(point,obstacles)
            if(rest!=null){
                if(V9Navigation.distance(point,rest.first.point)<.1f){
                    watching=play("sit_floor",true,obstacles)
                }else if("walk" in clips){
                    target=rest.first;path=rest.second.toMutableList()
                    restAfterWalk=true;cinemaApproach=true
                    walkSpeed=0f;walkDistance=0f;replanDelay=0f
                    begin("walk",true,Phase.WALK)
                }
            }
        }
        if(!cinema&&routine&&quiet&&!manual&&pendingReply&&phase==Phase.IDLE){
            pendingReply=false
            if(play("talk",true,obstacles))return
        }
        if(music&&!danceLoop&&quiet&&!manual&&musicWait==0f&&
            (phase==Phase.IDLE||phase==Phase.HOLD)){
            val choices=dances.filter{it in clips}
            val clear=listOf(-.65f,0f,.65f).all{x->listOf(-.65f,0f,.65f).all{z->
                V9Navigation.clear(point,V9Navigation.Point(point.x+x,point.z+z),obstacles)}}
            if(choices.isNotEmpty()&&clear){
                watching=false
                if(play(choices[danceIndex++%choices.size],true,obstacles)){musicWait=2500f;return}
            }else musicWait=3000f
        }
        val c=clips[key]?:return
        val step=1000f/c.fps
        if(conversationClip==key&&phase==Phase.ACTION){
            conversationElapsed+=dt
            // Sustain natural, slower gestures throughout actual speech, including once-only clips.
            frame=frameFor(conversationElapsed, c.fps.coerceIn(2f,5f), "pingpong")
            return
        }
        elapsed=if(phase==Phase.ACTION)V9AnimationPacing.advance(elapsed,dt,c) else elapsed+dt
        when(phase){
            Phase.IDLE->{
                frame=frameFor(elapsed,c.fps,"loop")
                if(!routine||manual||!quiet||cinema||danceLoop)return
                wait=(wait-dt*routineScale.coerceIn(.25f,1.5f)).coerceAtLeast(0f);if(wait>0f)return
                val choice=personality.choose(clips.keys,stay,busy,disposition,learnedPreferences)?:run{wait=8000f;return}
                val id=choice.id;wait=choice.nextDelay
                if(!play(id,true,obstacles,if(clips[id]?.mode=="poses")(routineIndex++%8) else 0)&&id=="walk")play("stretch",true,obstacles)
            }
            Phase.WALK->{
                // Accelerate and brake in floor coordinates; animation follows distance, not wall time.
                var remaining=0f
                var previousPoint=point
                for(nextPoint in path){remaining+=V9Navigation.distance(previousPoint,nextPoint);previousPoint=nextPoint}
                val desired=minOf(.85f,kotlin.math.sqrt(2f*1.8f*remaining))
                val previous=walkSpeed
                val delta=1.8f*dt/1000f
                walkSpeed=desired.coerceIn(maxOf(0f,walkSpeed-delta),walkSpeed+delta)
                var budget=(previous+walkSpeed)*.5f*dt/1000f
                replanDelay=(replanDelay-dt).coerceAtLeast(0f)
                while(path.isNotEmpty()&&budget>0f){
                    val b=path.first()
                    if(!V9Navigation.clear(point,b,obstacles)){
                        walkSpeed=0f
                        if(replanDelay>0f)return
                        replanDelay=350f
                        val retry=target?.let{V9Navigation.route(point,it.point,obstacles)}
                        if(retry.isNullOrEmpty()){idle();wait=8000f;return}
                        path=retry.toMutableList();return
                    }
                    val d=V9Navigation.distance(point,b)
                    if(d<.0001f){path.removeAt(0);continue}
                    val n=minOf(d,budget)
                    val dx=b.x-point.x
                    if(kotlin.math.abs(dx)>.06f)mirrored=dx<0f
                    point=V9Navigation.Point(point.x+(b.x-point.x)*n/d,point.z+(b.z-point.z)*n/d)
                    walkDistance+=n;budget-=n;if(n>=d-.0001f)path.removeAt(0)
                }
                if(path.isEmpty()){
                    val rest=restAfterWalk&&(!cinemaApproach||cinema);val cinemaRest=cinemaApproach&&cinema
                    val auto=automatic;lastSpot=target?.id?:lastSpot
                    idle();if(rest){val started=play("sit_floor",auto,obstacles);if(cinemaRest)watching=started}
                }else frame=frameFor(walkDistance/.85f*1000f,c.fps,"loop")
            }
            Phase.SIT_DOWN->{
                frame=minOf(7,(elapsed/step).toInt())
                if(elapsed>=step*8){val next=seatNext;seatNext=null
                    if(next!=null)begin(next.id,next.auto,Phase.SEATED)
                    else begin("sit_floor",automatic,Phase.HOLD,7)
                }
            }
            Phase.HOLD->if(!autonomousRest&&!(cinema&&!music&&routine&&automatic)&&elapsed>=if(automatic)14500f else 7000f){
                standFrom=7;queued=null;begin("sit_floor",automatic,Phase.STAND,7)
            }
            Phase.STAND->{
                frame=maxOf(0,standFrom-(elapsed/step).toInt())
                if(elapsed>=step*(standFrom+1)){val next=queued;idle();if(next!=null)play(next.id,next.auto,obstacles,next.pose)}
            }
            Phase.SEATED->frame=frameFor(elapsed,c.fps,if(c.mode=="once")"pingpong" else c.mode)
            Phase.ACTION->{
                if(c.timing.isNotEmpty()){
                    val total=c.timing.sum()
                    if(total<=0||elapsed>=total){idle();return}
                    frame=timedFrame(elapsed,c.timing)
                    return
                }
                if(c.mode=="poses"){if(automatic&&elapsed>=3500f){idle();return};frame=pose;return}
                if(c.mode=="loop"||c.mode=="pingpong"){
                    if(automatic&&conversationClip!=key&&elapsed>=step*(if(c.mode=="pingpong")14 else 8)){idle();return}
                    frame=frameFor(elapsed,c.fps,c.mode);return
                }
                val forward=step*8;val reverse=key in listOf("sit","sit_alt","sit_alt2","sleep")
                val hold=if(key=="sleep")2500f else 650f
                val duration=forward+hold+if(reverse)step*7 else 0f
                if(elapsed>=duration){idle();return}
                frame=if(elapsed<forward)(elapsed/step).toInt() else if(elapsed<forward+hold||!reverse)7 else maxOf(0,6-((elapsed-forward-hold)/step).toInt())
            }
        }
    }
    companion object{
        fun timedFrame(t:Float,timing:List<Int>):Int{
            var left=t.coerceAtLeast(0f)
            for((index,ms) in timing.withIndex()){
                if(left<ms)return index
                left-=ms
            }
            return (timing.size-1).coerceAtLeast(0)
        }
        fun frameFor(t:Float,fps:Float,mode:String):Int{
            val i=(t*fps/1000f).toInt().coerceAtLeast(0)
            return when(mode){"pingpong"->7-kotlin.math.abs(7-i%14);"loop"->i%8;else->minOf(7,i)}
        }
    }
}
