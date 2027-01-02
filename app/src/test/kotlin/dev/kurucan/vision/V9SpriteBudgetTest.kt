package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9SpriteBudgetTest {
 @Test fun preservesHdUnlessNeeded(){assertEquals(1,V9SpriteBudget.sample(0,false));assertEquals(1,V9SpriteBudget.sample(1,false));assertEquals(2,V9SpriteBudget.sample(2,false));assertEquals(2,V9SpriteBudget.sample(0,true))}
 @Test fun cacheSeparatesResolution(){assertNotEquals(V9SpriteBudget.pageKey("dance",0,1),V9SpriteBudget.pageKey("dance",0,2))}
}
