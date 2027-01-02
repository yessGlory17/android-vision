package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9VoiceDeliveryTest{
 @Test fun optIn(){assertEquals(100,V9VoiceDelivery.rate(100,"happy",false));assertEquals(105,V9VoiceDelivery.rate(100,"happy",true));assertEquals(94,V9VoiceDelivery.rate(100,"concerned",true))}
 @Test fun bounded(){assertEquals(125,V9VoiceDelivery.rate(125,"happy",true));assertEquals(75,V9VoiceDelivery.rate(75,"concerned",true));assertEquals(100,V9VoiceDelivery.rate(100,"unknown",true))}
}
