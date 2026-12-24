package io.github.drizefrize0.vetocore.listener;

import java.net.URL;

/** Picks the texture ID out of a skin's address, so Discord can show the head the player is wearing. */
final class SkinTexture {

    private SkinTexture() {
    }

    /** The end of http://textures.minecraft.net/texture/&lt;id&gt;, or null without a skin. */
    static String id(URL skin) {
        if (skin == null) {
            return null;
        }
        String path = skin.getPath();
        return path.substring(path.lastIndexOf('/') + 1);
    }
}
