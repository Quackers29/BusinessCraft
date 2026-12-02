package com.quackers29.businesscraft.ui.util;

import java.util.Objects;

/** Reports when a polled value differs from the previous poll. The first poll only records it. */
public final class ChangeWatcher<T> {
    private T last;
    private boolean seen;

    public boolean changed(T value) {
        boolean changed = seen && !Objects.equals(last, value);
        last = value;
        seen = true;
        return changed;
    }
}
