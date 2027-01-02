package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9BehaviorMemoryTest {
 @Test fun explicitSelectionsRanked(){var counts=emptyMap<String,Int>();counts=V9BehaviorMemory.record(counts,"wave");counts=V9BehaviorMemory.record(counts,"heart");counts=V9BehaviorMemory.record(counts,"wave");assertEquals(listOf("wave","heart"),V9BehaviorMemory.ranked(counts,setOf("wave","heart")));assertEquals(counts,V9BehaviorMemory.record(counts,"idle"))}
 @Test fun bounded(){var counts=emptyMap<String,Int>();repeat(60){counts=V9BehaviorMemory.record(counts,"clip_$it")};assertEquals(40,counts.size);assertEquals(1000,V9BehaviorMemory.record(mapOf("wave" to 1000),"wave")["wave"])}
}
