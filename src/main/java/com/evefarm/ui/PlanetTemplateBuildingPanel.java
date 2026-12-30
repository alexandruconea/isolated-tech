package com.evefarm.ui;

import com.evefarm.model.PlanetBuilding;
import com.evefarm.model.PlanetTemplate.Building;
import com.evefarm.model.PlanetTemplate.Route;
import com.evefarm.model.PlanetType;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.ItemIconService.EveImage;
import com.evefarm.service.PlanetChains;
import com.evefarm.service.PlanetTemplateEdit;
import com.evefarm.service.PlanetTemplateWork;
import com.evefarm.ui.CardParts.Column;
import com.evefarm.ui.base.ComboFilter;
import com.evefarm.ui.base.ComboSizing;
import com.evefarm.ui.base.Icons;
import com.evefarm.ui.base.Inputs;
import com.evefarm.ui.scale.Borders;
import com.evefarm.ui.scale.Layouts;
import com.evefarm.ui.scale.Sizes;
import com.evefarm.util.Text;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import java.awt.BorderLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;
import java.util.stream.Stream;

// what the chosen buildings of a template do, and with which stores
final class PlanetTemplateBuildingPanel extends JPanel {

    static final int WIDTH = 250;
    private static final int PICTURE = 32;
    private static final int GAP = 8;
    private static final int MOST_WAYS = 4;
    private static final String NOTHING_CHOSEN = "Click a building to choose what it does.\nDrag it to move it.\n"
            + "Hold Ctrl or draw a frame around them to choose more.\n"
            + "Point at a link to see what it takes and carries.";

    interface Listener {

        void makes(Set<Integer> buildings, Integer product);

        void heads(Set<Integer> extractors, int heads);

        void uses(Set<Integer> workers, int item, boolean takes, int store);

        void removed(Set<Integer> buildings);
    }

    // without an id it says what is there now but can't be chosen
    private record Choice(Integer id, String name) {

        @Override
        public String toString() {
            return name;
        }
    }

    private static final class ChoiceRow extends JPanel {

        private final JLabel label = CardParts.clipped(" ");
        private final JComboBox<Choice> combo = new JComboBox<>();

        private ChoiceRow() {
            super(Layouts.border(0, 2));
            setOpaque(false);
            ComboSizing.names(combo);
            label.setLabelFor(combo);
            add(CardParts.muted(label), BorderLayout.NORTH);
            add(combo, BorderLayout.CENTER);
        }

        private void show(String text, List<Choice> choices, Choice chosen) {
            label.setText(text);
            combo.setToolTipText(text);
            combo.removeAllItems();
            if (chosen.id() == null) {
                combo.addItem(chosen);
            }
            choices.forEach(combo::addItem);
            combo.setSelectedItem(chosen);
            setVisible(true);
        }
    }

    private record Way(int item, boolean takes) {
    }

    private final transient ItemIconService icons;
    private final transient PlanetTemplateEdit edit;
    private final transient PlanetChains chains;
    private final transient Listener listener;
    private final JLabel picture = new JLabel();
    private final JLabel title = CardParts.clipped(" ");
    private final JLabel about = CardParts.muted(CardParts.clipped(" "));
    private final ChoiceRow product = new ChoiceRow();
    private final JSpinner heads = Inputs.whole(new SpinnerNumberModel(1, 1, PlanetTemplateEdit.MOST_HEADS, 1));
    private final JPanel headsRow = CardParts.row(CardParts.muted(new JLabel("Extractor heads")), new JLabel(), heads);
    private final List<ChoiceRow> wayRows = Stream.generate(ChoiceRow::new).limit(MOST_WAYS).toList();
    private final JPanel moves = CardParts.transparent(new JPanel(new BorderLayout()));
    private final JButton removeButton = new JButton("Remove", Icons.REMOVE);
    private final EmptyHint hint = EmptyHint.alone();
    private final JScrollPane scroll;
    private transient PlanetTemplateWork work;
    private transient Set<Integer> chosen = Set.of();
    private transient List<Way> ways = List.of();
    private boolean filling;

    PlanetTemplateBuildingPanel(ItemIconService icons, PlanetChains chains, PlanetTemplateEdit edit,
                                Listener listener) {
        super(new BorderLayout());
        this.icons = icons;
        this.chains = chains;
        this.edit = edit;
        this.listener = listener;
        Titles.bold(title);
        moves.setBorder(Borders.empty(GAP, 0, 0, 0));
        ComboFilter.install(product.combo);
        onChoice(product.combo, item -> listener.makes(chosen, item));
        for (int i = 0; i < wayRows.size(); i++) {
            int row = i;
            onChoice(wayRows.get(i).combo, store ->
                    listener.uses(chosen, ways.get(row).item(), ways.get(row).takes(), store));
        }
        heads.setToolTipText("How many heads each extractor has");
        heads.addChangeListener(e -> {
            if (!filling) {
                listener.heads(chosen, (Integer) heads.getValue());
            }
        });
        removeButton.setToolTipText("Take it out of the template (Delete)");
        removeButton.addActionListener(e -> listener.removed(chosen));

        JPanel texts = CardParts.transparent(new JPanel(new BorderLayout()));
        texts.add(title, BorderLayout.NORTH);
        texts.add(about, BorderLayout.CENTER);
        Column rows = new Column();
        rows.stack(CardParts.row(picture, texts, null), 0);
        rows.stack(product, GAP);
        rows.stack(headsRow, GAP);
        wayRows.forEach(row -> rows.stack(row, GAP));
        rows.stack(moves, 0);
        rows.stack(CardParts.row(removeButton, new JLabel(), null), GAP);
        FillViewportPanel page = new FillViewportPanel(new BorderLayout());
        page.setBorder(Borders.empty(0, 0, 0, GAP));
        page.add(rows, BorderLayout.NORTH);
        scroll = new JScrollPane(page, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        Sizes.step(scroll, 16);
        hint.say(NOTHING_CHOSEN);
        Sizes.prefer(this, WIDTH, 100);
    }

    private void onChoice(JComboBox<Choice> combo, Consumer<Integer> then) {
        combo.addActionListener(e -> {
            if (!filling && combo.getSelectedItem() instanceof Choice(Integer id, String ignored) && id != null) {
                then.accept(id);
            }
        });
    }

    void show(PlanetTemplateWork newWork, PlanetType type, Set<Integer> newChosen) {
        work = newWork;
        chosen = newChosen;
        JComponent shown = chosen.isEmpty() ? hint : scroll;
        if (getComponentCount() == 0 || getComponent(0) != shown) {
            removeAll();
            add(shown, BorderLayout.CENTER);
        }
        if (!chosen.isEmpty()) {
            filling = true;
            try {
                fill(type);
            } finally {
                filling = false;
            }
        }
        revalidate();
        repaint();
    }

    private List<Building> buildings() {
        return chosen.stream().map(work.template().buildings()::get).toList();
    }

    private void fill(PlanetType type) {
        int first = chosen.iterator().next();
        PlanetBuilding kind = same(chosen.stream().map(work::kind).toList());
        int count = chosen.size();
        title.setText(count == 1 ? PlanetTemplateText.nameOf(work, first, chains)
                : kind == null ? Text.count(count, "building") : kind.counted(count));
        about.setText(kind == null ? count == 1 ? "not known to Isolated Tech" : "of different kinds"
                : kind.capacity() > 0
                ? "holds " + Text.count(Math.round(kind.capacity())) + " m³" + (count > 1 ? " each" : "")
                : Text.count(kind.cpu()) + " CPU, " + Text.count(kind.power()) + " power"
                + (count > 1 ? " each" : ""));
        about.setToolTipText(about.getText());
        Integer shown = same(buildings().stream().map(PlanetTemplatePainter::picture).toList());
        picture.setIcon(shown == null ? null : icons.liveImage(EveImage.item(shown), PICTURE));
        boolean isMaker = kind != null && kind.capacity() == 0;
        product.setVisible(isMaker);
        headsRow.setVisible(kind == PlanetBuilding.EXTRACTOR);
        Integer made = same(buildings().stream().map(Building::productId).toList());
        if (isMaker) {
            showProducts(kind, type, made);
        }
        if (kind == PlanetBuilding.EXTRACTOR) {
            heads.setValue(Math.max(1, buildings().stream().mapToInt(Building::heads).min().orElse(1)));
        }
        ways = isMaker && made != null ? ways(made) : List.of();
        for (int i = 0; i < wayRows.size(); i++) {
            if (i < ways.size()) {
                showWay(wayRows.get(i), ways.get(i));
            } else {
                wayRows.get(i).setVisible(false);
            }
        }
        showMoves(count == 1 && kind != null && kind.capacity() > 0 ? first : null);
    }

    private static <T> T same(List<T> all) {
        return all.stream().allMatch(one -> Objects.equals(one, all.getFirst())) ? all.getFirst() : null;
    }

    private void showProducts(PlanetBuilding kind, PlanetType type, Integer made) {
        List<Choice> products = new ArrayList<>(edit.products(kind, type).stream()
                .map(item -> new Choice(item.typeId(), item.name())).toList());
        boolean isNothing = buildings().stream().allMatch(building -> building.productId() == null);
        Choice now = made == null ? new Choice(null, isNothing ? "Choose what" : "Different ones")
                : new Choice(made, chains.name(made));
        if (made != null && !products.contains(now)) {
            products.addFirst(now);
        }
        product.show(kind == PlanetBuilding.EXTRACTOR ? "Extracts" : "Makes", products, now);
    }

    private List<Way> ways(int made) {
        List<Way> all = new ArrayList<>();
        if (chains.recipe(made) != null) {
            chains.recipe(made).inputs().keySet().stream().sorted().forEach(input -> all.add(new Way(input, true)));
        }
        all.add(new Way(made, false));
        return all.subList(0, Math.min(MOST_WAYS, all.size()));
    }

    private void showWay(ChoiceRow row, Way way) {
        List<Choice> stores = edit.storesFor(work.template(), way.item(), way.takes()).stream()
                .map(store -> new Choice(store, PlanetTemplateText.nameOf(work, store, chains))).toList();
        List<Integer> used = work.template().routes().stream().filter(route -> route.typeId() == way.item()
                        && chosen.contains(way.takes() ? route.to() : route.from()))
                .map(way.takes() ? Route::from : Route::to).distinct().toList();
        row.show((way.takes() ? "Takes " : "Sends ") + chains.name(way.item()) + (way.takes() ? " from" : " to"),
                stores, now(used));
    }

    private Choice now(List<Integer> used) {
        if (used.isEmpty()) {
            return new Choice(null, "Nowhere");
        }
        if (used.size() > 1) {
            return new Choice(null, "Several");
        }
        int only = used.getFirst();
        List<Building> buildings = work.template().buildings();
        return work.kind(only) != null && work.kind(only).capacity() > 0
                ? new Choice(only, PlanetTemplateText.nameOf(work, only, chains))
                : new Choice(null, chains.name(buildings.get(only).typeId()) + ", directly");
    }

    private void showMoves(Integer store) {
        moves.removeAll();
        if (store != null) {
            Column lines = new Column();
            List<String> all = new ArrayList<>(moves(Route::to, store, "Gets %s from %s"));
            all.addAll(moves(Route::from, store, "Sends %s to %s"));
            (all.isEmpty() ? List.of("No building uses it yet") : all).forEach(line -> {
                JLabel label = CardParts.clipped(Text.neverHtml(line));
                label.setToolTipText(label.getText());
                lines.stack(label, 2);
            });
            moves.add(lines, BorderLayout.CENTER);
        }
    }

    private List<String> moves(ToIntFunction<Route> end, int store, String text) {
        return work.template().routes().stream().filter(route -> end.applyAsInt(route) == store)
                .collect(Collectors.groupingBy(route -> chains.name(route.typeId()), TreeMap::new,
                        Collectors.counting())).entrySet().stream()
                .map(item -> text.formatted(item.getKey(), Text.count(item.getValue(), "building"))).toList();
    }
}
