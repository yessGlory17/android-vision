package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9FollowRetryTest {
    @Test fun blockedPathsBackOff(){val r=V9FollowRetry();assertTrue(r.ready(0));r.result(0,false);assertFalse(r.ready(1999));assertTrue(r.ready(2000));r.result(2000,false);assertFalse(r.ready(5999));assertTrue(r.ready(6000))}
    @Test fun successfulPathResets(){val r=V9FollowRetry();r.result(0,false);r.result(2000,true);assertTrue(r.ready(2000));r.result(2000,false);r.reset();assertTrue(r.ready(2000))}
}
