package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9AnimationPacingTest {
    private fun clip(id:String,category:String="Base")=V9Clip(id,id,category,"once","full",8f)
    @Test fun gesturesAreSofter(){assertEquals(80f,V9AnimationPacing.advance(0f,100f,clip("heart")),.001f)}
    @Test fun preservesDanceAndWalking(){assertEquals(1f,V9AnimationPacing.scale(clip("rc28_jamal","Danças HD")),.001f);assertEquals(1f,V9AnimationPacing.scale(clip("walk")),.001f)}
    @Test fun preservesSeatedTransition(){assertEquals(1f,V9AnimationPacing.scale(clip("sit_floor")),.001f)}
}
