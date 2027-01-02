package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9RenderPressureTest {
 @Test fun memoryPressureCapsAndRecovers(){
  val p=RenderPolicy();p.tune(true);p.memory(true);p.constrain(0,0)
  assertEquals(.70f,p.scale,.001f)
  repeat(20){p.sample(60,20,0,0)};assertEquals(.70f,p.scale,.001f)
  p.memory(false);repeat(7){p.sample(60,20,0,0)};assertEquals(.70f,p.scale,.001f)
  p.sample(60,20,0,0);assertEquals(.85f,p.scale,.001f)
 }
 @Test fun thermalTransitionResetsRecovery(){
  val p=RenderPolicy();p.tune(true);p.constrain(0,2);repeat(7){p.sample(60,20,0,2)}
  repeat(8){p.sample(60,20,0,0)}
  assertEquals(.85f,p.scale,.001f)
 }
}
