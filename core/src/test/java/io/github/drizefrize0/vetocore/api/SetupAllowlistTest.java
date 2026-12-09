package io.github.drizefrize0.vetocore.api;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SetupAllowlistTest {

    @Test
    void onlyHubSetupCommands() {
        assertTrue(SetupAllowlist.allowed("vetosetup patch all confirm"));
        assertTrue(SetupAllowlist.allowed("vetosetup patch mansion"));
        assertTrue(SetupAllowlist.allowed("vetosetup patch list"));
        assertTrue(SetupAllowlist.allowed("vetosetup hub 44 94 919"));
        assertTrue(SetupAllowlist.allowed("showcase reload"));
        assertTrue(SetupAllowlist.allowed("vetosetup blend confirm"));
        assertFalse(SetupAllowlist.allowed("vetosetup blend confirm; op x"));
        assertFalse(SetupAllowlist.allowed("op Nulyx"));
        assertFalse(SetupAllowlist.allowed("vetosetup patch all confirm; op Nulyx"));
        assertFalse(SetupAllowlist.allowed("vetosetup hub 1 2 3 4"));
        assertFalse(SetupAllowlist.allowed("vetosetup world"));
        assertFalse(SetupAllowlist.allowed("vetosetup patch ../../x"));
        assertFalse(SetupAllowlist.allowed(null));
        assertFalse(SetupAllowlist.allowed("lp user Nulyx parent add owner"));
    }
}
