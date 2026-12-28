package com.evefarm.ui;

import com.evefarm.model.MarketPlace;
import com.evefarm.service.MarketPriceService;
import com.evefarm.service.MarketPriceService.Prices;
import com.evefarm.ui.base.BackgroundLoader;
import com.evefarm.util.DateUtil;
import com.evefarm.util.Text;

import javax.swing.SwingUtilities;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

final class PriceLoader<T> {

    private static final Duration MAX_AGE = Duration.ofMinutes(30);
    private static final int STEPS_BETWEEN_NEWS = 10;

    interface Source<T> {

        T nothing();

        T read(MarketPlace place, Duration maxAge);

        Prices prices(T loaded);

        T with(T loaded, Prices prices);
    }

    private final MarketPriceService marketPriceService;
    private final Source<T> source;
    private final String what;
    private final Consumer<T> show;
    private final Consumer<String> say;
    private final AtomicInteger generation = new AtomicInteger();
    private boolean shown;

    PriceLoader(MarketPriceService marketPriceService, Source<T> source, String what, Consumer<T> show,
                Consumer<String> say) {
        this.marketPriceService = marketPriceService;
        this.source = source;
        this.what = what;
        this.show = show;
        this.say = say;
    }

    void load(MarketPlace place, boolean again) {
        int current = generation.incrementAndGet();
        say.accept("Reading the prices of " + place.name() + "...");
        BackgroundLoader.load(current, generation, () -> source.read(place, again ? Duration.ZERO : MAX_AGE), first -> {
            shown = true;
            show.accept(first);
            if (source.prices(first).untraded() == 0) {
                say.accept(status(source.prices(first)));
            } else {
                readTrades(current, first);
            }
        }, "the prices of the " + what, failure -> {
            if (!shown) {
                show.accept(source.nothing());
            }
            say.accept("Couldn't read the " + what + " and their prices - see the log.");
        });
    }

    private void readTrades(int current, T first) {
        BackgroundLoader.load(current, generation, () -> source.with(first,
                marketPriceService.withTrades(source.prices(first), (done, total) -> {
                    if (done % STEPS_BETWEEN_NEWS == 0) {
                        SwingUtilities.invokeLater(() -> {
                            if (current == generation.get()) {
                                say.accept("Reading what was traded in the last days: " + done + " of " + total);
                            }
                        });
                    }
                })), complete -> {
            generation.incrementAndGet();
            show.accept(complete);
            say.accept(status(source.prices(complete)));
        }, "what was traded", failure -> say.accept("Couldn't read what was traded - see the log."));
    }

    static String status(Prices prices) {
        String status = prices.readAt() == null ? "No prices could be read - see the log."
                : prices.outdated() ? "Couldn't read new prices. These are from " + DateUtil.format(prices.readAt()) + "."
                : "Prices of " + prices.place().name() + " from " + DateUtil.format(prices.readAt()) + ".";
        return prices.untraded() == 0 ? status
                : status + " Couldn't read what was traded of " + Text.count(prices.untraded(), "item") + ".";
    }
}
