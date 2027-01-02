package dev.kurucan.vision
import org.junit.Assert.*
import org.junit.Test
class V9SpatialMemoryTest{
    @Test fun roundTripAndWorldScope(){
        val saved=V9SpatialMemory.Saved(V9Navigation.Point(-2.5f,3f),true)
        assertEquals(saved,V9SpatialMemory.decode(V9SpatialMemory.encode(saved)))
        assertNotEquals(V9SpatialMemory.key(0,1),V9SpatialMemory.key(1,1))
        assertNotEquals(V9SpatialMemory.key(0,1),V9SpatialMemory.key(0,2))
    }
    @Test fun invalidValuesRejected(){
        for(raw in listOf(null,"","NaN,0,0","7,0,1","0,Infinity,0","0,0,2","0,0"))assertNull(V9SpatialMemory.decode(raw))
    }
}
