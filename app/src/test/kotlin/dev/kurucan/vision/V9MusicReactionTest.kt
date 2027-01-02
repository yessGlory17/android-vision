package dev.kurucan.vision
import org.junit.Assert.*
import org.junit.Test
class V9MusicReactionTest {
    private fun behavior():V9Behavior {
        val clips=listOf("idle","sit_floor","rc28_pop_groove").associateWith{V9Clip(it,it,"Base","once","full",4f)}
        return V9Behavior(clips)
    }
    @Test fun musicWorksInCinemaWithoutRoutine(){
        val b=behavior()
        b.tick(100f,true,true,false,emptyList(),music=true,cinema=true)
        assertEquals("rc28_pop_groove",b.key)
        b.tick(100f,true,true,false,emptyList(),music=false,cinema=true)
        assertEquals("idle",b.key)
    }
    @Test fun manualAndThermalProtectionRemain(){
        val b=behavior()
        b.tick(100f,true,true,false,emptyList(),music=true)
        assertEquals("rc28_pop_groove",b.key)
        b.tick(100f,true,true,false,emptyList(),music=false,allowAutoDance=false)
        assertEquals("idle",b.key)
    }
}
