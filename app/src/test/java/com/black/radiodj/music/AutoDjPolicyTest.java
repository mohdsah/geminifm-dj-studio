package com.black.radiodj.music;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AutoDjPolicyTest {

    @Test
    public void restartsStreamOnlyWhenWantedIdleAndServerFreeOrUnknown() {
        assertTrue(AutoDjPolicy.shouldRestartStream(true, true, false, 0));
        assertTrue(AutoDjPolicy.shouldRestartStream(true, true, false, -1));
        assertFalse(AutoDjPolicy.shouldRestartStream(true, true, false, 1)); // DJ lain sedang siaran
        assertFalse(AutoDjPolicy.shouldRestartStream(true, true, true, 0));  // sudah menyambung
        assertFalse(AutoDjPolicy.shouldRestartStream(false, true, false, 0)); // pengguna menghentikan siaran
        assertFalse(AutoDjPolicy.shouldRestartStream(true, false, false, 0)); // AutoDJ tidak berjalan
    }

    @Test
    public void foregroundStartFromReceiverFollowsAndroidRules() {
        assertTrue(AutoDjPolicy.canStartForegroundFromReceiver(30, false));
        assertTrue(AutoDjPolicy.canStartForegroundFromReceiver(33, true));
        assertTrue(AutoDjPolicy.canStartForegroundFromReceiver(34, true));
        assertFalse(AutoDjPolicy.canStartForegroundFromReceiver(34, false)); // bukan boot (contoh selepas kemas kini)
        assertFalse(AutoDjPolicy.canStartForegroundFromReceiver(35, true));  // Android 15 menyekat dari boot
    }
}
