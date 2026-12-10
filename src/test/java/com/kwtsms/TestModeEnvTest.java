/*
 * FILE:      src/test/java/com/kwtsms/TestModeEnvTest.java
 * CREATED:   2026-12-08 14:25 +03
 * TASK:      #2172
 * WHAT:      KWTSMS_TEST_MODE parsing: 1, true, yes, on enable test mode (any case, trimmed).
 * WHY:       only "1" was accepted, so KWTSMS_TEST_MODE=true sent live SMS.
 */
package com.kwtsms;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TestModeEnvTest {

    @Test
    void parseTestMode_onValues() {
        assertTrue(KwtSMS.parseTestMode("1"));
        assertTrue(KwtSMS.parseTestMode("true"));
        assertTrue(KwtSMS.parseTestMode("TRUE"));
        assertTrue(KwtSMS.parseTestMode(" yes "));
        assertTrue(KwtSMS.parseTestMode("on"));
    }

    @Test
    void parseTestMode_offValues() {
        assertFalse(KwtSMS.parseTestMode("0"));
        assertFalse(KwtSMS.parseTestMode("false"));
        assertFalse(KwtSMS.parseTestMode(""));
        assertFalse(KwtSMS.parseTestMode(null)); // unset
    }
}
