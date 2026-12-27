package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.model.MarketPrice;
import com.evefarm.model.PlanetPlanSetup;
import com.evefarm.model.StarMap.Kind;
import com.evefarm.model.StarMap.Place;
import com.evefarm.service.MarketPriceService.Prices;
import com.evefarm.service.PlanetAdvisor.Advice;
import com.evefarm.service.PlanetAdvisor.Buying;
import com.evefarm.service.PlanetAdvisor.Change;
import com.evefarm.service.PlanetAdvisor.OneMoreCharacter;
import com.evefarm.service.PlanetAdvisor.Training;
import com.evefarm.service.PlanetAnalysis.Chosen;
import com.evefarm.service.PlanetAnalysis.Selling;
import com.evefarm.service.PlanetPlanService;
import com.evefarm.ui.base.Mouse;
import com.evefarm.ui.base.Parts;
import com.evefarm.ui.base.Tile;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlanetAdviceListTest {

    private static final int WATER = SavedPlanets.id("Water");

    private final AppContext context = SavedPlanets.open();
    private final List<Change> applied = new ArrayList<>();
    private PlanetAdviceList list;

    @BeforeEach
    void setUp() throws Exception {
        SwingUtilities.invokeAndWait(() -> list = new PlanetAdviceList(applied::add));
    }

    private Chosen chosen(Place place, String product) {
        PlanetPlanSetup setup = PlanetPlanSetup.USUAL.in(place, 0).making(SavedPlanets.id(product), null);
        return context.planetPlanService.analysis(context.planetPlanService.situation(), setup,
                new Selling(Prices.NONE, MarketPrice.TRADED, 0)).orElseThrow().chosen().orElseThrow();
    }

    private void show(Chosen chosen) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            list.show(chosen, SavedPlanets.CHAINS);
            list.setSize(340, 2_000);
            for (int pass = 0; pass < 3; pass++) {
                layOut(list);
            }
        });
    }

    private static void layOut(Container parent) {
        parent.doLayout();
        for (Component child : parent.getComponents()) {
            if (child instanceof Container container) {
                layOut(container);
            }
        }
    }

    @Test
    void eachChangeIsToldInWords() {
        assertEquals("Train Command Center Upgrades III on Novice", PlanetAdviceList.describe(
                new Training("Novice", PlanetPlanService.COMMAND_CENTER_UPGRADES, 3), SavedPlanets.CHAINS));
        assertEquals("Train Interplanetary Consolidation V on Novice", PlanetAdviceList.describe(
                new Training("Novice", PlanetPlanService.INTERPLANETARY_CONSOLIDATION, 5), SavedPlanets.CHAINS));
        assertEquals("Add one more character",
                PlanetAdviceList.describe(new OneMoreCharacter(), SavedPlanets.CHAINS));
        assertEquals("Buy Water instead of making it",
                PlanetAdviceList.describe(new Buying(WATER), SavedPlanets.CHAINS));
    }

    @Test
    void whatCanBeDoneRightAwayIsDoneWithAClick() throws Exception {
        Chosen coolant = chosen(SavedPlanets.OKAKUOLA, "Coolant");
        show(new Chosen(coolant.option(), List.of(new Advice(new OneMoreCharacter(), 0.5, 1_234_567.0),
                new Advice(new Training("Novice", PlanetPlanService.COMMAND_CENTER_UPGRADES, 3), 0.1, null)),
                List.of()));

        List<Tile> tiles = Parts.all(list, Tile.class);
        assertEquals(2, tiles.size());
        assertTrue(Parts.texts(list).contains("<html>+50.0%  ·  1,234,567 ISK more a day</html>"),
                () -> Parts.texts(list).toString());
        SwingUtilities.invokeAndWait(() -> tiles.forEach(tile -> Mouse.click(tile, Mouse.at(5, 5), 1)));
        assertEquals(List.of(new OneMoreCharacter()), applied, "a skill can't be trained from here");
    }

    @Test
    void whatIsMissingIsShownWithTheNearestPlanetThatHasIt() throws Exception {
        Place perimeter = new Place(Kind.SYSTEM, SavedPlanets.PERIMETER, "Perimeter", "");
        show(chosen(perimeter, "Robotics"));

        List<String> texts = Parts.texts(list);
        assertTrue(texts.contains("<html>Heavy Metals isn't here</html>"), texts::toString);
        assertTrue(texts.stream().anyMatch(text -> text.startsWith("<html>The nearest is Maurasi ")),
                texts::toString);
    }

    @Test
    void whenNothingHelpsItSaysSo() throws Exception {
        show(new Chosen(chosen(SavedPlanets.OKAKUOLA, "Coolant").option(), List.of(), List.of()));

        assertEquals(List.of("Nothing would bring noticeably more."), Parts.texts(list));
    }
}
