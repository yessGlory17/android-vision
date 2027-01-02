package dev.kurucan.vision
import org.junit.Assert.*
import org.junit.Test
class V9SpatialAwarenessTest{
    @Test fun monitorCorridorDistinguishesSideFromCenter(){
        val viewer=V9Navigation.Point(0f,0f)
        val monitor=V9Navigation.Obstacle(V9Navigation.Point(0f,-3f),0f,1f,.3f)
        assertTrue(V9SpatialAwareness.occludes(V9Navigation.Point(0f,-1.5f),viewer,monitor))
        assertFalse(V9SpatialAwareness.occludes(V9Navigation.Point(2f,-1.5f),viewer,monitor))
        val from=V9Navigation.Point(0f,-1.5f)
        val next=V9SpatialAwareness.sideSpot(from,viewer,listOf(monitor),listOf(monitor))!!
        assertTrue(V9SpatialAwareness.safe(next,viewer,listOf(monitor)))
        assertNotNull(V9Navigation.route(from,next,listOf(monitor)))
    }
}
