package io.github.drizefrize0.vetocore.share;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import org.junit.jupiter.api.Test;

class ShareWordsTest {

    @Test
    void findsEveryWordInAnyCase() {
        assertEquals(EnumSet.of(ShareWords.Kind.ITEM, ShareWords.Kind.ENDER), ShareWords.find("look [ITEM] and [ec] and [i]"));
        assertEquals(EnumSet.of(ShareWords.Kind.INV), ShareWords.find("[Inventory]"));
        assertEquals(ShareWords.Kind.ITEM, ShareWords.kind("[I]"));
        assertTrue(ShareWords.find("item inv [items] [ inv ]").isEmpty());
    }

    @Test
    void mentionsNeedTheWholeName() {
        assertTrue(ShareWords.mention("Steve").matcher("hey @steve!").find());
        assertFalse(ShareWords.mention("Steve").matcher("hey Steven").find());
        assertFalse(ShareWords.mention("Steve").matcher("hey x_Steve").find());
    }
}
