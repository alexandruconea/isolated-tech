package com.evefarm.ui;

import com.evefarm.model.Shortcuts;
import com.evefarm.model.StarMap;
import com.evefarm.model.Wormhole;
import com.evefarm.service.StarMapLiveService;
import com.evefarm.service.StarMapLiveService.Live;
import com.evefarm.service.StarMapService;
import com.evefarm.service.StarMapService.MyData;
import com.evefarm.service.WormholeService;
import com.evefarm.ui.base.BackgroundLoader;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

final class StarMapData {

    interface Listener {

        void mapOpened(StarMap before);

        void liveRead();

        void wormholesRead(boolean changed);

        void mineRead();
    }

    static final int SUGGESTIONS = 12;
    private static final StarMap NOTHING = new StarMap(List.of(), List.of(), List.of());

    private final StarMapService mapService;
    private final StarMapLiveService liveService;
    private final WormholeService wormholeService;
    private final Consumer<String> message;
    private final Listener listener;
    private final AtomicInteger liveGeneration = new AtomicInteger();
    private final AtomicInteger wormholesGeneration = new AtomicInteger();
    private final AtomicInteger mineGeneration = new AtomicInteger();
    private StarMap map = NOTHING;
    private Live live = Live.NONE;
    private WormholeService.Found wormholes = WormholeService.Found.NOTHING;
    private Shortcuts shortcuts = Shortcuts.NONE;
    private MyData mine = MyData.NONE;
    private boolean opening;

    StarMapData(StarMapService mapService, StarMapLiveService liveService, WormholeService wormholeService,
                Consumer<String> message, Listener listener) {
        this.mapService = mapService;
        this.liveService = liveService;
        this.wormholeService = wormholeService;
        this.message = message;
        this.listener = listener;
    }

    StarMap map() {
        return map;
    }

    List<StarMap.Place> suggestSystems(String text) {
        return map.suggestSystems(text, SUGGESTIONS);
    }

    Live live() {
        return live;
    }

    List<Wormhole> wormholes() {
        return wormholes.open();
    }

    boolean wormholesFailed() {
        return wormholes.failed();
    }

    Shortcuts shortcuts() {
        return shortcuts;
    }

    MyData mine() {
        return mine;
    }

    void openMap() {
        if (opening) {
            return;
        }
        opening = true;
        message.accept("Opening the map...");
        BackgroundLoader.load(mapService::saved, saved -> {
            if (saved.isEmpty()) {
                message.accept("Downloading the map of New Eden (about 5 MB, once a month)...");
            } else {
                use(saved);
            }
            BackgroundLoader.load(mapService::refreshIfStale, fresh -> {
                opening = false;
                fresh.ifPresent(this::use);
            }, "the star map", failure -> openingFailed());
        }, "the saved star map", failure -> openingFailed());
    }

    private void openingFailed() {
        opening = false;
        if (map.isEmpty()) {
            message.accept("The map couldn't be downloaded. Check your internet connection - trying again in a "
                    + "minute.");
        }
    }

    private void use(StarMap newMap) {
        StarMap before = map;
        map = newMap;
        shortcuts = Shortcuts.of(map, wormholes.open());
        listener.mapOpened(before);
    }

    void readLive() {
        if (liveService.isDue()) {
            BackgroundLoader.load(liveGeneration, liveService::read, read -> {
                live = read;
                listener.liveRead();
            }, "what happens in New Eden");
        }
    }

    void readWormholes(boolean wanted, Runnable next) {
        if (wanted) {
            BackgroundLoader.load(wormholesGeneration, wormholeService::read, found -> {
                use(found);
                next.run();
            }, "the wormholes of Thera and Turnur");
        } else {
            wormholesGeneration.incrementAndGet();
            use(WormholeService.Found.NOTHING);
            next.run();
        }
    }

    private void use(WormholeService.Found found) {
        boolean changed = !found.open().equals(wormholes.open());
        wormholes = found;
        if (changed) {
            shortcuts = Shortcuts.of(map, wormholes.open());
        }
        listener.wormholesRead(changed);
    }

    void readMine() {
        BackgroundLoader.load(mineGeneration, mapService::myData, read -> {
            mine = read;
            listener.mineRead();
        }, "your assets and kills for the map");
    }
}
