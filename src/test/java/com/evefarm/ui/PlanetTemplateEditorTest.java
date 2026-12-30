package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.MarketPlace;
import com.evefarm.model.MarketPrice;
import com.evefarm.model.PlanetBuilding;
import com.evefarm.model.PlanetPlanSetup;
import com.evefarm.model.PlanetTemplate;
import com.evefarm.service.MarketPriceService.Prices;
import com.evefarm.service.MarketPriceService.Traded;
import com.evefarm.service.PlanetAnalysis.Selling;
import com.evefarm.service.PlanetPlan.Colonist;
import com.evefarm.service.PlanetPlanService.Situation;
import com.evefarm.service.PlanetTemplateFitting;
import com.evefarm.service.PlanetTemplateFixtures;
import com.evefarm.service.PlanetTemplateFolder.Stored;
import com.evefarm.service.PlanetTemplateOption;
import com.evefarm.service.PlanetTemplateService;
import com.evefarm.ui.base.Answers;
import com.evefarm.ui.base.ClipboardText;
import com.evefarm.ui.base.Parts;
import com.evefarm.ui.scale.ScaledLook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

import javax.swing.Icon;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import java.awt.Dimension;
import java.awt.GraphicsEnvironment;
import java.awt.event.WindowEvent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

class PlanetTemplateEditorTest {

    @TempDir
    private Path eve;
    private final AppContext context = SavedPlanets.open();
    private final List<String> saved = new ArrayList<>();
    private PlanetTemplateEditor.Tools tools;
    private PlanetTemplateEditor editor;

    @BeforeEach
    void setUp() {
        assumeFalse(GraphicsEnvironment.isHeadless());
        when(context.itemIconService.liveImage(any(), anyInt())).thenReturn(mock(Icon.class));
        context.planetTemplateService.folder().choose(eve);
        in(PlanetPlanSetup.USUAL);
    }

    @AfterEach
    void close() {
        if (editor != null) {
            runInTheWindow(editor::dispose);
        }
    }

    private void in(PlanetPlanSetup setup) {
        Situation situation = context.planetPlanService.situation();
        Colonist pilot = PlanetTemplateService.builders(situation).stream()
                .filter(colonist -> "Pilot".equals(colonist.name())).findFirst().orElseThrow();
        PlanetTemplateFitting fitting = context.planetTemplateService.fitting(situation, setup, selling(), pilot);
        tools = new PlanetTemplateEditor.Tools(context.itemIconService, situation.chains(), fitting, pilot, setup,
                context.planetTemplateService.folder());
    }

    private static Selling selling() {
        Map<Integer, Traded> traded = SavedPlanets.CATALOG.items().keySet().stream()
                .collect(Collectors.toMap(typeId -> typeId, typeId -> new Traded(100.0, 1e9, 0.0)));
        return new Selling(new Prices(MarketPlace.JITA, Map.of(), traded, null, false, 0), MarketPrice.TRADED, 0);
    }

    private void open(Supplier<PlanetTemplateEditor> how) {
        editor = inTheWindow(how::get);
    }

    private void start() {
        open(() -> PlanetTemplateEditor.empty(null, tools, (what, file) -> saved.add(what + " " + file)));
    }

    private void edit(PlanetTemplateOption option, PlanetTemplateOption.Spot spot) {
        open(() -> PlanetTemplateEditor.of(null, tools, option, spot, (what, file) -> saved.add(what + " " + file)));
    }

    @Test
    @ExtendWith(ScaledLook.class)
    void theEditorGrowsWithEverythingInIt() {
        assumeTrue(AppScale.choices().contains(150), "the screen has no room for it");
        start();
        assertEquals(new Dimension(1120, 720), inTheWindow(editor::getSize));

        ScaledLook.scale(125);
        assertEquals(new Dimension(1400, 900), inTheWindow(editor::getSize));
        ScaledLook.scale(100);
        assertEquals(new Dimension(1120, 720), inTheWindow(editor::getSize));
    }

    private PlanetTemplateOption water() {
        PlanetTemplate template = PlanetTemplateFixtures.work(PlanetTemplateFixtures.WATER).template();
        return PlanetTemplateService.options(List.of(new Stored("Water for two.json", PlanetTemplateFixtures.WATER,
                template)), tools.fitting()).getFirst();
    }

    private void press(String button) {
        Parts.press(editor, button);
    }

    private List<String> texts() {
        return inTheWindow(() -> Parts.texts(editor));
    }

    private void says(String text) {
        assertTrue(texts().stream().anyMatch(shown -> shown.contains(text)), () -> text + " in " + texts());
    }

    private String figure(String label) {
        return inTheWindow(() -> {
            List<String> all = Parts.all(Parts.all(editor, Figures.class).getFirst(), JLabel.class).stream()
                    .map(JLabel::getText).toList();
            return all.get(all.indexOf(label) + 1);
        });
    }

    private int buildings() {
        return inTheWindow(() -> {
            PlanetTemplateCanvas canvas = Parts.all(editor, PlanetTemplateCanvas.class).getFirst();
            canvas.getActionMap().get("ctrl A").actionPerformed(null);
            int count = canvas.chosen().size();
            canvas.getActionMap().get("forget").actionPerformed(null);
            return count;
        });
    }

    private JComboBox<?> combo(String toolTip) {
        return inTheWindow(() -> Parts.all(editor, JComboBox.class).stream()
                .filter(box -> String.valueOf(box.getToolTipText()).startsWith(toolTip)).findFirst().orElseThrow());
    }

    private void pick(String toolTip, String name) {
        JComboBox<?> combo = combo(toolTip);
        runInTheWindow(() -> combo.setSelectedIndex(IntStream.range(0, combo.getItemCount())
                .filter(i -> combo.getItemAt(i).toString().contains(name)).findFirst().orElseThrow()));
    }

    private String copied() {
        String[] copied = new String[1];
        runInTheWindow(() -> {
            try (MockedStatic<ClipboardText> clipboard = mockStatic(ClipboardText.class)) {
                clipboard.when(() -> ClipboardText.copy(any(), any())).thenAnswer(call -> {
                    copied[0] = call.getArgument(1);
                    return true;
                });
                Parts.button(editor, "Copy for EVE").doClick();
            }
        });
        return copied[0];
    }

    @Test
    void aColonyIsBuiltFromNothing() {
        start();
        assertEquals("New Template", editor.getTitle());
        assertEquals("Barren, any up to 10,000 km", String.valueOf(combo("The planet").getSelectedItem()));
        says("Add extractors and factories from the left.");
        says("Built by Pilot, level V");
        assertFalse(Parts.button(editor, "Undo").isEnabled());

        press("Storage");
        press("Extractor");
        says("1 extractor has nothing to extract");
        pick("Extracts", "Aqueous Liquids");
        press("Basic Industry");
        assertEquals("960", figure("Water a day"));
        says("In EVE, place the extractor heads yourself");
        assertEquals("-", figure("ISK a day"));

        String json = copied();
        assertTrue(json.contains("\"Cmt\":\"New Colony\"") && json.contains("\"CmdCtrLv\":5"), json);
        PlanetTemplate read = context.planetTemplateService.folder().read(json).orElseThrow().template();
        assertEquals(4, read.buildings().size());
        assertEquals(3, read.routes().size());
        says("Copied. In EVE, choose Load from clipboard.");
        press("Close");
        assertFalse(editor.isDisplayable(), "what was copied is kept");
    }

    @Test
    void undoAndRedoGoThroughTheChanges() {
        start();
        press("Storage");
        press("Launchpad");
        assertEquals(3, buildings());

        press("Undo");
        assertEquals(2, buildings());
        key("ctrl Z");
        assertEquals(1, buildings());
        assertFalse(Parts.button(editor, "Undo").isEnabled());
        key("ctrl shift Z");
        press("Redo");
        assertEquals(3, buildings());
        assertFalse(Parts.button(editor, "Redo").isEnabled());
    }

    private void key(String key) {
        runInTheWindow(() -> editor.getRootPane().getActionMap().get(editor.getRootPane()
                .getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).get(KeyStroke.getKeyStroke(key)))
                .actionPerformed(null));
    }

    @Test
    void thePlanetDecidesWhatItBrings() {
        in(PlanetPlanSetup.USUAL.in(SavedPlanets.KIMOTORO, 0));
        PlanetTemplateOption option = water();
        PlanetTemplateOption.Spot spot = option.best().orElseThrow();
        edit(option, spot);

        assertEquals("Edit Template", editor.getTitle());
        assertEquals(spot.name() + ", " + spot.planet().type(),
                String.valueOf(combo("The planet").getSelectedItem()));
        assertEquals(Figures.isk(spot.money().profit()), figure("ISK a day"));
        assertEquals(PlanetTemplateText.load(spot.cpu(), 25_415), figure("CPU"));

        pick("The planet", ", Lava");
        says("Lava planets have no Aqueous Liquids");
        assertEquals("-", figure("Water a day"));
        assertFalse(Parts.button(editor, "High-Tech Plant").isEnabled());
        press("Undo");
        assertEquals(Figures.isk(spot.money().profit()), figure("ISK a day"));
    }

    @Test
    void whatIsTooMuchIsTold() {
        start();
        press("High-Tech Plant");
        pick("The planet", "Gas, any");
        says("High-Tech Production Plants can only be built on Barren and Temperate planets");
        for (int i = 0; i < 6; i++) {
            press("Launchpad");
        }
        says("Too much CPU for a command center of level V: ");
        says("No building uses Launchpad 1, Launchpad 2, ");
        press("Undo");
        press("Extractor");
        press("Extractor");
        assertTrue(texts().stream().noneMatch(text -> text.contains("Too much")), "they get the heads that fit");
        press("Extractor");
        says("Too much power for a command center of level V: ");
    }

    @Test
    void aFileIsNotReplacedWithoutAsking() throws Exception {
        Files.writeString(eve.resolve("Water for two.json"), PlanetTemplateFixtures.WATER);
        edit(water(), null);
        press("Launchpad");
        try (Answers answers = new Answers().then(-1, 1)) {
            press("Save in EVE's Folder");
            Parts.until(() -> answers.said().size() == 1, answers::said);
            assertTrue(answers.said().getFirst().startsWith("A different template with this name is already there"));
            assertTrue(editor.isDisplayable());
            press("Save in EVE's Folder");
            Parts.until(() -> !saved.isEmpty(), answers::said);
        }

        assertEquals(List.of("Added 1 template. Water for two (2).json"), saved);
        assertFalse(editor.isDisplayable());
        assertEquals(PlanetTemplateFixtures.WATER, Files.readString(eve.resolve("Water for two.json")));
        PlanetTemplate added = context.planetTemplateService.folder().read(Files.readString(
                eve.resolve("Water for two (2).json"))).orElseThrow().template();
        assertEquals(7, added.buildings().size());
        assertEquals("Water for two", added.comment());
    }

    @Test
    void withoutANameItIsNotSaved() {
        start();
        JTextField name = inTheWindow(() -> Parts.all(editor, JTextField.class).getFirst());
        runInTheWindow(() -> name.setText("  "));
        press("Save in EVE's Folder");
        assertEquals("error", name.getClientProperty("JComponent.outline"));
        assertTrue(eve.toFile().list().length == 0);
    }

    @Test
    void changesAreNotLostWithoutAsking() {
        start();
        press("Storage");
        try (Answers answers = new Answers().then(1, -1, 0)) {
            press("Close");
            assertTrue(editor.isDisplayable(), "it was asked to keep editing");
            runInTheWindow(() -> editor.dispatchEvent(new WindowEvent(editor, WindowEvent.WINDOW_CLOSING)));
            assertTrue(editor.isDisplayable());
            press("Close");
            assertFalse(editor.isDisplayable());
            assertEquals(3, answers.said().size());
            assertEquals("What you changed isn't saved.", answers.said().getFirst());
        }

        start();
        press("Storage");
        press("Undo");
        press("Close");
        assertFalse(editor.isDisplayable(), "nothing is changed any more");
    }

    @Test
    void oneOfIsolatedTechStartsWithoutTheHeadsInItsName() {
        PlanetTemplateOption own = PlanetTemplateService.options(List.of(), tools.fitting()).stream()
                .filter(option -> "Water".equals(option.name())).findFirst().orElseThrow();
        assertTrue(own.nameOn(null).contains(" heads"));
        edit(own, null);

        assertEquals("Water - Level V", inTheWindow(() -> Parts.all(editor, JTextField.class).getFirst().getText()));
        assertEquals(own.work().counts().values().stream().mapToInt(Integer::intValue).sum(), buildings());
        assertTrue(own.work().counts().containsKey(PlanetBuilding.EXTRACTOR));
        assertEquals("", context.settingsDao.getOrDefault(SettingsDao.PLANET_TEMPLATE_BUILDER, ""));
    }
}
