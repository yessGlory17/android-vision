package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9ActivityProfileTest{
    @Test fun quietIsLessIntrusive(){assertFalse(V9ActivityProfile.QUIET.spontaneousVoice);assertFalse(V9ActivityProfile.QUIET.social);assertTrue(V9ActivityProfile.QUIET.routineScale<1f)}
    @Test fun profilesBounded(){assertEquals(V9ActivityProfile.QUIET,V9ActivityProfile.from(-3));assertEquals(V9ActivityProfile.ACTIVE,V9ActivityProfile.from(9))}
}
