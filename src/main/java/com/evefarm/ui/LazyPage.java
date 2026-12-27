package com.evefarm.ui;

import java.awt.BorderLayout;
import java.util.function.Consumer;
import java.util.function.Supplier;

final class LazyPage<T extends TabPanel> extends TabPanel {

    private final Supplier<T> maker;
    private T page;

    LazyPage(Supplier<T> maker) {
        super(new BorderLayout());
        this.maker = maker;
    }

    T page() {
        if (page == null) {
            page = maker.get();
            add(page);
            revalidate();
        }
        return page;
    }

    void ifMade(Consumer<T> action) {
        if (page != null) {
            action.accept(page);
        }
    }

    void ifShowing(Consumer<T> action) {
        if (page != null && page.isShowing()) {
            action.accept(page);
        }
    }

    @Override
    void onShown() {
        if (page == null) {
            page().onFirstShown();
        } else {
            page.onShown();
        }
    }

    @Override
    void refreshCharacterFilter() {
        ifMade(TabPanel::refreshCharacterFilter);
    }

    @Override
    void onDataUpdated(boolean selected) {
        ifMade(made -> made.onDataUpdated(selected));
    }
}
