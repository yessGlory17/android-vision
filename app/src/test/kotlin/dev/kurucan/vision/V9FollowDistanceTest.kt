package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9FollowDistanceTest{
    @Test fun distanceChangesFollowThreshold(){
        val p=V9Navigation.Point(0f,0f);val a=V9Navigation.Point(2.5f,0f)
        assertTrue(V9CompanionFollow.needsMove(a,p,p,V9CompanionFollow.Distance.CLOSE))
        assertFalse(V9CompanionFollow.needsMove(a,p,p,V9CompanionFollow.Distance.FAR))
    }
    @Test fun farTargetIsFurther(){
        val p=V9Navigation.Point(0f,0f);val f=V9Navigation.Point(0f,-1.55f)
        val near=V9CompanionFollow.target(p,p,f,emptyList(),1,V9CompanionFollow.Distance.CLOSE)!!
        val far=V9CompanionFollow.target(p,p,f,emptyList(),1,V9CompanionFollow.Distance.FAR)!!
        assertTrue(V9Navigation.distance(p,far)>V9Navigation.distance(p,near))
    }
}
