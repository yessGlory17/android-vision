package dev.kurucan.vision
import org.junit.Assert.*
import org.junit.Test
class V9WaypointsTest{
    @Test fun destinationsAreReachableInEmptySpace(){
        val from=V9Navigation.Point(0f,-1f)
        val viewer=V9Navigation.Point(0f,0f)
        for(d in V9Waypoints.destinations){
            assertEquals(d.point,V9Waypoints.resolve(from,viewer,d,emptyList()))
        }
        assertEquals(2,V9Waypoints.destinations.count{it.rest})
    }
    @Test fun blockedDestinationUsesReachableAlternative(){
        val from=V9Navigation.Point(0f,-1f)
        val viewer=V9Navigation.Point(0f,0f)
        val d=V9Waypoints.destinations.first()
        val obstacles=listOf(V9Navigation.Obstacle(d.point,0f,.3f,.3f))
        val result=V9Waypoints.resolve(from,viewer,d,obstacles)
        assertNotNull(result)
        assertNotEquals(d.point,result)
        assertNotNull(V9Navigation.route(from,result!!,obstacles))
    }
}
