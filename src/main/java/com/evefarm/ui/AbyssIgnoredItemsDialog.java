package com.evefarm.ui;

import com.evefarm.service.AbyssRunService;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.ItemIconService.EveImage;
import com.evefarm.ui.base.BackgroundLoader;
import com.evefarm.ui.base.BackgroundSaver;
import com.evefarm.ui.base.Dialogs;
import com.evefarm.ui.base.Icons;
import com.evefarm.ui.base.TileList;

import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JList;
import javax.swing.JScrollPane;
import javax.swing.ListSelectionModel;
import java.awt.Dimension;
import java.awt.Window;
import java.util.List;
import java.util.Map;

final class AbyssIgnoredItemsDialog extends JDialog {

    private record Item(int typeId, String name) {
    }

    private static final String TITLE = "Items Ignored as Loot";

    private final AbyssRunService runs;
    private final Runnable onChanged;
    private final DefaultListModel<Item> model = new DefaultListModel<>();
    private final JList<Item> list;
    private final JButton stopButton = new JButton("Stop Ignoring", Icons.REMOVE);

    private AbyssIgnoredItemsDialog(Window owner, AbyssRunService abyssRunService, ItemIconService itemIconService,
                                    Map<Integer, String> items, Runnable onChanged) {
        super(owner, TITLE, ModalityType.APPLICATION_MODAL);
        this.runs = abyssRunService;
        this.onChanged = onChanged;
        list = TileList.of(model, item -> new TileList.Look(itemIconService.liveImage(
                EveImage.item(item.typeId()), ItemIconService.RENDER_SIZE), item.name()));
        items.forEach((typeId, name) -> model.addElement(new Item(typeId, name)));
        buildUi();
        pack();
        setLocationRelativeTo(owner);
    }

    static void open(Window owner, AbyssRunService abyssRunService, ItemIconService itemIconService,
                     Runnable onChanged) {
        BackgroundLoader.loadToOpen(owner, TITLE, abyssRunService::ignoredItems,
                items -> new AbyssIgnoredItemsDialog(owner, abyssRunService, itemIconService, items, onChanged)
                        .setVisible(true), "the items ignored as loot");
    }

    private void buildUi() {
        list.setToolTipText("These items are never counted as Abyss loot, for example your own ammo. To add one, "
                + "right-click it in the loot of a run and choose Always Ignore.");
        list.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        list.addListSelectionListener(e -> stopButton.setEnabled(!list.isSelectionEmpty()));
        EmptyHint.in(list, "Nothing is ignored.\nTo ignore an item, right-click it in the loot\nof a run and choose "
                + "Always Ignore.");
        JScrollPane scroll = new JScrollPane(list);
        scroll.setPreferredSize(new Dimension(380, 220));

        stopButton.setEnabled(false);
        stopButton.addActionListener(e -> stopIgnoring());
        Dialogs.fill(this, scroll, Dialogs.closing(this, stopButton, Dialogs.close(this)));
    }

    private void stopIgnoring() {
        List<Item> chosen = list.getSelectedValuesList();
        BackgroundSaver.save(this, TITLE, "stop ignoring the items",
                () -> runs.stopIgnoring(chosen.stream().map(Item::typeId).toList()), () -> {
                    chosen.forEach(model::removeElement);
                    onChanged.run();
                });
    }
}
