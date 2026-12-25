package com.cleanyourtv.stream;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class StartupWatchdogPolicyTest {

    @Test
    public void armsOnlyWhenStartedAndIntendingToPlayBeforeReady() {
        assertTrue(StartupWatchdogPolicy.shouldArm(true, true, false, false, true));
        assertFalse(StartupWatchdogPolicy.shouldArm(false, true, false, false, true));
        assertFalse(StartupWatchdogPolicy.shouldArm(true, false, false, false, true));
        assertFalse(StartupWatchdogPolicy.shouldArm(true, true, true, false, true));
        assertFalse(StartupWatchdogPolicy.shouldArm(true, true, false, true, true));
        assertFalse(StartupWatchdogPolicy.shouldArm(true, true, false, false, false));
    }

    @Test
    public void cancelAndRearmInvalidateStaleTokens() {
        StartupWatchdogPolicy policy = new StartupWatchdogPolicy();
        int t1 = policy.arm();
        assertTrue(policy.isActive());

        int t2 = policy.arm();
        assertFalse(policy.consumeTimeout(t1, true, true, false, false, true));
        assertTrue(policy.isActive());

        policy.cancel();
        assertFalse(policy.isActive());
        assertFalse(policy.consumeTimeout(t2, true, true, false, false, true));
    }

    @Test
    public void timeoutConsumesOnceAndRespectsReadyOrPausedState() {
        StartupWatchdogPolicy policy = new StartupWatchdogPolicy();
        int t1 = policy.arm();
        assertTrue(policy.consumeTimeout(t1, true, true, false, false, true));
        assertFalse(policy.isActive());
        assertFalse(policy.consumeTimeout(t1, true, true, false, false, true));

        int t2 = policy.arm();
        assertFalse(policy.consumeTimeout(t2, true, true, true, false, true));

        int t3 = policy.arm();
        assertFalse(policy.consumeTimeout(t3, true, true, false, false, false));
    }

    @Test
    public void completionGuardRejectsLiveAndUnknownDurationStreams() {
        assertTrue(StartupWatchdogPolicy.canCompleteEpisode(true, true, true));
        assertFalse(StartupWatchdogPolicy.canCompleteEpisode(false, true, true));
        assertFalse(StartupWatchdogPolicy.canCompleteEpisode(true, false, true));
        assertFalse(StartupWatchdogPolicy.canCompleteEpisode(true, true, false));
    }
}
