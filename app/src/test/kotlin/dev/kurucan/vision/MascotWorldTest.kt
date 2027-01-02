package dev.kurucan.vision
import org.junit.Assert.*
import org.junit.Test
class MascotWorldTest {
    @Test fun headMovementDoesNotChangeWorldAnchor() {
        val w=MascotWorld();val eye=floatArrayOf(0f,0f,0f);val p=FloatArray(3);val q=FloatArray(3)
        w.anchor(eye,0f,false);w.position(p);eye[0]=2f;eye[1]=1f;w.position(q)
        assertArrayEquals(p,q,0f);assertEquals(-1.60f,w.floor,0f)
    }
    @Test fun walkStaysOnFloorAndReachesDestination() {
        val w=MascotWorld();w.anchor(floatArrayOf(0f,0f,0f),0f,false);val a=FloatArray(3);val b=FloatArray(3)
        w.position(a);w.beginWalk(true);w.walk(MascotWorld.WALK_MS/2);assertEquals(0f,w.x,.001f)
        w.walk(MascotWorld.WALK_MS);w.position(b)
        assertEquals(-MascotWorld.SIDE,b[0],.001f);assertEquals(a[1],b[1],0f);assertEquals(a[2],b[2],0f)
    }
}
