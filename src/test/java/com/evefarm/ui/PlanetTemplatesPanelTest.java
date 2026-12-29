package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.PlanetPlanSetup;
import com.evefarm.model.PlanetTier;
import com.evefarm.service.PlanetTemplateFolder;
import com.evefarm.service.PlanetTemplateOption;
import com.evefarm.ui.base.Answers;
import com.evefarm.ui.base.ClipboardText;
import com.evefarm.ui.base.Parts;
import com.evefarm.util.Browser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

import javax.swing.AbstractButton;
import javax.swing.Icon;
import javax.swing.JComboBox;
import javax.swing.JMenuItem;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import java.awt.Container;
import java.awt.Point;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static com.evefarm.service.PlanetTemplateFixtures.COOLANT;
import static com.evefarm.service.PlanetTemplateFixtures.WATER;
import static com.evefarm.util.Elsewhere.inTheWindow;
import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PlanetTemplatesPanelTest {

    @TempDir
    private Path eve;
    private AppContext context = SavedPlanets.open();
    private PlanetTemplatesPanel page;

    @BeforeEach
    void setUp() throws IOException {
        Files.writeString(eve.resolve("Coolant.json"), COOLANT);
        Files.writeString(eve.resolve("Water.json"), WATER);
        context.planetTemplateService.folder().choose(eve);
        context.settingsDao.set(SettingsDao.PLANET_TEMPLATE_SHOWN, "SAVED");
    }

    private void in(AppContext newContext) {
        context = newContext;
        when(context.itemIconService.liveImage(any(), anyInt())).thenReturn(mock(Icon.class));
        runInTheWindow(() -> {
            page = new PlanetTemplatesPanel(context);
            page.setSize(1_400, 900);
            page.onFirstShown();
        });
    }

    private void open() {
        in(context);
    }

    private void openIn(PlanetPlanSetup setup) {
        context.planetPlanService.save(setup);
        open();
    }

    private void says(String text) throws Exception {
        Parts.until(() -> Parts.texts(page).stream().anyMatch(shown -> shown.contains(text)),
                () -> Parts.texts(page));
    }

    private JTable templates() {
        return Parts.all(page, JTable.class).getFirst();
    }

    private JTable planets() {
        return Parts.all(page, JTable.class).get(1);
    }

    private void choose(String template) {
        runInTheWindow(() -> {
            int row = Parts.column(templates(), "Template").indexOf(template);
            templates().setRowSelectionInterval(row, row);
        });
    }

    private void builtBy(String name) {
        pick("Who builds", name);
    }

    private void show(String which) {
        pick("Isolated Tech makes a template", which);
    }

    private void pick(String toolTip, String name) {
        runInTheWindow(() -> {
            JComboBox<?> combo = Parts.all(page, JComboBox.class).stream()
                    .filter(box -> String.valueOf(box.getToolTipText()).startsWith(toolTip)).findFirst()
                    .orElseThrow();
            combo.setSelectedIndex(IntStream.range(0, combo.getItemCount())
                    .filter(i -> combo.getItemAt(i).toString().startsWith(name)).findFirst().orElseThrow());
        });
    }

    private List<String> column(JTable table, String header) {
        return inTheWindow(() -> Parts.column(table, header));
    }

    @Test
    void withoutAPlaceTheTemplatesAreShownByName() throws Exception {
        open();
        says("EVE's template folder: " + eve);
        says("2 templates");

        assertEquals(List.of("Coolant", "Water"), column(templates(), "Template"));
        assertEquals(List.of("Coolant", "Water"), column(templates(), "Makes"));
        assertEquals(List.of("240", "1,920"), column(templates(), "Makes per Day"));
        says("2 Advanced Industry Facilities, 1 Launchpad, 2 links");
        says("choose where first");
        says("Any planet will do.");
        assertFalse(Parts.button(page, "Save a Fitted Copy").isEnabled());

        choose("Water");
        says("2 extractors with 18 extractor heads");
        says("In EVE, place the extractor heads yourself");
        says("It needs one of these: ");
    }

    @Test
    void thePlanetsThereSayWhatItBringsOnThem() throws Exception {
        openIn(PlanetPlanSetup.USUAL.in(SavedPlanets.KIMOTORO, 0));
        says("suitable planets");
        builtBy("Pilot");
        Parts.until(() -> planets().getRowCount() > 3
                        && "Yes".equals(planets().getValueAt(0, Parts.columnIndex(planets(), "Fits"))),
                () -> planets().getRowCount());

        assertEquals(1, inTheWindow(() -> planets().getSelectedRowCount()));
        String first = String.valueOf(planets().getValueAt(0, 0));
        says("on " + first);
        runInTheWindow(() -> planets().setRowSelectionInterval(1, 1));
        says("on " + planets().getValueAt(1, 0));

        runInTheWindow(() -> assertEquals(0, templates().getSelectedRow()));
        List<String> before = column(templates(), "Template");
        choose(before.getLast());
        runInTheWindow(page::onShown);
        Parts.until(() -> templates().getSelectedRow() == 1, () -> templates().getSelectedRow());
        assertEquals(before, column(templates(), "Template"));
    }

    // without a screen nothing is laid out by itself, and what is lowered shows only on the next round
    private void sized(int width) {
        runInTheWindow(() -> page.setSize(width, 900));
        IntStream.range(0, 8).forEach(round -> runInTheWindow(() -> layOut(page)));
    }

    private static void layOut(Container container) {
        container.invalidate();
        container.doLayout();
        Stream.of(container.getComponents()).filter(Container.class::isInstance).map(Container.class::cast)
                .forEach(PlanetTemplatesPanelTest::layOut);
    }

    private int top(JTable table) {
        Container box = SwingUtilities.getAncestorOfClass(JScrollPane.class, table);
        return SwingUtilities.convertPoint(box, 0, 0, SwingUtilities.getAncestorOfClass(JSplitPane.class, box)).y;
    }

    @Test
    void bothTablesStartAtTheSameHeight() throws Exception {
        openIn(PlanetPlanSetup.USUAL.in(SavedPlanets.KIMOTORO, 0));
        says("suitable planets");

        List<Integer> tops = new ArrayList<>();
        for (int width : new int[] {1_800, 1_400, 900, 1_800}) {
            sized(width);
            assertEquals(inTheWindow(() -> top(templates())), inTheWindow(() -> top(planets())), width + " wide");
            tops.add(inTheWindow(() -> top(planets())));
        }
        assertTrue(tops.get(2) > tops.get(0), "the buttons go below the name: " + tops);
        assertEquals(tops.get(0), tops.get(3), "and back beside it");

        sized(900);
        runInTheWindow(() -> {
            JScrollPane details = (JScrollPane) SwingUtilities.getAncestorOfClass(JScrollPane.class,
                    SwingUtilities.getAncestorOfClass(JScrollPane.class, planets()));
            details.getViewport().setViewPosition(new Point(0, 60));
        });
        int before = inTheWindow(() -> top(templates()));
        sized(890);
        assertEquals(before, inTheWindow(() -> top(templates())), "scrolling the details moves nothing else");
    }

    @Test
    void forASmallerCommandCenterACopyIsMade() throws Exception {
        openIn(PlanetPlanSetup.USUAL.in(SavedPlanets.OKAKUOLA, 0));
        says("suitable planet");
        choose("Water");
        builtBy("Novice");
        says("Saved for a command center of level V, and Novice has level II");
        says("the extractors bring enough for about");

        String fits = String.valueOf(planets().getValueAt(0, Parts.columnIndex(planets(), "Fits")));
        assertTrue(fits.matches("With \\d+ of 18 heads"), fits);
        Parts.press(page, "Save a Fitted Copy");
        says("Added 1 template.");

        String copy = "Water - Level II, " + fits.split(" ")[1] + " heads";
        Parts.until(() -> Parts.texts(page).contains(copy), () -> Parts.texts(page));
        assertTrue(Files.exists(eve.resolve(copy + ".json")));
        assertEquals(WATER, Files.readString(eve.resolve("Water.json")));
        assertFalse(Parts.button(page, "Save a Fitted Copy").isEnabled(), "it is ready");
        assertEquals(String.valueOf(SavedPlanets.NOVICE),
                context.settingsDao.getOrDefault(SettingsDao.PLANET_TEMPLATE_BUILDER, ""));

        open();
        says("suitable planet");
        assertEquals("Novice, level II", inTheWindow(() -> Parts.all(page, JComboBox.class).stream()
                .map(box -> String.valueOf(box.getSelectedItem())).filter(name -> name.startsWith("Novice"))
                .findFirst().orElse("")));
    }

    @Test
    void whatFitsNowhereCanBeLeftOut() throws Exception {
        String launchpad = "{\"T\": 2544, \"La\": 1, \"Lo\": 1}";
        Files.writeString(eve.resolve("Huge.json"),
                "{\"P\": [" + String.join(",", Collections.nCopies(10, launchpad)) + "]}");
        openIn(PlanetPlanSetup.USUAL.in(SavedPlanets.KIMOTORO, 0));
        says("3 templates");
        assertEquals("Huge", column(templates(), "Template").getLast());
        assertEquals("0", column(templates(), "Fits On").getLast());
        choose("Huge");
        says("no planet chosen");

        Parts.press(page, "Only what fits there");
        says("2 templates");
        assertEquals("true", context.settingsDao.getOrDefault(SettingsDao.PLANET_TEMPLATE_ONLY_FITTING, ""));

        Files.delete(eve.resolve("Coolant.json"));
        Files.delete(eve.resolve("Water.json"));
        runInTheWindow(page::onShown);
        says("None of these templates fits there.");
    }

    @Test
    void aTemplateThatWaitsForAVisitSaysForHowLong() throws Exception {
        openIn(PlanetPlanSetup.USUAL.in(SavedPlanets.KIMOTORO, 0).worked(PlanetTier.P1, 28, 0));
        says("suitable planets");
        choose("Coolant");

        says("Stands still for ");
        says("of 240 at most");
    }

    private String copied() {
        String[] copied = new String[1];
        runInTheWindow(() -> {
            try (MockedStatic<ClipboardText> clipboard = mockStatic(ClipboardText.class)) {
                clipboard.when(() -> ClipboardText.copy(any(), any())).thenAnswer(call -> {
                    copied[0] = call.getArgument(1);
                    return true;
                });
                Parts.button(page, "Copy for EVE").doClick();
            }
        });
        return copied[0];
    }

    @Test
    void aTemplateIsCopiedAsItIs() throws Exception {
        open();
        says("2 templates");

        assertEquals(COOLANT, copied());
        says("Copied Coolant. In EVE, choose Load from clipboard.");
    }

    @Test
    void anImportedTemplateIsShown() throws Exception {
        Path shared = Files.writeString(Files.createTempDirectory(eve, "shared").resolve("Another.json"), WATER);
        open();
        says("2 templates");
        try (Answers answers = new Answers().then(List.of(shared))) {
            Parts.press(page, "Import...");
            says("Added 1 template.");
            says("3 templates");
            Parts.until(() -> "Another".equals(chosen()), this::chosen);
            assertEquals(List.of(), answers.said());
        }
    }

    @Test
    void anotherFolderCanBeChosen() throws Exception {
        Path other = Files.createDirectory(eve.resolve("PlanetaryInteractionTemplates"));
        Files.writeString(other.resolve("settings.json"), "{}");
        open();
        says("2 templates");
        try (Answers ignored = new Answers().then(eve)) {
            Parts.press(page, "Template Folder...");
            says("EVE's template folder: " + other + "  ·  1 other file there isn't a template");
            says("No templates in EVE's folder yet.");
        }
    }

    @Test
    void thePagesWithTemplatesAreOpenedInTheBrowser() throws Exception {
        assertEquals(List.of("https://github.com/MattFalahe/EVE-PI-Templates",
                "https://wiki.eveuniversity.org/PI_Templates"),
                PlanetTemplatesPanel.SOURCES.stream().map(PlanetTemplatesPanel.Source::address).toList());
        open();
        says("2 templates");
        try (Answers answers = new Answers()) {
            runInTheWindow(() -> {
                try (MockedStatic<Browser> browser = mockStatic(Browser.class)) {
                    ((JMenuItem) page.sources().getComponent(1)).doClick();
                    browser.verify(() -> Browser.open("https://wiki.eveuniversity.org/PI_Templates"));
                    browser.when(() -> Browser.open(anyString())).thenThrow(new IOException("none"));
                    ((JMenuItem) page.sources().getComponent(0)).doClick();
                }
            });
            assertEquals(List.of("Couldn't open the browser:\nhttps://github.com/MattFalahe/EVE-PI-Templates"),
                    answers.said());
        }
    }

    @Test
    void thereIsOneForEachProductWithoutAnyFile() throws Exception {
        context.settingsDao.set(SettingsDao.PLANET_TEMPLATE_SHOWN, "ALL");
        open();
        says("70 templates");
        assertEquals(List.of("EVE's folder", "Isolated Tech"), column(templates(), "From").stream().distinct().sorted()
                .toList());

        show("Isolated Tech's");
        says("68 templates");
        builtBy("New character");
        assertEquals("OWN", context.settingsDao.getOrDefault(SettingsDao.PLANET_TEMPLATE_SHOWN, ""));
        choose("Water");
        says("Water - Level V, ");
        says("Made for planets of up to 10,000 km.");
        says("then make the route from each extractor to its storage");

        choose("Coolant");
        says("Coolant - Level V");
        says("Share what you bring between 3 launchpads: each one feeds the factories around it");
        String copy = copied();
        assertTrue(copy.contains("\"Cmt\":\"Coolant - Level V\"") && copy.contains("\"Diam\":20000.0"), copy);
        assertTrue(Parts.button(page, "Save in EVE's Folder").isEnabled());
    }

    @Test
    void itIsMadeAnewForEachPlanetAndBuilder() throws Exception {
        context.settingsDao.set(SettingsDao.PLANET_TEMPLATE_SHOWN, "OWN");
        openIn(PlanetPlanSetup.USUAL.in(SavedPlanets.KIMOTORO, 0));
        says("suitable planets");
        choose("Coolant");
        builtBy("Pilot");
        says("Coolant - Level V");
        Parts.until(() -> Parts.column(planets(), "Fits").stream().distinct().toList().equals(List.of("Yes")),
                () -> Parts.column(planets(), "Fits"));
        String first = copied();
        runInTheWindow(() -> planets().setRowSelectionInterval(1, 1));
        assertNotEquals(first, copied());

        builtBy("Novice");
        says("Coolant - Level II");
        says("command center of level II");
        assertTrue(copied().contains("\"CmdCtrLv\":2"));
    }

    private String chosen() {
        return String.valueOf(templates().getValueAt(Math.max(0, templates().getSelectedRow()), 0));
    }

    @Test
    void aNewTemplateIsChosenEvenWhenAnOlderListIsShownAfterIt() throws Exception {
        open();
        says("2 templates");
        Files.writeString(eve.resolve("Newest.json"), WATER);
        runInTheWindow(() -> {
            AbstractButton onlyFitting = Parts.button(page, "Only what fits there");
            onlyFitting.doClick(0);
            page.imported("Added 1 template.", "Newest.json");
        });
        says("3 templates");
        Parts.until(() -> "Newest".equals(chosen()), this::chosen);

        choose("Coolant");
        pick("Isolated Tech makes a template", "All");
        says("71 templates");
        assertEquals("Coolant", inTheWindow(this::chosen), "it is chosen for them only once");
    }

    @Test
    void aTemplateImportedBeforeAnythingIsReadIsChosenToo() throws Exception {
        in(context);
        runInTheWindow(() -> page.imported("Added 1 template.", "Water.json"));
        says("2 templates");
        Parts.until(() -> "Water".equals(chosen()), this::chosen);
    }

    @Test
    void savedInTheFolderItStaysWhereItWas() throws Exception {
        context.settingsDao.set(SettingsDao.PLANET_TEMPLATE_SHOWN, "OWN");
        open();
        says("68 templates");
        builtBy("New character");
        choose("Coolant");
        says("Coolant - Level V");
        String copy = copied();
        Parts.press(page, "Save in EVE's Folder");
        says("Added 1 template.");
        assertEquals(copy, Files.readString(eve.resolve("Coolant - Level V.json")));
        assertEquals("Coolant", String.valueOf(inTheWindow(() ->
                templates().getValueAt(templates().getSelectedRow(), 0))));

        Path shared = Files.writeString(Files.createTempDirectory(eve, "shared").resolve("Another.json"), WATER);
        try (Answers ignored = new Answers().then(List.of(shared))) {
            Parts.press(page, "Import...");
            says("72 templates");
            Parts.until(() -> "Another".equals(chosen()), this::chosen);
        }
    }

    @Test
    void theEditorIsOpenedForANewOneOrTheChosenOne() throws Exception {
        in(context);
        assertFalse(Parts.button(page, "New Template...").isEnabled(), "nothing is read yet");
        says("2 templates");
        choose("Water");

        runInTheWindow(() -> {
            PlanetTemplateEditor editor = mock(PlanetTemplateEditor.class);
            try (MockedStatic<PlanetTemplateEditor> editors = mockStatic(PlanetTemplateEditor.class)) {
                editors.when(() -> PlanetTemplateEditor.empty(any(), any(), any())).thenReturn(editor);
                editors.when(() -> PlanetTemplateEditor.of(any(), any(), any(), any(), any())).thenAnswer(call -> {
                    assertEquals("Water", ((PlanetTemplateOption) call.getArgument(2)).name());
                    return editor;
                });
                Parts.button(page, "New Template...").doClick();
                Parts.button(page, "Edit...").doClick();
            }
            verify(editor, times(2)).setVisible(true);
        });
    }

    @Test
    void whenNothingCanBeReadItSaysSo() throws Exception {
        in(SavedMarket.open());

        says("couldn't be read from EVE's data");
    }

    @Test
    void withoutTheFolderItSaysWhereToChooseIt() throws Exception {
        PlanetTemplateFolder folder = context.planetTemplateService.folder();
        Path gone = Files.createDirectory(eve.resolve("gone"));
        folder.choose(gone);
        Files.delete(gone);
        open();

        says(folder.find().isEmpty() ? "EVE's template folder wasn't found on this computer."
                : "No templates in EVE's folder yet.");
    }
}
