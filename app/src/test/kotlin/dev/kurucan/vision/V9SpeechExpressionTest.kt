package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9SpeechExpressionTest {
 @Test fun expressiveOpeningThenTalk(){
  val clips=setOf("talk","success","heart","wave")
  assertEquals("success",V9Conversation.speakingClip("happy",0f,clips))
  assertEquals("talk",V9Conversation.speakingClip("happy",1200f,clips))
  assertEquals("talk",V9Conversation.speakingClip("unknown",0f,clips))
 }
 @Test fun fallbackWhenMissing(){assertEquals("talk",V9Conversation.speakingClip("shy",0f,setOf("talk")));assertEquals("talk",V9Conversation.speakingClip("concerned",0f,setOf("talk","think")))}
}
