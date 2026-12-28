package com.evefarm.ui.column;

import java.util.List;

public abstract class CardTableModel<L> extends ColumnTableModel<L> {

    private List<L> lines = List.of();

    public CardTableModel(List<ColumnDef<L>> columns) {
        super(columns);
    }

    protected abstract boolean isHead(L line);

    protected abstract boolean isOpen(L line);

    protected abstract void setOpen(L line, boolean open);

    protected final void setLines(List<L> all) {
        lines = all;
        showOpened();
    }

    protected final List<L> lines() {
        return lines;
    }

    public final boolean isHead(int row) {
        return isHead(rowAt(row));
    }

    public final boolean isOpen(int row) {
        return isOpen(rowAt(row));
    }

    public final void toggle(int row) {
        L line = rowAt(row);
        setOpen(line, !isOpen(line));
        showOpened();
    }

    public final void setAllOpen(boolean open) {
        lines.stream().filter(this::isHead).forEach(line -> setOpen(line, open));
        showOpened();
    }

    private void showOpened() {
        setRows(lines.stream().filter(line -> isHead(line) || isOpen(line)).toList());
    }
}
