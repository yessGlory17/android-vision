package dev.kurucan.vision
import org.junit.Assert.*
import org.junit.Test
class V9PreviewTest{
    @Test fun fullDancePreviewUsesAllPagesAndLoops(){
        val c=V9Clip("dance","Dance","test","once","full",4f,List(48){100})
        assertEquals(47,V9Preview.frame(c,4750f))
        assertEquals(0,V9Preview.frame(c,4800f))
        assertEquals(8,V9Preview.frame(c,800f))
    }
    @Test fun posesStayStillAndInvalidTimeIsSafe(){
        val c=V9Clip("pose","Pose","test","poses","full",4f)
        assertEquals(2,V9Preview.frame(c,Float.NaN))
    }
}
