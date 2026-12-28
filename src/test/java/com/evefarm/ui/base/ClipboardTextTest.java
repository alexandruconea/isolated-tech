package com.evefarm.ui.base;

import com.evefarm.util.LogLines;
import org.junit.jupiter.api.Test;

import java.awt.datatransfer.DataFlavor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClipboardTextTest {

    @Test
    void aClipboardUsedByAnotherProgramIsTriedAgain() throws Exception {
        SharedClipboard clipboard = new SharedClipboard(4);
        assertTrue(ClipboardText.copy(clipboard, "Tritanium"));
        assertEquals("Tritanium", clipboard.getData(DataFlavor.stringFlavor));
    }

    @Test
    void aClipboardThatStaysBusyIsGivenUp() {
        try (LogLines log = new LogLines(ClipboardText.class.getName())) {
            assertFalse(ClipboardText.copy(new SharedClipboard(1_000), "Tritanium"));
            assertEquals(1, log.all().size());
        }
    }
}
