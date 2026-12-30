package com.evefarm.ui;

import com.evefarm.model.StarMap;
import com.evefarm.model.StarSystem;
import com.evefarm.service.ChatLogs;
import com.evefarm.service.IntelService;
import com.evefarm.ui.base.BackgroundLoader;
import com.evefarm.ui.base.Clicks;
import com.evefarm.ui.base.PointedRow;
import com.evefarm.ui.base.Tile;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.scale.Borders;
import com.evefarm.ui.scale.Layouts;
import com.evefarm.ui.scale.Scale;
import com.evefarm.util.DateUtil;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.awt.Window;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.OptionalInt;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.stream.Collectors;

final class StarMapIntelPane extends JPanel {

    enum Tone { HOSTILE, EARLIER, CLEAR, TALK }

    record Entry(IntelService.Report report, Tone tone, String title, String below) {
    }

    private static final int GAP = 8;
    private static final int MOST_SHOWN = 100;

    private final IntelService intel;
    private final Consumer<int[]> onChosen;
    private final JTextArea noteArea = new JTextArea();
    private final DefaultListModel<Entry> entries = new DefaultListModel<>();
    private final JList<Entry> list = new JList<>(entries) {
        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public String getToolTipText(MouseEvent e) {
            Entry entry = PointedRow.thingAt(this, e.getPoint());
            return entry == null ? null : toolTip(entry.report());
        }
    };
    private final EmptyHint hint;
    private final AtomicInteger channelsAsked = new AtomicInteger();
    private StarMap map = new StarMap(List.of(), List.of(), List.of());
    private int underPointer = -1;

    StarMapIntelPane(IntelService intel, Consumer<int[]> onChosen) {
        super(Layouts.border(0, GAP));
        this.intel = intel;
        this.onChosen = onChosen;
        setBorder(Borders.empty(GAP, GAP, 0, GAP));

        JButton channels = StarMapSystemPane.button("Channels...", "users", this::chooseChannels);
        channels.setToolTipText("Choose the chat channels that carry your intel");
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        buttons.add(channels);
        TextAreaStyler.informational(noteArea);
        noteArea.setForeground(UiColors.muted());
        JPanel top = new JPanel(Layouts.border(0, 6));
        top.add(buttons, BorderLayout.NORTH);
        top.add(noteArea, BorderLayout.CENTER);
        add(top, BorderLayout.NORTH);

        list.setCellRenderer(new Row());
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setFocusable(false);
        list.setOpaque(false);
        list.setToolTipText("");
        hint = EmptyHint.in(list);
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                pointAt(PointedRow.at(list, e.getPoint()));
            }

            @Override
            public void mouseExited(MouseEvent e) {
                pointAt(-1);
            }
        };
        list.addMouseListener(mouse);
        list.addMouseMotionListener(mouse);
        Clicks.each(list, point -> PointedRow.thingAt(list, point), this::open);
        JScrollPane scroll = new JScrollPane(list, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        add(scroll, BorderLayout.CENTER);
    }

    void refresh(StarMap newMap) {
        map = newMap;
        Instant now = Instant.now();
        List<IntelService.Report> reports = intel.reports();
        List<Entry> shown = reports.stream().limit(MOST_SHOWN)
                .map(report -> entry(report, jumps(report), now)).toList();
        if (shown.size() != entries.size()) {
            entries.clear();
            shown.forEach(entries::addElement);
        } else {
            for (int i = 0; i < shown.size(); i++) {
                if (!shown.get(i).equals(entries.get(i))) {
                    entries.set(i, shown.get(i));
                }
            }
        }
        List<String> chosen = intel.channels();
        String note = note(chosen, intel.loggedChannels().orElse(null), intel.pilotsWithoutChatLog());
        if (!note.equals(noteArea.getText())) {
            noteArea.setText(note);
        }
        hint.say(chosen.isEmpty() ? "Hostiles your alliance reports in chat show up here and on the map."
                : "Nothing was said in the last hour.");
        list.revalidate();
        list.repaint();
    }

    static String note(List<String> chosen, Collection<String> logged, List<String> unlogged) {
        if (chosen.isEmpty()) {
            return "Choose your intel channels. Isolated Tech reads them from the chat logs EVE writes on this "
                    + "computer.";
        }
        if (logged == null) {
            return "EVE's Chatlogs folder wasn't found next to the Gamelogs folder. Turn on Log Chat to File in "
                    + "EVE's settings (Esc).";
        }
        List<String> lines = new ArrayList<>();
        if (!unlogged.isEmpty()) {
            lines.add("EVE isn't writing chat logs for " + String.join(", ", unlogged) + ". Turn on Log Chat to "
                    + "File in EVE's settings (Esc), then log in again.");
        }
        List<String> never = chosen.stream()
                .filter(channel -> logged.stream().noneMatch(channel::equalsIgnoreCase))
                .toList();
        if (!never.isEmpty()) {
            lines.add("No chat log yet for " + String.join(", ", never) + " - join it in game.");
        }
        if (lines.isEmpty()) {
            lines.add("Reading " + String.join(", ", chosen) + ".");
        }
        return String.join("\n", lines);
    }

    static Entry entry(IntelService.Report report, OptionalInt jumps, Instant now) {
        Duration age = Duration.between(report.at(), now);
        String ago = DateUtil.span(age) + " ago";
        if (report.systems().isEmpty()) {
            return new Entry(report, Tone.TALK, report.channel() + "  ·  " + ago,
                    report.sender() + ": " + report.text());
        }
        String where = report.systems().stream().map(StarSystem::name).collect(Collectors.joining(", "));
        String away = jumps.isEmpty() ? "" : "  ·  " + away(jumps.getAsInt());
        Tone tone = report.question() ? Tone.TALK
                : report.clear() ? Tone.CLEAR
                : age.compareTo(IntelService.SHOWN_ON_MAP) <= 0 ? Tone.HOSTILE : Tone.EARLIER;
        String title = where + (report.clear() ? " clear" : "") + away + "  ·  " + ago;
        return new Entry(report, tone, title, report.sender() + ": " + report.text());
    }

    static double strength(Instant reported, Instant now) {
        double age = (double) Duration.between(reported, now).toMillis() / IntelService.SHOWN_ON_MAP.toMillis();
        return Math.round(Math.clamp(1 - 0.75 * age, 0.25, 1) * 20) / 20.0;
    }

    static String away(int jumps) {
        return jumps == 0 ? "your system" : StarMapOverlayScene.jumps(jumps);
    }

    static String toolTip(IntelService.Report report) {
        return report.channel() + "  ·  " + DateUtil.formatEveHour(report.at()) + " EVE\n" + report.sender() + ": "
                + report.text();
    }

    private OptionalInt jumps(IntelService.Report report) {
        return report.systems().stream()
                .flatMap(system -> intel.nearest(system).stream())
                .mapToInt(IntelService.Nearest::jumps)
                .min();
    }

    private void open(Entry entry) {
        int[] systems = entry.report().systems().stream().mapToInt(system -> map.indexOf(system.id()))
                .filter(system -> system >= 0).toArray();
        if (systems.length > 0) {
            onChosen.accept(systems);
        }
    }

    private void pointAt(int row) {
        if (row != underPointer) {
            underPointer = row;
            list.setCursor(row < 0 ? null : Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            list.repaint();
        }
    }

    private void chooseChannels() {
        BackgroundLoader.load(channelsAsked, () -> ChatLogs.channels(intel.chatLogFolder()), this::chooseAmong,
                "the chat channels");
    }

    private void chooseAmong(Collection<String> found) {
        Window window = SwingUtilities.getWindowAncestor(this);
        new IntelChannelsDialog(window instanceof Frame frame ? frame : null, found, intel.channels(), chosen -> {
            intel.chooseChannels(chosen);
            refresh(map);
        }).setVisible(true);
    }

    private static Color color(Tone tone) {
        return switch (tone) {
            case HOSTILE -> UiColors.danger();
            case EARLIER -> UiColors.warning();
            case CLEAR -> UiColors.success();
            case TALK -> UiColors.muted();
        };
    }

    private final class Row implements ListCellRenderer<Entry> {

        private final TileLine line = Scale.drawnElsewhere(new TileLine(Swatch.dot(Color.GRAY), " ", " "));

        @Override
        public Component getListCellRendererComponent(JList<? extends Entry> owner, Entry entry, int index,
                                                      boolean selected, boolean focused) {
            line.show(Swatch.dot(color(entry.tone())), entry.title(), entry.below());
            line.fill(index == underPointer ? Tile.pointedInOpened(owner) : null);
            return line;
        }
    }
}
