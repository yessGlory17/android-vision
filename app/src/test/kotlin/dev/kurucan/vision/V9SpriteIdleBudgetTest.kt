package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9SpriteIdleBudgetTest{
 @Test fun delayedOncePerHide(){val b=V9SpriteIdleBudget();assertFalse(b.tick(0,false,false));assertFalse(b.tick(9999,false,false));assertTrue(b.tick(10000,false,false));assertFalse(b.tick(20000,false,true));assertFalse(b.tick(21000,true,true));assertTrue(b.tick(22000,false,true))}
 @Test fun visibleNeverTrimmed(){val b=V9SpriteIdleBudget();repeat(30){assertFalse(b.tick(it*1000L,true,true))}}
}
