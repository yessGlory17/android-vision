package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9LayoutAdvisorTest {
 @Test fun contextualPresets(){
  assertNull(V9LayoutAdvisor.suggest(null,0))
  assertEquals(SpatialPresets.Kind.MEDIA,V9LayoutAdvisor.suggest("com.google.android.youtube",2)?.kind)
  assertEquals(SpatialPresets.Kind.READING,V9LayoutAdvisor.suggest("com.android.chrome",1)?.kind)
  assertEquals(SpatialPresets.Kind.CODE,V9LayoutAdvisor.suggest("com.termux",3)?.kind)
  assertEquals(SpatialPresets.Kind.PRODUCTION,V9LayoutAdvisor.suggest("com.android.chrome",3)?.kind)
 }
 @Test fun explicitVoice(){assertNotNull(WakePhrase.command("Minerva, sugira um layout"));assertNotNull(WakePhrase.command("Minerva, layout inteligente"));assertNull(WakePhrase.command("Minerva, não organize para mim"))}
}
