package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.PlanetPlanSetup;
import com.evefarm.model.StarMap;
import com.evefarm.service.PlanetPlan.Colonist;
import com.evefarm.service.PlanetPlanService;
import com.evefarm.service.PlanetTemplateFitting;
import com.evefarm.service.PlanetTemplateFolder;
import com.evefarm.service.PlanetTemplateFolder.Found;
import com.evefarm.service.PlanetTemplateFolder.Stored;
import com.evefarm.service.PlanetTemplateOption;
import com.evefarm.service.PlanetTemplateOption.Spot;
import com.evefarm.service.PlanetTemplateService;
import com.evefarm.ui.PlanetTemplatesTableModel.Row;
import com.evefarm.ui.base.BackgroundLoader;
import com.evefarm.ui.base.ClipboardText;
import com.evefarm.ui.base.ComboSizing;
import com.evefarm.ui.base.FontAwesome;
import com.evefarm.ui.base.Icons;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.base.WrapFlowLayout;
import com.evefarm.ui.scale.Borders;
import com.evefarm.ui.scale.Layouts;
import com.evefarm.util.Browser;
import com.evefarm.util.Text;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Toolkit;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.IntStream;

final class PlanetTemplatesPanel extends TabPanel {

    private static final Logger LOG = Logger.getLogger(PlanetTemplatesPanel.class.getName());
    private static final int LIST_WIDTH = 620;
    private static final String NO_DATA = "The planets and what is made on them couldn't be read from EVE's data - "
            + "see the log.";
    private static final String NO_FOLDER = "EVE's template folder wasn't found on this computer.\nImport templates "
            + "or press Template Folder... to choose where they are kept.";
    private static final String NO_TEMPLATES = "No templates in EVE's folder yet.\nSave one of Isolated Tech's there, "
            + "import the ones other players share, or save a colony as a template in EVE.";
    private static final String NONE_FITS = "None of these templates fits there.\nUntick \"Only what fits there\" to "
            + "see them all.";
    private static final Comparator<Row> BEST_FIRST = Comparator
            .comparing((Row row) -> row.hasPlace() && row.option().fitting() == 0)
            .thenComparing(row -> row.option().best().map(spot -> spot.doubt() != null).orElse(false))
            .thenComparing(row -> row.option().best().map(spot -> spot.money().profit()).orElse(null),
                    Comparator.nullsLast(Comparator.reverseOrder()))
            .thenComparing(row -> row.option().name(), String.CASE_INSENSITIVE_ORDER);

    record Source(String name, String address) {
    }

    static final List<Source> SOURCES = List.of(
            new Source("Matt Falahe, by command center level (GitHub)",
                    "https://github.com/MattFalahe/EVE-PI-Templates"),
            new Source("EVE University", "https://wiki.eveuniversity.org/PI_Templates"));

    private enum Shown {
        ALL("All"),
        OWN("Isolated Tech's"),
        SAVED("In EVE's folder");

        private final String label;

        Shown(String label) {
            this.label = label;
        }

        private boolean has(PlanetTemplateOption option) {
            return this == ALL || option.isOwn() == (this == OWN);
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private record Builder(Colonist colonist) {

        private String key() {
            return colonist.isExtra() ? "" : String.valueOf(colonist.characterId());
        }

        @Override
        public String toString() {
            return colonist.name() + ", level " + PlanetTemplateText.level(colonist.commandCenter());
        }
    }

    // wanted is the file to choose once these rows are shown; rows read before it was saved don't have it yet
    private record Read(Optional<Path> folder, Found found, List<Row> rows, PlanetTemplateEditor.Tools tools,
                        String wanted) {
    }

    private final AppContext appContext;
    private final SettingsDao settings;
    private final PlanetPlanService planService;
    private final PlanetTemplateService service;
    private final PlanetMarket market;
    private final PlanetPlaceField placeField;
    private final PlanetTemplateImport importing;
    private final JComboBox<Builder> builderCombo = new JComboBox<>();
    private final JComboBox<Shown> shownCombo = new JComboBox<>(Shown.values());
    private final JCheckBox onlyFittingBox = new JCheckBox("Only what fits there");
    private final JButton newButton = new JButton("New Template...", Icons.ADD);
    private final JLabel status = new ClippedLabel();
    private final JLabel folderLabel = new ClippedLabel();
    private final PlanetTemplatesTableModel model = new PlanetTemplatesTableModel();
    private final JTable table = new WideTable();
    private final DataTablePanelSupport<Row> support;
    private final PlanetTemplateDetails details;
    private final AtomicInteger generation = new AtomicInteger();
    private volatile List<Row> rows = List.of();
    private volatile boolean onlyFitting;
    private volatile Shown shown;
    private PlanetMarket.Loaded loaded = PlanetMarket.Loaded.NOTHING;
    private PlanetPlanSetup setup;
    private Read read;
    private String wanted;
    private String chosen;
    private boolean filling;

    PlanetTemplatesPanel(AppContext appContext) {
        super(new BorderLayout());
        this.appContext = appContext;
        this.settings = appContext.settingsDao;
        this.planService = appContext.planetPlanService;
        this.service = appContext.planetTemplateService;
        this.setup = planService.setup();
        market = new PlanetMarket(appContext.marketPriceService, planService, appContext.sellingFeesService,
                this::show, status::setText);
        placeField = new PlanetPlaceField(planService.places(), this::choose, this::browse);
        importing = new PlanetTemplateImport(this, service.folder(), this::imported);
        details = new PlanetTemplateDetails(appContext.tableServices, new PlanetTemplateDetails.Actions() {
            @Override
            public void copy(Stored template) {
                if (ClipboardText.copy(PlanetTemplatesPanel.this, template.json())) {
                    status.setText("Copied " + template.name() + ". In EVE, choose Load from clipboard.");
                }
            }

            @Override
            public void save(Stored fitted) {
                importing.save(fitted, PlanetTemplatesPanel.this::imported);
            }

            @Override
            public void keep(Stored own) {
                importing.save(own, (what, fileName) -> {
                    status.setText(what);
                    refresh();
                });
            }

            @Override
            public void edit(PlanetTemplateOption option, Spot spot) {
                PlanetTemplateEditor.of(SwingUtilities.getWindowAncestor(PlanetTemplatesPanel.this), read.tools(),
                        option, spot, PlanetTemplatesPanel.this::imported).setVisible(true);
            }
        });
        shown = settings.getEnum(SettingsDao.PLANET_TEMPLATE_SHOWN, Shown.class).orElse(Shown.ALL);
        onlyFitting = "true".equals(settings.getOrDefault(SettingsDao.PLANET_TEMPLATE_ONLY_FITTING, ""));

        JPanel filterBarContainer = new JPanel();
        JLabel countLabel = new JLabel(" ");
        JPanel list = new JPanel();
        JScrollPane templates = new JScrollPane(table);
        FilteredTable.layOut(list, filterBarContainer, templates, countLabel);
        support = new DataTablePanelSupport<>(appContext.tableServices, "planetTemplates", model, table,
                filterBarContainer, countLabel, "template",
                () -> rows.stream().filter(row -> shown.has(row.option())
                        && (!onlyFitting || !row.hasPlace() || row.option().fitting() > 0)).toList());
        support.setEmptyText("Reading your templates...");
        support.setOnRowsShown(this::selectAgain);
        support.init();
        table.setColumnSelectionAllowed(false);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getSelectionModel().addListSelectionListener(e -> {
            Row row = model.shownAt(table, table.getSelectedRow());
            if (row != null && !e.getValueIsAdjusting()) {
                chosen = filling ? chosen : key(row);
                details.show(new PlanetTemplateDetails.Shown(row.option(), row.chains(), read.tools().builder(),
                        read.tools().setup(), row.hasPlace()));
            }
        });

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, list, details);
        split.setBorder(BorderFactory.createEmptyBorder());
        details.levelWith(split, filterBarContainer, templates);
        DividerMemory.install(split, settings, SettingsDao.PLANET_TEMPLATE_DIVIDER, LIST_WIDTH);
        add(bar(), BorderLayout.NORTH);
        add(split, BorderLayout.CENTER);
    }

    private JPanel bar() {
        JButton importButton = new JButton("Import...", Icons.LOAD);
        importButton.setToolTipText("Copy templates into EVE's template folder, from JSON files, ZIP files or folders");
        importButton.addActionListener(e -> importing.chooseFiles());
        JButton pasteButton = new JButton("Paste", Icons.CLIPBOARD);
        pasteButton.setToolTipText("Save the template you copied, from EVE or from a web page, in EVE's template "
                + "folder");
        pasteButton.addActionListener(e -> importing.paste(Toolkit.getDefaultToolkit().getSystemClipboard()));
        JButton findButton = new JButton("Find Templates", FontAwesome.menu("magnifying-glass"));
        findButton.setToolTipText("Web pages where other players share their templates");
        findButton.addActionListener(e -> sources().show(findButton, 0, findButton.getHeight()));
        JButton folderButton = new JButton("Template Folder...", FontAwesome.menu("folder"));
        folderButton.setToolTipText("Choose the folder your templates are kept in, if EVE's wasn't found by itself");
        folderButton.addActionListener(e -> {
            PlanetTemplateImport.chooseFolder(this, service.folder());
            refresh();
        });
        newButton.setToolTipText("Draw a template of your own, starting with a launchpad");
        newButton.setEnabled(false);
        newButton.addActionListener(e -> PlanetTemplateEditor.empty(SwingUtilities.getWindowAncestor(this),
                read.tools(), this::imported).setVisible(true));
        builderCombo.setToolTipText("Who builds the colony: the level of Command Center Upgrades decides how much "
                + "fits, and the customs skill what you pay");
        ComboSizing.names(builderCombo);
        builderCombo.addActionListener(e -> {
            if (!filling && builderCombo.getSelectedItem() instanceof Builder builder) {
                settings.set(SettingsDao.PLANET_TEMPLATE_BUILDER, builder.key());
                refresh();
            }
        });
        shownCombo.setSelectedItem(shown);
        shownCombo.setToolTipText("Isolated Tech makes a template for each product. The others are the files in EVE's "
                + "template folder");
        shownCombo.addActionListener(e -> {
            shown = (Shown) shownCombo.getSelectedItem();
            settings.set(SettingsDao.PLANET_TEMPLATE_SHOWN, shown.name());
            if (!filling) {
                reload();
            }
        });
        onlyFittingBox.setSelected(onlyFitting);
        onlyFittingBox.setToolTipText("Leave out the templates that fit none of the planets there");
        onlyFittingBox.addActionListener(e -> {
            onlyFitting = onlyFittingBox.isSelected();
            settings.set(SettingsDao.PLANET_TEMPLATE_ONLY_FITTING, String.valueOf(onlyFitting));
            reload();
        });

        JPanel first = new JPanel(new WrapFlowLayout(6, 4));
        first.add(newButton);
        first.add(importButton);
        first.add(pasteButton);
        first.add(findButton);
        first.add(folderButton);
        JPanel second = new JPanel(new WrapFlowLayout(0, 4));
        placeField.parts().forEach(second::add);
        second.add(OreTermsBar.part("Built by", builderCombo));
        second.add(OreTermsBar.part("Show", shownCombo));
        second.add(WrapFlowLayout.group(onlyFittingBox));
        JPanel notes = new JPanel(Layouts.border(0, 2));
        notes.setBorder(Borders.empty(0, 6, 0, 0));
        status.setForeground(UiColors.muted());
        folderLabel.setForeground(UiColors.muted());
        notes.add(folderLabel, BorderLayout.NORTH);
        notes.add(status, BorderLayout.SOUTH);
        JPanel bar = new JPanel(new BorderLayout());
        bar.setBorder(Borders.empty(4, 6, 4, 12));
        bar.add(first, BorderLayout.NORTH);
        bar.add(second, BorderLayout.CENTER);
        bar.add(notes, BorderLayout.SOUTH);
        return bar;
    }

    JPopupMenu sources() {
        JPopupMenu menu = new JPopupMenu();
        for (Source source : SOURCES) {
            JMenuItem item = new JMenuItem(source.name());
            item.setToolTipText(source.address());
            item.addActionListener(e -> {
                try {
                    Browser.open(source.address());
                } catch (IOException failure) {
                    LOG.log(Level.WARNING, "Couldn't open " + source.address(), failure);
                    JOptionPane.showMessageDialog(this, "Couldn't open the browser:\n" + source.address(),
                            "Find Templates", JOptionPane.WARNING_MESSAGE);
                }
            });
            menu.add(item);
        }
        return menu;
    }

    @Override
    void onFirstShown() {
        onShown();
    }

    @Override
    void onShown() {
        setup = planService.setup();
        market.load(PriceTerms.savedPlace(settings, PlanetPlannerPanel.PRICE_KEYS), false);
    }

    @Override
    void refreshCharacterFilter() {
        if (!loaded.isEmpty()) {
            onShown();
        }
    }

    private void show(PlanetMarket.Loaded newlyLoaded) {
        loaded = newlyLoaded;
        setup = planService.placed(setup, loaded.situation());
        fillBuilders();
        refresh();
    }

    private void fillBuilders() {
        String saved = settings.getOrDefault(SettingsDao.PLANET_TEMPLATE_BUILDER, null);
        filling = true;
        try {
            builderCombo.removeAllItems();
            PlanetTemplateService.builders(loaded.situation()).stream().map(Builder::new)
                    .forEach(builderCombo::addItem);
            for (int i = 0; i < builderCombo.getItemCount(); i++) {
                if (builderCombo.getItemAt(i).key().equals(saved)) {
                    builderCombo.setSelectedIndex(i);
                }
            }
        } finally {
            filling = false;
        }
    }

    private void choose(StarMap.Place place, int jumps) {
        setup = setup.in(place, jumps);
        planService.save(setup);
        refresh();
    }

    private void refresh() {
        Optional<StarMap.Place> place = planService.place(setup);
        placeField.show(place.orElse(null), setup.jumpsAround());
        PlanetMarket.Loaded from = loaded;
        if (from.isEmpty()) {
            rows = List.of();
            say(NO_DATA);
            support.reload();
            return;
        }
        PlanetPlanSetup now = setup;
        String toChoose = wanted;
        Colonist builder = builder();
        PriceTerms.Terms terms = PriceTerms.savedTerms(settings, PlanetPlannerPanel.PRICE_KEYS);
        BackgroundLoader.load(generation, () -> {
            PlanetTemplateFolder folder = service.folder();
            Found found = folder.list();
            PlanetTemplateFitting fitting = service.fitting(from.situation(), now, from.selling(terms), builder);
            return new Read(folder.find(), found, PlanetTemplateService.options(found.templates(), fitting).stream()
                    .map(option -> new Row(option, from.chains(), place.isPresent())).sorted(BEST_FIRST).toList(),
                    new PlanetTemplateEditor.Tools(appContext.itemIconService, from.chains(), fitting, builder, now,
                            folder), toChoose);
        }, this::show, "the templates", failure -> say("Couldn't read the templates: " + failure.getMessage()));
    }

    private Colonist builder() {
        return ((Builder) builderCombo.getSelectedItem()).colonist();
    }

    private void show(Read newlyRead) {
        read = newlyRead;
        rows = read.rows();
        newButton.setEnabled(true);
        folderLabel.setText(read.folder().map(folder -> "EVE's template folder: " + folder
                + others(read.found().others())).orElse("EVE's template folder wasn't found. Copy for EVE works "
                + "without it"));
        folderLabel.setToolTipText(folderLabel.getText());
        reload();
    }

    private void reload() {
        if (read != null) {
            say(rows.stream().anyMatch(row -> shown.has(row.option())) ? NONE_FITS
                    : read.folder().isEmpty() ? NO_FOLDER : NO_TEMPLATES);
        }
        support.reload();
    }

    private static String others(int others) {
        return others == 0 ? "" : "  ·  " + Text.count(others, "other file") + " there "
                + (others == 1 ? "isn't a template" : "aren't templates");
    }

    private void say(String text) {
        support.setEmptyText(text);
    }

    void imported(String what, String fileName) {
        status.setText(what);
        if (shown == Shown.OWN) {
            filling = true;
            try {
                shownCombo.setSelectedItem(Shown.ALL);
            } finally {
                filling = false;
            }
        }
        wanted = fileName;
        refresh();
    }

    private static String key(Row row) {
        return row.option().isOwn() ? row.option().name() : row.option().file().fileName();
    }

    private void selectAgain() {
        String imported = wanted;
        if (imported != null && read != null && imported.equals(read.wanted())) {
            wanted = null;
            if (support.reveal(row -> key(row).equalsIgnoreCase(imported))) {
                return;
            }
        }
        if (table.getRowCount() == 0) {
            details.say("");
        } else if (table.getSelectedRow() < 0) {
            int kept = IntStream.range(0, table.getRowCount()).filter(row -> key(model.shownAt(table, row))
                    .equals(chosen)).findFirst().orElse(0);
            filling = true;
            try {
                table.setRowSelectionInterval(kept, kept);
            } finally {
                filling = false;
            }
            table.scrollRectToVisible(table.getCellRect(kept, 0, true));
        }
    }

    private void browse() {
        if (!loaded.isEmpty()) {
            new ConstellationsDialog(SwingUtilities.getWindowAncestor(this), appContext.tableServices, settings,
                    planService, loaded.situation(), setup,
                    loaded.selling(PriceTerms.savedTerms(settings, PlanetPlannerPanel.PRICE_KEYS)),
                    place -> choose(place, 0)).setVisible(true);
        }
    }
}
