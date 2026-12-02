package com.quackers29.businesscraft.forge.network;

import com.quackers29.businesscraft.forge.platform.ForgeNetworkMessages;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

/**
 * The Forge channel itself needs the mod loader, so only the untyped guard in front of it is
 * covered here. Packet registration is exercised by the dedicated server boot.
 */
class ForgeModMessagesTest {

    /** The adapter takes untyped objects from common code: wrong types must be ignored, not cast. */
    @Test
    void sendsToSomethingThatIsNotAPlayerOrPositionAreIgnored() {
        ForgeNetworkMessages messages = new ForgeNetworkMessages();

        assertDoesNotThrow(() -> messages.sendToPlayer(new Object(), "not a player"));
        assertDoesNotThrow(() -> messages.sendToAllTrackingChunk(new Object(), "not a level", "not a position"));
    }
}
