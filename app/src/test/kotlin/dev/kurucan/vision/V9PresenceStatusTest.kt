package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9PresenceStatusTest{
    @Test fun motionTakesPriority(){assertEquals("Aproximando",V9PresenceStatus.title(V9Behavior.Phase.WALK,"walk",false,false,true,true,false))}
    @Test fun restAndSpeech(){assertEquals("Recuperando energia",V9PresenceStatus.title(V9Behavior.Phase.HOLD,"sit_floor",false,false,false,false,true));assertEquals("Falando",V9PresenceStatus.title(V9Behavior.Phase.ACTION,"talk",false,false,false,false,false))}
}
