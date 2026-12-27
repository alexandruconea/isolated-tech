package com.evefarm.ui.base;

import javax.swing.JOptionPane;
import java.awt.Component;
import java.awt.Toolkit;
import java.awt.datatransfer.Clipboard;
import java.awt.datatransfer.StringSelection;
import java.time.Duration;
import java.util.concurrent.locks.LockSupport;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class ClipboardText {

    private static final Logger LOG = Logger.getLogger(ClipboardText.class.getName());
    private static final int ATTEMPTS = 5;
    private static final Duration PAUSE = Duration.ofMillis(40);

    public static boolean copy(Component near, String text) {
        boolean copied = copy(Toolkit.getDefaultToolkit().getSystemClipboard(), text);
        if (!copied) {
            JOptionPane.showMessageDialog(near, "Nothing was copied, because another program is using the clipboard."
                    + "\nTry again in a moment.", "Copy", JOptionPane.WARNING_MESSAGE);
        }
        return copied;
    }

    static boolean copy(Clipboard clipboard, String text) {
        for (int attempt = 1; ; attempt++) {
            try {
                clipboard.setContents(new StringSelection(text), null);
                return true;
            } catch (IllegalStateException e) {
                if (attempt == ATTEMPTS) {
                    LOG.log(Level.WARNING, "Couldn't copy to the clipboard", e);
                    return false;
                }
                LockSupport.parkNanos(PAUSE.toNanos());
            }
        }
    }

    private ClipboardText() {
    }
}
