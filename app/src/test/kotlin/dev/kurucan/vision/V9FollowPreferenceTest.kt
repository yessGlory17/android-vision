package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9FollowPreferenceTest{
    @Test fun explicitSideOverridesRememberedSide(){
        assertEquals(-1,V9CompanionFollow.preferredSide(V9CompanionFollow.Side.LEFT,1))
        assertEquals(1,V9CompanionFollow.preferredSide(V9CompanionFollow.Side.RIGHT,-1))
        assertEquals(-1,V9CompanionFollow.preferredSide(V9CompanionFollow.Side.AUTO,-1))
    }
    @Test fun settingsAreBounded(){
        assertEquals(V9CompanionFollow.Side.AUTO,V9CompanionFollow.Side.from(-1))
        assertEquals(V9CompanionFollow.Side.RIGHT,V9CompanionFollow.Side.from(9))
    }
}
