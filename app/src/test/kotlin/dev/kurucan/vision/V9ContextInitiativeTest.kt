package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9ContextInitiativeTest {
 @Test fun workspaceRequiresStablePresenceAndCooldown(){
  val a=V9Initiative()
  assertNull(a.tick(0,true,false,false,false))
  assertNull(a.tick(1000,true,false,false,false,true))
  assertEquals(V9Initiative.Event.WORKSPACE,a.tick(16000,true,true,false,false,true))
  assertNull(a.tick(140000,true,true,false,false,true))
 }
 @Test fun closedWorkspaceDoesNotTrigger(){
  val a=V9Initiative()
  a.tick(0,true,false,false,false,true)
  a.tick(1000,true,false,false,false,false)
  assertEquals(V9Initiative.Event.ARRIVAL,a.tick(20000,true,true,false,false,false))
 }
}
