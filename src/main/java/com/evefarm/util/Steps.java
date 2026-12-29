package com.evefarm.util;

import java.util.ArrayDeque;
import java.util.Deque;

// what was changed, step by step, to go back and forth
public final class Steps<T> {

    private final Deque<T> before = new ArrayDeque<>();
    private final Deque<T> after = new ArrayDeque<>();
    private T now;

    public Steps(T first) {
        now = first;
    }

    public T now() {
        return now;
    }

    public boolean go(T next) {
        if (next.equals(now)) {
            return false;
        }
        before.push(now);
        after.clear();
        now = next;
        return true;
    }

    public boolean canUndo() {
        return !before.isEmpty();
    }

    public boolean canRedo() {
        return !after.isEmpty();
    }

    public void undo() {
        step(before, after);
    }

    public void redo() {
        step(after, before);
    }

    private void step(Deque<T> from, Deque<T> to) {
        if (!from.isEmpty()) {
            to.push(now);
            now = from.pop();
        }
    }
}
