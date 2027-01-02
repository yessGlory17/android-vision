package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9CompanionFollowTest {
    @Test fun sideTargetKeepsSpace(){val v=V9Navigation.Point(0f,0f);val t=V9CompanionFollow.target(V9Navigation.Point(2f,-3f),v,V9Navigation.Point(0f,-1f),emptyList())!!;assertTrue(kotlin.math.abs(t.x)>=1.3f);assertTrue(V9Navigation.distance(t,v) in 1.15f..2.6f)}
    @Test fun noConstantReposition(){val v=V9Navigation.Point(0f,0f);assertFalse(V9CompanionFollow.needsMove(V9Navigation.Point(1.5f,-1f),v,v));assertTrue(V9CompanionFollow.needsMove(V9Navigation.Point(0f,-4f),v,v));assertTrue(V9CompanionFollow.needsMove(V9Navigation.Point(.2f,0f),v,v))}
}
