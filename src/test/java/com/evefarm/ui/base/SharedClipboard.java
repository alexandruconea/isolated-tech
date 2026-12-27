package com.evefarm.ui.base;

import java.awt.datatransfer.Clipboard;
import java.awt.datatransfer.ClipboardOwner;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.io.IOException;

public final class SharedClipboard extends Clipboard {

    private int busyTimes;

    public SharedClipboard(int busyTimes) {
        super("shared with other programs");
        this.busyTimes = busyTimes;
    }

    public void busy(int times) {
        busyTimes = times;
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
