package dev.kurucan.vision
import org.junit.Assert.*
import org.junit.Test
class V9BehaviorTest{
    private val clips=listOf("idle","walk","walk_back","sit_floor","wave","stretch","sleep","seat0").associateWith{
        V9Clip(it,it,"test",if(it=="idle"||it=="walk"||it=="walk_back")"loop" else "once",if(it=="seat0")"seated" else "full",4f)
    }
    @Test fun pathDetoursAndEdgesAreClear(){
        val a=V9Navigation.Point(-2f,-3f);val b=V9Navigation.Point(2f,-3f)
        val obstacles=listOf(V9Navigation.Obstacle(V9Navigation.Point(0f,-3f),0f,.9f,.36f))
        assertFalse(V9Navigation.clear(a,b,obstacles))
        val path=V9Navigation.route(a,b,obstacles)!!
        assertTrue(path.size>1);assertEquals(b,path.last())
        for((u,v) in (listOf(a)+path).zipWithNext())assertTrue(V9Navigation.clear(u,v,obstacles))
    }
    @Test fun sitThenStandBeforeWalking(){
        val b=V9Behavior(clips);b.reset(false)
        assertTrue(b.play("sit_floor",false,emptyList()))
        repeat(20){b.tick(100f,true,true,true,emptyList())}
        assertEquals(V9Behavior.Phase.HOLD,b.phase)
        b.play("walk",false,emptyList());assertEquals(V9Behavior.Phase.STAND,b.phase)
        repeat(20){b.tick(100f,true,true,true,emptyList())}
        assertEquals(V9Behavior.Phase.WALK,b.phase)
    }
    @Test fun walkingAcceleratesAndStopsWhileIneligible(){
        val b=V9Behavior(clips);b.reset(false)
        assertTrue(b.play("walk",false,emptyList()))
        val start=b.point
        b.tick(100f,true,true,true,emptyList())
        val first=V9Navigation.distance(start,b.point)
        assertTrue(first>0f && first<.04f)
        val p=b.point
        b.tick(100f,false,true,true,emptyList())
        assertEquals(p,b.point)
        b.tick(100f,true,true,true,emptyList())
        assertTrue(V9Navigation.distance(p,b.point)>first)
        repeat(100){b.tick(100f,true,true,true,emptyList())}
        assertEquals(V9Behavior.Phase.IDLE,b.phase)
        assertEquals(V9Navigation.spots[1].point.x,b.point.x,.001f)
        assertEquals(V9Navigation.spots[1].point.z,b.point.z,.001f)
    }
    @Test fun extendedClipKeepsAllFramesAndIndividualTiming(){
        val timing=List(48){if(it==0)400 else 100}
        val b=V9Behavior(clips+("rc28_pop" to V9Clip("rc28_pop","Pop","Dance","once","full",4f,timing)))
        assertTrue(b.play("rc28_pop",false,emptyList()))
        repeat(4){b.tick(100f,true,true,false,emptyList())}
        assertEquals(1,b.frame)
        repeat(46){b.tick(100f,true,true,false,emptyList())}
        assertEquals(47,b.frame)
        b.tick(100f,true,true,false,emptyList())
        assertEquals(V9Behavior.Phase.IDLE,b.phase)
    }
    @Test fun musicStartsDanceAndManualSelectionHasPriority(){
        val dance=V9Clip("rc28_pop_groove","Pop","Dance","once","full",4f,List(8){100})
        val b=V9Behavior(clips+(dance.id to dance))
        b.tick(100f,true,true,true,emptyList(),music=true)
        assertEquals(dance.id,b.key)
        b.play("wave",false,emptyList())
        b.tick(100f,true,true,true,emptyList(),music=true)
        assertEquals("wave",b.key)
    }
    @Test fun musicDoesNotStartDanceWhenDisabledOrBlocked(){
        val dance=V9Clip("rc28_pop_groove","Pop","Dance","once","full",4f,List(8){100})
        val b=V9Behavior(clips+(dance.id to dance))
        b.tick(100f,true,true,false,emptyList(),music=false)
        assertEquals("idle",b.key)
        val obstacle=V9Navigation.Obstacle(b.point,0f,1f,1f)
        b.tick(100f,true,true,true,listOf(obstacle),music=true)
        assertEquals("idle",b.key)
    }
    @Test fun restSpotRequiresClearFootprint(){
        val start=V9Navigation.spots[0].point
        val block=V9Navigation.Obstacle(V9Navigation.Point(start.x+.6f,start.z),0f,.25f,.25f)
        val chosen=V9Navigation.restSpot(start,listOf(block))
        assertNotNull(chosen)
        assertNotEquals(start,chosen!!.first.point)
        for((a,z) in (listOf(start)+chosen.second).zipWithNext())
            assertTrue(V9Navigation.clear(a,z,listOf(block)))
    }
    @Test fun cinemaSeatsCompanionWhenMusicIsAbsent(){
        val dance=V9Clip("rc28_pop_groove","Pop","Dance","once","full",4f,List(8){100})
        val b=V9Behavior(clips+(dance.id to dance))
        repeat(200){b.tick(100f,true,true,true,emptyList(),music=false,cinema=true)}
        assertEquals(V9Behavior.Phase.HOLD,b.phase)
        b.tick(100f,true,true,true,emptyList(),cinema=false)
        assertEquals(V9Behavior.Phase.STAND,b.phase)
    }
    @Test fun assistantReplyTriggersBoundedGesture(){
        val talk=V9Clip("talk","Talk","Base","loop","full",4f)
        val b=V9Behavior(clips+(talk.id to talk))
        b.onAssistantReply()
        b.tick(100f,true,true,true,emptyList())
        assertEquals("talk",b.key)
        repeat(20){b.tick(100f,true,true,true,emptyList())}
        assertEquals(V9Behavior.Phase.IDLE,b.phase)
    }
    @Test fun draggingCompanionRespectsFloorAndObstacles(){
        val b=V9Behavior(clips)
        val start=b.point
        val next=V9Navigation.Point(start.x-.4f,start.z)
        assertTrue(b.relocate(next,emptyList()))
        assertEquals(next,b.point)
        assertFalse(b.relocate(V9Navigation.Point(20f,-3f),emptyList()))
        val block=V9Navigation.Obstacle(V9Navigation.Point(next.x-.4f,next.z),0f,.15f,.2f)
        assertFalse(b.relocate(V9Navigation.Point(next.x-.8f,next.z),listOf(block)))
        assertEquals(next,b.point)
    }
    @Test fun explicitApproachWalksToTargetAndStays(){
        val b=V9Behavior(clips)
        val dest=V9Navigation.Point(.5f,-1.1f)
        assertTrue(b.approach(dest,emptyList()))
        repeat(100){b.tick(100f,true,true,true,emptyList(),stay=true)}
        assertEquals(dest.x,b.point.x,.001f);assertEquals(dest.z,b.point.z,.001f)
        repeat(400){b.tick(100f,true,true,true,emptyList(),stay=true)}
        assertEquals(dest.x,b.point.x,.001f);assertEquals(dest.z,b.point.z,.001f)
    }
    @Test fun summonFindsAlternativeWhenPreferredPointBlocked(){
        val a=V9Navigation.Point(1.65f,-3.15f)
        val desired=V9Navigation.Point(0f,-1.55f)
        val viewer=V9Navigation.Point(0f,0f)
        val obstacle=V9Navigation.Obstacle(desired,0f,.25f,.25f)
        val result=V9Navigation.near(a,desired,viewer,listOf(obstacle))
        assertNotNull(result)
        assertNotEquals(desired,result)
        assertTrue(V9Navigation.distance(result!!,viewer)>=.9f)
        assertNotNull(V9Navigation.route(a,result,listOf(obstacle)))
    }
    @Test fun quietClockAndIdleAnimation(){
        val b=V9Behavior(clips)
        repeat(200){b.tick(100f,true,false,true,emptyList())}
        assertEquals(V9Behavior.Phase.IDLE,b.phase)
        repeat(179){b.tick(100f,true,true,true,emptyList())}
        assertEquals(V9Behavior.Phase.IDLE,b.phase)
        b.tick(100f,true,true,true,emptyList());assertEquals(V9Behavior.Phase.WALK,b.phase)
        val p=b.point;b.tick(100f,false,true,true,emptyList());assertEquals(p,b.point)
        assertEquals(7,V9Behavior.frameFor(1750f,4f,"pingpong"))
        assertEquals(0,V9Behavior.frameFor(3500f,4f,"pingpong"))
    }
}
