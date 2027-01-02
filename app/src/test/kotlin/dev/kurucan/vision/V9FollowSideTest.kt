package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9FollowSideTest {
    @Test fun preferredSideIsRetained(){
        val viewer=V9Navigation.Point(0f,0f)
        val forward=V9Navigation.Point(0f,-1.55f)
        val actor=V9Navigation.Point(-2f,0f)
        val target=V9CompanionFollow.target(actor,viewer,forward,emptyList(),1)
        assertNotNull(target)
        assertEquals(1,V9CompanionFollow.side(viewer,forward,target!!))
    }
    @Test fun oppositeSidesAreDistinct(){
        val viewer=V9Navigation.Point(0f,0f)
        val forward=V9Navigation.Point(0f,-1f)
        assertEquals(1,V9CompanionFollow.side(viewer,forward,V9Navigation.Point(1f,0f)))
        assertEquals(-1,V9CompanionFollow.side(viewer,forward,V9Navigation.Point(-1f,0f)))
    }
}
