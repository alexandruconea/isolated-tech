package com.evefarm.ui.column;

import com.evefarm.util.Text;

public record Count(long value) implements Comparable<Count>, Numeric {

    @Override
    public int compareTo(Count other) {
        return Long.compare(value, other.value);
    }

    @Override
    public String toString() {
        return Text.count(value);
    }
}
