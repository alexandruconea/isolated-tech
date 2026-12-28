package com.evefarm.ui;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class LazyPageTest {

    private final List<String> happened = new ArrayList<>();
    private final LazyPage<Page> lazy = new LazyPage<>(Page::new);

    private final class Page extends TabPanel {

        private boolean seen;

        Page() {
            happened.add("made");
        }

        @Override
        void onFirstShown() {
            happened.add("shown for the first time");
        }

        @Override
        void onShown() {
            happened.add("shown");
        }

        @Override
        void refreshCharacterFilter() {
            happened.add("characters changed");
        }

        @Override
        void onDataUpdated(boolean selected) {
            happened.add(selected ? "new data in sight" : "new data");
        }

        @Override
        public boolean isShowing() {
            return seen;
        }
    }

    @Test
    void aPageIsMadeOnceWhenItIsOpened() {
        assertEquals(List.of(), happened);
        assertEquals(0, lazy.getComponentCount());

        lazy.onShown();
        lazy.onShown();

        assertEquals(List.of("made", "shown for the first time", "shown"), happened);
        assertSame(lazy.page(), lazy.getComponent(0));
    }

    @Test
    void whatHappensBeforeThatDoesNotMakeIt() {
        lazy.refreshCharacterFilter();
        lazy.onDataUpdated(false);
        lazy.ifMade(TabPanel::onShown);
        lazy.ifShowing(TabPanel::onShown);
        assertEquals(List.of(), happened);

        lazy.onShown();
        happened.clear();
        lazy.refreshCharacterFilter();
        lazy.onDataUpdated(true);
        lazy.onDataUpdated(false);
        assertEquals(List.of("characters changed", "new data in sight", "new data"), happened);
    }

    @Test
    void aPageMadeForAnotherOneIsBroughtUpToDateWhenItIsOpened() {
        Page made = lazy.page();
        assertEquals(List.of("made"), happened);

        lazy.onShown();

        assertEquals(List.of("made", "shown"), happened);
        assertSame(made, lazy.page());
    }

    @Test
    void newsReachesOnlyAPageInSight() {
        Page made = lazy.page();
        happened.clear();
        lazy.ifShowing(TabPanel::onShown);
        assertEquals(List.of(), happened);

        made.seen = true;
        lazy.ifShowing(TabPanel::onShown);
        assertEquals(List.of("shown"), happened);
    }
}
