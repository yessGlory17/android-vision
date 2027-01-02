package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9DanceSequenceTest {
    @Test fun favoritePlaylist(){assertEquals(listOf("b","c"),V9DanceSequence.select(listOf("a","b","b","c"),setOf("b","c","missing")))}
    @Test fun allAndEmpty(){assertEquals(listOf("a","b"),V9DanceSequence.select(listOf("a","a","b")));assertTrue(V9DanceSequence.select(listOf("a"),emptySet()).isEmpty())}
}
