package com.evefarm.ui;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.util.LogLines;
import org.junit.jupiter.api.Test;

import java.awt.datatransfer.Clipboard;
import java.awt.datatransfer.ClipboardOwner;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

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

    @Test
    void thePasteButtonSaysWhenNothingCouldBeRead() {
        SettingsDao settings = mock(SettingsDao.class);
        when(settings.getOrDefault(any(), any())).thenReturn("Pyerite 5");
        PasteBox box = new PasteBox(settings, "refining.pile", "What you have", "", text -> { });
        SharedClipboard clipboard = new SharedClipboard(0);
        clipboard.setContents(new StringSelection("Tritanium 10"), null);
        clipboard.busyTimes = 1;

        try (LogLines log = new LogLines(PasteBox.class.getName())) {
            box.paste(clipboard);
            assertEquals(1, log.all().size());
        }
        assertEquals("Pyerite 5", box.text());
        assertTrue(Parts.texts(box).contains("Couldn't read what you copied. Try again."), Parts.texts(box)::toString);
        box.paste(clipboard);
        assertEquals("Tritanium 10", box.text());
    }

    private static final class SharedClipboard extends Clipboard {

        private int busyTimes;

        SharedClipboard(int busyTimes) {
            super("shared with other programs");
            this.busyTimes = busyTimes;
        }

        @Override
        public synchronized void setContents(Transferable contents, ClipboardOwner owner) {
            open();
            super.setContents(contents, owner);
        }

        @Override
        public Object getData(DataFlavor flavor) throws UnsupportedFlavorException, IOException {
            open();
            return super.getData(flavor);
        }

        private void open() {
            if (busyTimes > 0) {
                busyTimes--;
                throw new IllegalStateException("cannot open system clipboard");
            }
        }
    }
}
