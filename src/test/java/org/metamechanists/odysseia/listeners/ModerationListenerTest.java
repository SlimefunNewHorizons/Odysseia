package org.metamechanists.odysseia.listeners;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModerationListenerTest {

    @Test
    void acceptsOnlyConfiguredDiscordChannelIds() {
        assertFalse(ModerationListener.isValidModerationChannel(null));
        assertFalse(ModerationListener.isValidModerationChannel(""));
        assertFalse(ModerationListener.isValidModerationChannel("REPLACE_ME"));
        assertFalse(ModerationListener.isValidModerationChannel("https://discord.com/api/webhooks/1/x"));
        assertTrue(ModerationListener.isValidModerationChannel("123456789012345678"));
    }
}
