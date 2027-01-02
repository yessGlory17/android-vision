package dev.kurucan.vision
import org.junit.Assert.*
import org.junit.Test
class V9DecodeGuardTest{
    @Test fun failedAssetsBackOffWithoutBlockingOtherAssets(){
        val g=V9DecodeGuard()
        assertTrue(g.allowed("a",100L))
        g.failure("a",100L)
        assertFalse(g.allowed("a",3099L))
        assertTrue(g.allowed("b",100L))
        assertTrue(g.allowed("a",3100L))
        g.failure("a",3100L);g.success("a")
        assertTrue(g.allowed("a",3101L))
    }
    @Test fun bookkeepingIsBounded(){
        val g=V9DecodeGuard(3000L,2)
        g.failure("a",0L);g.failure("b",0L);g.failure("c",0L)
        assertTrue(g.allowed("a",1L))
        assertFalse(g.allowed("c",1L))
    }
}
