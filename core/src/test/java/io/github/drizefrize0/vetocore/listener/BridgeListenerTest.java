package io.github.drizefrize0.vetocore.listener;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.net.URI;
import org.junit.jupiter.api.Test;

class BridgeListenerTest {

    @Test
    void takesTheTextureIdFromASkinUrl() throws Exception {
        assertEquals("292009a4925b58f02c77dadc3ecef07ea4c7472f64e0fdc32ce5522489362680", BridgeListener.skinId(
                URI.create("http://textures.minecraft.net/texture/292009a4925b58f02c77dadc3ecef07ea4c7472f64e0fdc32ce5522489362680").toURL()));
        assertNull(BridgeListener.skinId(null));
    }
}
