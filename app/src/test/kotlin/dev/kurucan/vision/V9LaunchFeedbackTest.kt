package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9LaunchFeedbackTest {
 @Test fun capacity(){assertTrue(V9LaunchFeedback.fits(2,1,3));assertFalse(V9LaunchFeedback.fits(2,2,3))}
 @Test fun accurateFeedback(){assertEquals("1 janela recuperada. 2 aberturas solicitadas.",V9LaunchFeedback.summary(1,2));assertEquals("Nenhuma abertura solicitada.",V9LaunchFeedback.summary(0,0))}
}
