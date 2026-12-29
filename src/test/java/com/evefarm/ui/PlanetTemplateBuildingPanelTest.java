package com.evefarm.ui;

import com.evefarm.model.PlanetBuilding;
import com.evefarm.model.PlanetTemplate;
import com.evefarm.model.PlanetType;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.PlanetTemplateEdit;
import com.evefarm.ui.base.Parts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.Icon;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JSpinner;
import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.IntStream;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PlanetTemplateBuildingPanelTest {

    private static final int COOLANT = SavedPlanets.id("Coolant");
    private static final int WATER = SavedPlanets.id("Water");
    private static final int RAW_WATER = SavedPlanets.id("Aqueous Liquids");

    private final List<String> heard = new ArrayList<>();
    private final PlanetTemplateEdit edit = new PlanetTemplateEdit(SavedPlanets.CHAINS);
    private PlanetTemplateBuildingPanel panel;

    @BeforeEach
    void setUp() {
        ItemIconService icons = mock(ItemIconService.class);
        when(icons.liveImage(any(), anyInt())).thenReturn(mock(Icon.class));
        panel = inTheWindow(() -> new PlanetTemplateBuildingPanel(icons, SavedPlanets.CHAINS, edit,
                new PlanetTemplateBuildingPanel.Listener() {
                    @Override
                    public void makes(Set<Integer> buildings, Integer product) {
                        heard.add(buildings + " makes " + SavedPlanets.CHAINS.name(product));
                    }

                    @Override
                    public void heads(Set<Integer> extractors, int heads) {
                        heard.add(extractors + " with " + heads + " heads");
                    }

                    @Override
                    public void uses(Set<Integer> workers, int item, boolean takes, int store) {
                        heard.add(workers + (takes ? " takes " : " sends ") + SavedPlanets.CHAINS.name(item) + " "
                                + store);
                    }

                    @Override
                    public void removed(Set<Integer> buildings) {
                        heard.add("removed " + buildings);
                    }
                }));
    }

    // 0 launchpad, 1 factory of Coolant, 2 another launchpad
    private PlanetTemplate coolant() {
        PlanetTemplate one = edit.add(edit.empty("Mine", 5, PlanetType.BARREN), PlanetBuilding.ADVANCED_FACTORY,
                PlanetType.BARREN, null);
        return edit.add(edit.make(one, Set.of(1), COOLANT), PlanetBuilding.LAUNCHPAD, PlanetType.BARREN, null);
    }

    private void show(PlanetTemplate template, Integer... chosen) {
        runInTheWindow(() -> panel.show(edit.work(template), PlanetType.BARREN, Set.of(chosen)));
    }

    private static boolean isSeen(Component part, Container in) {
        return part == in || part.isVisible() && isSeen(part.getParent(), in);
    }

    private List<String> texts() {
        return inTheWindow(() -> Parts.all(panel, JLabel.class).stream().filter(label -> isSeen(label, panel))
                .map(JLabel::getText).filter(Objects::nonNull).filter(text -> !text.isBlank()).toList());
    }

    private List<JComboBox<?>> combos() {
        return inTheWindow(() -> Parts.all(panel, JComboBox.class).stream().filter(combo -> isSeen(combo, panel))
                .<JComboBox<?>>map(combo -> combo).toList());
    }

    private List<String> chosen() {
        return combos().stream().map(combo -> String.valueOf(combo.getSelectedItem())).toList();
    }

    private static List<String> items(JComboBox<?> combo) {
        return IntStream.range(0, combo.getItemCount()).mapToObj(i -> combo.getItemAt(i).toString()).toList();
    }

    private void pick(int combo, String name) {
        JComboBox<?> box = combos().get(combo);
        runInTheWindow(() -> box.setSelectedIndex(items(box).indexOf(name)));
    }

    @Test
    void withNothingChosenItSaysHow() {
        show(coolant());

        assertTrue(texts().getFirst().contains("Click a building to choose what it does."), () -> texts().toString());
        assertEquals(List.of(), combos());
    }

    @Test
    void aFactorySaysWhatItMakesAndWithWhichStores() {
        show(coolant(), 1);

        assertEquals(List.of("Advanced Industry Facility", "500 CPU, 700 power", "Makes", "Takes Electrolytes from",
                "Takes Water from", "Sends Coolant to"), texts());
        assertEquals(List.of("Coolant", "Launchpad 1", "Launchpad 1", "Launchpad 1"), chosen());
        assertEquals(List.of("Launchpad 1", "Launchpad 2"), items(combos().get(1)).stream().sorted().toList());
        assertEquals(List.of(), heard, "only what the player changes counts");

        pick(2, "Launchpad 2");
        pick(3, "Launchpad 2");
        pick(0, "Rocket Fuel");
        assertEquals(List.of("[1] takes Water 2", "[1] sends Coolant 2", "[1] makes Rocket Fuel"), heard);
        Parts.press(panel, "Remove");
        assertEquals("removed [1]", heard.getLast());
    }

    @Test
    void whatIsNotChosenYetIsAskedFor() {
        PlanetTemplate idle = edit.make(coolant(), Set.of(1), null);
        show(idle, 1);
        assertEquals(List.of("Choose what"), chosen());

        pick(0, "Choose what");
        assertEquals(List.of(), heard);
        pick(0, "Coolant");
        assertEquals(List.of("[1] makes Coolant"), heard);
    }

    @Test
    void anExtractorHasHeads() {
        PlanetTemplate template = edit.add(coolant(), PlanetBuilding.EXTRACTOR, PlanetType.BARREN, null);
        PlanetTemplate extracting = edit.make(edit.heads(template, Set.of(3), 7), Set.of(3), RAW_WATER);
        show(extracting, 3);

        assertEquals(List.of("Extractor", "400 CPU, 2,600 power", "Extracts", "Extractor heads",
                "Sends Aqueous Liquids to"), texts());
        assertEquals(PlanetType.BARREN.resources().size(), combos().getFirst().getItemCount());
        JSpinner heads = Parts.all(panel, JSpinner.class).getFirst();
        assertEquals(7, heads.getValue());
        runInTheWindow(() -> heads.setValue(9));
        assertEquals(List.of("[3] with 9 heads"), heard);

        runInTheWindow(() -> panel.show(edit.work(extracting), PlanetType.PLASMA, Set.of(3)));
        assertEquals("Aqueous Liquids", chosen().getFirst(), "it is shown even where there is none");
        assertEquals(PlanetType.PLASMA.resources().size() + 1, combos().getFirst().getItemCount());
    }

    @Test
    void aStoreSaysWhatGoesInAndOut() {
        show(coolant(), 0);
        assertEquals(List.of("Launchpad 1", "holds 10,000 m³", "Gets Coolant from 1 building",
                "Sends Electrolytes to 1 building", "Sends Water to 1 building"), texts());
        assertEquals(List.of(), combos());

        show(coolant(), 2);
        assertEquals("No building uses it yet", texts().getLast());
    }

    @Test
    void severalOfAKindAreChangedTogether() {
        PlanetTemplate three = edit.add(coolant(), PlanetBuilding.ADVANCED_FACTORY, PlanetType.BARREN, null);
        show(edit.use(three, Set.of(3), WATER, true, 0), 1, 3);
        assertEquals("2 Advanced Industry Facilities", texts().getFirst());
        assertEquals("500 CPU, 700 power each", texts().get(1));
        assertEquals(List.of("Coolant", "Several", "Launchpad 1", "Several"), chosen(),
                "the new one takes and sends everything through the launchpad that had nothing to do");

        show(edit.make(three, Set.of(3), SavedPlanets.id("Rocket Fuel")), 1, 3);
        assertEquals(List.of("Different ones"), chosen());

        show(three, 0, 1);
        assertEquals(List.of("2 buildings", "of different kinds"), texts());
        assertEquals(List.of(), combos());
    }

    @Test
    void aBuildingThatIsNotKnownCanOnlyBeRemoved() {
        PlanetTemplate template = coolant();
        List<PlanetTemplate.Building> buildings = new ArrayList<>(template.buildings());
        buildings.add(new PlanetTemplate.Building(34, 1.6, 1.7, 0, null));
        show(new PlanetTemplate("", 5, buildings, template.links(), template.routes()), 3);

        assertEquals("not known to Isolated Tech", texts().getLast());
        assertEquals(List.of(), combos());
    }

    @Test
    void whatDoesNotGoThroughAStoreIsShownToo() {
        PlanetTemplate template = edit.add(coolant(), PlanetBuilding.BASIC_FACTORY, PlanetType.BARREN, null);
        PlanetTemplate water = edit.make(template, Set.of(3), WATER);
        List<PlanetTemplate.Route> routes = new ArrayList<>(water.routes().stream()
                .filter(route -> route.typeId() != WATER).toList());
        routes.add(new PlanetTemplate.Route(List.of(3, 1), WATER, 20));
        PlanetTemplate straight = new PlanetTemplate("", 5, water.buildings(), water.links(), routes);

        show(straight, 1);
        assertEquals("Barren Basic Industry Facility, directly", chosen().get(2));
        show(new PlanetTemplate("", 5, water.buildings(), water.links(), List.of()), 1);
        assertEquals("Nowhere", chosen().get(2));
    }
}
