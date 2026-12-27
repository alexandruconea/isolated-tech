package com.evefarm.ui;

import com.evefarm.model.PlanRow;
import com.evefarm.model.SkillPlanEntry;
import com.evefarm.service.InjectorCalculator;
import com.evefarm.service.PriceService;
import com.evefarm.ui.base.BackgroundLoader;
import com.evefarm.ui.base.Parts;
import org.junit.jupiter.api.Test;

import javax.swing.JPanel;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SkillPlanTotalsTest {

    private static final int GUNNERY = 3300;
    private static final PlanRow ROW = new PlanRow(1, new SkillPlanEntry(GUNNERY, 1, true, null), "Gunnery", "Gunnery",
            1, "Perception", "Willpower", 250, 250, 0, Duration.ofMinutes(10), Instant.EPOCH, Instant.EPOCH);

    @Test
    void costsThatComeLateAreNotShownUnderAnEmptyPlan() throws Exception {
        CountDownLatch pricesAreRead = new CountDownLatch(1);
        PriceService prices = mock(PriceService.class);
        when(prices.getUnitPrice(anyInt())).thenAnswer(call -> {
            pricesAreRead.await();
            return OptionalDouble.of(1_000_000);
        });
        SkillPlanTotals totals = new SkillPlanTotals(prices);
        JPanel lines = inTheWindow(() -> {
            JPanel made = totals.lines();
            totals.show(List.of(ROW), Set.of(GUNNERY), null);
            assertEquals("Skill books to buy: 1 (pricing...)", Parts.texts(made).get(1));
            totals.show(List.of(), Set.of(), null);
            return made;
        });

        pricesAreRead.countDown();
        verify(prices, timeout(5_000)).getUnitPrice(InjectorCalculator.SMALL_SKILL_INJECTOR);
        CountDownLatch everythingBeforeIsShown = new CountDownLatch(1);
        BackgroundLoader.load(() -> 1, one -> everythingBeforeIsShown.countDown(), "nothing", failure -> {
        });
        assertTrue(everythingBeforeIsShown.await(5, TimeUnit.SECONDS), "no window waits for an answer");

        assertEquals(List.of(" ", " ", " "), inTheWindow(() -> Parts.texts(lines)));
    }
}
