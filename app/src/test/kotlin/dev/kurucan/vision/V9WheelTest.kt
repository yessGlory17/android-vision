package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9WheelTest {
    @Test fun sevenActionsHaveDistinctTargets(){val slots=V9Wheel.slots(7);assertEquals(7,slots.size);assertEquals(7,slots.distinct().size);assertEquals(.47f,slots.first().y,.001f)}
}
