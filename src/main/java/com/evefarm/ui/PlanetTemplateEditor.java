package com.evefarm.ui;

import com.evefarm.model.CommandCenter;
import com.evefarm.model.Planet;
import com.evefarm.model.PlanetBuilding;
import com.evefarm.model.PlanetPlanSetup;
import com.evefarm.model.PlanetSystem;
import com.evefarm.model.PlanetTemplate;
import com.evefarm.model.PlanetTemplate.Place;
import com.evefarm.model.PlanetType;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.PlanetChains;
import com.evefarm.service.PlanetPlan.Colonist;
import com.evefarm.service.PlanetTemplateEdit;
import com.evefarm.service.PlanetTemplateFitting;
import com.evefarm.service.PlanetTemplateFolder;
import com.evefarm.service.PlanetTemplateFolder.Stored;
import com.evefarm.service.PlanetTemplateLinks;
import com.evefarm.service.PlanetTemplateOption;
import com.evefarm.service.PlanetTemplateOption.Spot;
import com.evefarm.service.PlanetTemplateWork;
import com.evefarm.ui.CardParts.Column;
import com.evefarm.ui.Figures.Figure;
import com.evefarm.ui.base.ButtonSizing;
import com.evefarm.ui.base.ClipboardText;
import com.evefarm.ui.base.ComboFilter;
import com.evefarm.ui.base.ComboSizing;
import com.evefarm.ui.base.Dialogs;
import com.evefarm.ui.base.Icons;
import com.evefarm.ui.base.Inputs;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.base.WrapFlowLayout;
import com.evefarm.ui.scale.Borders;
import com.evefarm.ui.scale.Layouts;
import com.evefarm.ui.scale.Sizes;
import com.evefarm.util.Steps;
import com.evefarm.util.Text;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import java.awt.BorderLayout;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.stream.IntStream;
import java.util.stream.Stream;

final class PlanetTemplateEditor extends JDialog {

    static final String NEW_NAME = "New Colony";
    private static final String HEADS_IN_THE_NAME = ", \\d+ heads?$";
    private static final int NAME_WIDTH = 270;
    private static final int GROUND_WIDTH = 250;
    private static final int GAP = 8;
    private static final int NOTES_HEIGHT = 68;
    private static final String DISCARD = "Close Without Saving";
    private static final String KEEP_EDITING = "Keep Editing";

    // what every template of the page is measured with
    record Tools(ItemIconService icons, PlanetChains chains, PlanetTemplateFitting fitting, Colonist builder,
                 PlanetPlanSetup setup, PlanetTemplateFolder folder) {
    }

    // without a system it is a planet of the usual size
    private record Ground(PlanetSystem system, Planet planet) {

        @Override
        public String toString() {
            return system == null ? planet.type() + ", any up to " + PlanetText.units(planet.radiusKm()) + " km"
                    : system.nameOf(planet) + ", " + planet.type();
        }
    }

    private record State(PlanetTemplate template, Ground ground) {
    }

    private final transient Tools tools;
    private final transient BiConsumer<String, String> onSaved;
    private final transient PlanetTemplateEdit edit;
    private final transient Steps<State> steps;
    private final JTextField nameField = new JTextField();
    private final JComboBox<Ground> groundCombo = new JComboBox<>();
    private final JButton undoButton = new JButton("Undo", Icons.UNDO);
    private final JButton redoButton = new JButton("Redo", Icons.REDO);
    private final Figures figures = new Figures();
    private final JPanel notes = new FillViewportPanel(new BorderLayout());
    private final JLabel status = new ClippedLabel();
    private final PlanetTemplateCanvas canvas;
    private final PlanetTemplatePalette palette;
    private final PlanetTemplateBuildingPanel buildingPanel;
    private transient PlanetTemplateWork work;
    private transient PlanetTemplateLinks links;
    private transient State kept;
    private String keptName;
    private boolean filling;

    static PlanetTemplateEditor empty(Window owner, Tools tools, BiConsumer<String, String> onSaved) {
        return new PlanetTemplateEditor(owner, "New Template", tools, NEW_NAME, null, tools.fitting().systems()
                .stream().flatMap(system -> system.planets().stream().map(planet -> new Ground(system, planet)))
                .findFirst().orElse(new Ground(null, PlanetTemplateEdit.usualPlanet(PlanetType.BARREN))), onSaved);
    }

    static PlanetTemplateEditor of(Window owner, Tools tools, PlanetTemplateOption option, Spot spot,
                                   BiConsumer<String, String> onSaved) {
        PlanetTemplate template = option.workOn(spot).template();
        Ground ground = spot != null ? new Ground(spot.system(), spot.planet())
                : new Ground(null, option.isOwn() ? option.madeFor() : PlanetTemplateEdit.usualPlanet(
                        new PlanetTemplateEdit(tools.chains()).planetOf(template)));
        String name = option.nameOn(spot);
        return new PlanetTemplateEditor(owner, "Edit Template", tools,
                option.isOwn() ? name.replaceFirst(HEADS_IN_THE_NAME, "") : name, template, ground, onSaved);
    }

    private PlanetTemplateEditor(Window owner, String title, Tools tools, String name, PlanetTemplate template,
                                 Ground ground, BiConsumer<String, String> onSaved) {
        super(owner, title, ModalityType.APPLICATION_MODAL);
        this.tools = tools;
        this.onSaved = onSaved;
        edit = new PlanetTemplateEdit(tools.chains());
        PlanetType type = ground.planet().type();
        steps = new Steps<>(new State(template == null ? edit.empty("", level().level(), type)
                : edit.named(edit.on(template, type), "", level().level()), ground));
        kept = steps.now();
        keptName = name;
        nameField.setText(name);
        canvas = new PlanetTemplateCanvas(tools.icons(), tools.chains(), edit, new Changes());
        buildingPanel = new PlanetTemplateBuildingPanel(tools.icons(), tools.chains(), edit, new Changes());
        palette = new PlanetTemplatePalette(tools.icons(), edit, canvas, kind -> add(kind, null));
        figures.setCompact(true);
        status.setForeground(UiColors.muted());

        JPanel top = new JPanel(Layouts.border(0, 2));
        top.add(bar(), BorderLayout.NORTH);
        top.add(figures, BorderLayout.CENTER);
        JScrollPane notesScroll = new JScrollPane(notes, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        notesScroll.setBorder(BorderFactory.createEmptyBorder());
        Sizes.prefer(notesScroll, 200, NOTES_HEIGHT);
        JPanel surface = new JPanel(new BorderLayout());
        surface.setBorder(Borders.frame(UiColors.separator()));
        surface.add(canvas, BorderLayout.CENTER);
        JPanel middle = new JPanel(Layouts.border(GAP, GAP));
        middle.add(palette, BorderLayout.WEST);
        middle.add(surface, BorderLayout.CENTER);
        middle.add(buildingPanel, BorderLayout.EAST);
        middle.add(notesScroll, BorderLayout.SOUTH);
        JPanel content = new JPanel(Layouts.border(0, GAP));
        content.add(top, BorderLayout.NORTH);
        content.add(middle, BorderLayout.CENTER);

        JButton copyButton = new JButton("Copy for EVE", Icons.CLIPBOARD);
        copyButton.setToolTipText("Copy the template. In EVE, open the colony templates on the planet and choose Load "
                + "from clipboard under Import & Export");
        copyButton.addActionListener(e -> copy());
        JButton saveButton = new JButton("Save in EVE's Folder", Icons.SAVE);
        saveButton.setToolTipText("Save it in EVE's template folder, where EVE lists it with your own");
        saveButton.addActionListener(e -> save());
        JButton closeButton = new JButton("Close", Icons.CANCEL);
        closeButton.addActionListener(e -> leave());
        Dialogs.fill(this, content, status, Dialogs.closing(this, copyButton, saveButton, closeButton));
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                leave();
            }

            @Override
            public void windowOpened(WindowEvent e) {
                canvas.requestFocusInWindow();
            }
        });
        refresh(Set.of());
        Sizes.least(this, 820, 500);
        Sizes.prefer(this, 1120, 720);
        pack();
        setLocationRelativeTo(owner);
    }

    private CommandCenter level() {
        return tools.builder().commandCenter();
    }

    private JPanel bar() {
        ComboSizing.fix(nameField, NAME_WIDTH);
        nameField.setToolTipText("The name EVE shows in its list of templates");
        Stream.concat(tools.fitting().systems().stream().flatMap(system -> system.planets().stream()
                        .map(planet -> new Ground(system, planet))),
                Stream.of(PlanetType.values()).map(type -> new Ground(null, PlanetTemplateEdit.usualPlanet(type))))
                .forEach(groundCombo::addItem);
        if (IntStream.range(0, groundCombo.getItemCount()).mapToObj(groundCombo::getItemAt)
                .noneMatch(steps.now().ground()::equals)) {
            groundCombo.insertItemAt(steps.now().ground(), 0);
        }
        ComboSizing.fix(groundCombo, GROUND_WIDTH);
        ComboFilter.install(groundCombo);
        groundCombo.setToolTipText("The planet the sums are made for. A template can be used on every planet of its "
                + "kind");
        groundCombo.addActionListener(e -> {
            if (!filling && groundCombo.getSelectedItem() instanceof Ground ground) {
                go(edit.on(steps.now().template(), ground.planet().type()), ground, canvas.chosen());
            }
        });
        action(undoButton, () -> move(steps::undo), "Undo", "ctrl Z");
        action(redoButton, () -> move(steps::redo), "Redo", "ctrl Y", "ctrl shift Z");
        JPanel parts = new JPanel(new WrapFlowLayout(0, 4));
        parts.add(OreTermsBar.part("Name", nameField));
        parts.add(OreTermsBar.part("For", groundCombo));
        parts.add(WrapFlowLayout.group(UiColors.mutedLabel("Built by " + Text.neverHtml(tools.builder().name())
                + ", level " + PlanetTemplateText.level(level()))));
        JPanel bar = new JPanel(Layouts.border(GAP, 0));
        bar.add(parts, BorderLayout.CENTER);
        JPanel back = new JPanel(new BorderLayout());
        back.add(ButtonSizing.row(6, undoButton, redoButton), BorderLayout.NORTH);
        bar.add(back, BorderLayout.EAST);
        return bar;
    }

    private void action(JButton button, Runnable action, String what, String... keys) {
        button.setToolTipText(what + " (" + keys[0].replace("ctrl ", "Ctrl+") + ")");
        button.addActionListener(e -> action.run());
        for (String key : keys) {
            getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(key), what);
        }
        getRootPane().getActionMap().put(what, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                action.run();
            }
        });
    }

    private final class Changes implements PlanetTemplateCanvas.Listener, PlanetTemplateBuildingPanel.Listener {

        @Override
        public void placed(PlanetBuilding kind, Place wanted) {
            add(kind, wanted);
        }

        @Override
        public void moved(int building, Place wanted) {
            go(edit.move(template(), building, wanted), Set.of(building));
        }

        @Override
        public void removed(Set<Integer> buildings) {
            go(edit.remove(template(), buildings), Set.of());
        }

        @Override
        public void chosen(Set<Integer> buildings) {
            buildingPanel.show(work, type(), buildings);
        }

        @Override
        public void makes(Set<Integer> buildings, Integer product) {
            go(edit.make(template(), buildings, product), buildings);
        }

        @Override
        public void heads(Set<Integer> extractors, int heads) {
            go(edit.heads(template(), extractors, heads), extractors);
        }

        @Override
        public void uses(Set<Integer> workers, int item, boolean takes, int store) {
            go(edit.use(template(), workers, item, takes, store), workers);
        }
    }

    private PlanetTemplate template() {
        return steps.now().template();
    }

    private Planet planet() {
        return steps.now().ground().planet();
    }

    private PlanetType type() {
        return planet().type();
    }

    private void add(PlanetBuilding kind, Place wanted) {
        PlanetTemplate added = edit.add(template(), kind, type(), wanted);
        int last = added.buildings().size() - 1;
        go(kind == PlanetBuilding.EXTRACTOR ? edit.withRoom(added, last, level(), planet().radiusKm()) : added,
                Set.of(last));
        canvas.reveal(last);
    }

    private void go(PlanetTemplate next, Set<Integer> chosen) {
        go(next, steps.now().ground(), chosen);
    }

    private void go(PlanetTemplate next, Ground ground, Set<Integer> chosen) {
        if (steps.go(new State(next, ground))) {
            status.setText(" ");
            refresh(chosen);
        }
    }

    private void move(Runnable step) {
        int before = template().buildings().size();
        step.run();
        refresh(template().buildings().size() == before ? canvas.chosen() : Set.of());
    }

    private void refresh(Set<Integer> chosen) {
        Ground ground = steps.now().ground();
        work = edit.work(template());
        Spot spot = ground.system() == null ? null : tools.fitting().asItIs(work, ground.system(), ground.planet());
        filling = true;
        try {
            groundCombo.setSelectedItem(ground);
        } finally {
            filling = false;
        }
        undoButton.setEnabled(steps.canUndo());
        redoButton.setEnabled(steps.canRedo());
        palette.show(type());
        links = new PlanetTemplateLinks(work, planet().radiusKm(), spot == null ? 0 : spot.perHead());
        canvas.show(work, links, chosen);
        buildingPanel.show(work, type(), chosen);
        PlanetTemplateDetails.Shown shown = new PlanetTemplateDetails.Shown(new PlanetTemplateOption(
                nameField.getText(), new Stored("", "", template()), null, work, work.most(), List.of()),
                tools.chains(), tools.builder(), tools.setup(), true);
        List<Figure> all = new ArrayList<>(loads());
        all.addAll(PlanetTemplateDetails.figures(shown, spot));
        figures.show(all);
        Column lines = new Column();
        notes(shown, spot).forEach(note -> lines.stack(note, 3));
        notes.removeAll();
        notes.add(lines, BorderLayout.NORTH);
        notes.revalidate();
        notes.repaint();
    }

    private List<Figure> loads() {
        int heads = template().heads();
        return List.of(load("CPU", work.cpu(planet().radiusKm(), heads), level().cpu(), links.cpu()),
                load("Power", work.power(planet().radiusKm(), heads), level().power(), links.power()));
    }

    private static Figure load(String what, double used, double most, double byLinks) {
        return new Figure(what, PlanetTemplateText.load(used, most),
                Text.count((long) Math.ceil(used)) + " of " + Text.count(Math.round(most)),
                "The links take " + Text.count((long) Math.ceil(byLinks)) + " of it",
                used > most ? UiColors.warning() : null);
    }

    private List<JLabel> notes(PlanetTemplateDetails.Shown shown, Spot spot) {
        List<JLabel> all = new ArrayList<>();
        PlanetType type = type();
        for (Figure load : loads()) {
            if (load.color() != null) {
                all.add(PlanetTemplateDetails.warning("Too much " + (load.label().equals("CPU") ? "CPU" : "power")
                        + " for a command center of level " + PlanetTemplateText.level(level()) + ": "
                        + load.note()));
            }
        }
        work.heads().keySet().stream().filter(raw -> !type.has(raw)).forEach(raw -> all.add(
                PlanetTemplateDetails.warning(type + " planets have no " + tools.chains().name(raw))));
        if (work.counts().containsKey(PlanetBuilding.HIGH_TECH_FACTORY) && !type.hostsHighTech()) {
            all.add(PlanetTemplateDetails.warning("High-Tech Production Plants can only be built on Barren and "
                    + "Temperate planets"));
        }
        all.addAll(PlanetTemplateDetails.notes(shown, spot));
        PlanetTemplateDetails.sharing(work).ifPresent(all::add);
        List<Integer> unused = IntStream.range(0, template().buildings().size()).filter(i -> work.kind(i) != null
                && work.kind(i).capacity() > 0 && template().routes().stream()
                .noneMatch(route -> route.from() == i || route.to() == i)).boxed().toList();
        if (unused.size() == template().buildings().size()) {
            all.add(PlanetTemplateDetails.note("Add extractors and factories from the left. Isolated Tech makes the "
                    + "links and the routes by itself"));
        } else if (!unused.isEmpty()) {
            all.add(PlanetTemplateDetails.note("No building uses " + Text.listed(unused.stream()
                    .map(store -> PlanetTemplateText.nameOf(work, store, tools.chains())).toList()) + " yet"));
        }
        return all;
    }

    private Stored finished() {
        String name = nameField.getText().strip();
        if (name.isEmpty()) {
            Inputs.reject(nameField, "Give the template a name");
            return null;
        }
        return PlanetTemplateFolder.stored(edit.named(template(), name, level().level()), planet());
    }

    private void copy() {
        Stored finished = finished();
        if (finished != null && ClipboardText.copy(this, finished.json())) {
            keep();
            status.setText("Copied. In EVE, choose Load from clipboard.");
        }
    }

    private void save() {
        Stored finished = finished();
        if (finished != null) {
            new PlanetTemplateImport(this, tools.folder(), onSaved).save(finished, (what, fileName) -> {
                if (fileName == null) {
                    status.setText(what);
                } else {
                    dispose();
                    onSaved.accept(what, fileName);
                }
            });
        }
    }

    private void keep() {
        kept = steps.now();
        keptName = nameField.getText().strip();
    }

    private void leave() {
        boolean isKept = kept.equals(steps.now()) && keptName.equals(nameField.getText().strip());
        if (isKept || JOptionPane.showOptionDialog(this, "What you changed isn't saved.", getTitle(),
                JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null,
                new Object[]{DISCARD, KEEP_EDITING}, KEEP_EDITING) == 0) {
            dispose();
        }
    }
}
