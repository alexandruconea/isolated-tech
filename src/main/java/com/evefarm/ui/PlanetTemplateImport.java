package com.evefarm.ui;

import com.evefarm.service.PlanetTemplateFolder;
import com.evefarm.service.PlanetTemplateFolder.Found;
import com.evefarm.service.PlanetTemplateFolder.Import;
import com.evefarm.service.PlanetTemplateFolder.Stored;
import com.evefarm.ui.base.BackgroundLoader;
import com.evefarm.ui.base.BackgroundSaver;
import com.evefarm.ui.base.FileChoice;
import com.evefarm.util.Text;

import javax.swing.JOptionPane;
import java.awt.Component;
import java.awt.datatransfer.Clipboard;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

final class PlanetTemplateImport {

    private static final Logger LOG = Logger.getLogger(PlanetTemplateImport.class.getName());
    private static final String TITLE = "Import Templates";
    private static final String SAVE_TITLE = "Save Template";
    private static final int NAMES_SHOWN = 6;
    private static final String REPLACE = "Replace";
    private static final String KEEP_BOTH = "Keep Both";
    private static final String SKIP = "Skip";
    private static final Object[] ANSWERS = {REPLACE, KEEP_BOTH, SKIP};

    private final Component asker;
    private final PlanetTemplateFolder folder;
    private final BiConsumer<String, String> onImported;

    private record Ready(boolean hasFolder, Found found, Import compared) {
    }

    // onImported is told what happened and the file to show
    PlanetTemplateImport(Component asker, PlanetTemplateFolder folder, BiConsumer<String, String> onImported) {
        this.asker = asker;
        this.folder = folder;
        this.onImported = onImported;
    }

    void chooseFiles() {
        List<Path> chosen = FileChoice.several(asker, TITLE, "Templates, ZIP files and folders", "json", "zip");
        if (!chosen.isEmpty()) {
            bring(TITLE, () -> folder.read(chosen), onImported);
        }
    }

    void paste(Clipboard clipboard) {
        try {
            if (clipboard.getData(DataFlavor.stringFlavor) instanceof String text) {
                bring(TITLE, () -> folder.read(text).map(template -> new Found(List.of(template), 0))
                        .orElse(new Found(List.of(), 1)), onImported);
            }
        } catch (UnsupportedFlavorException e) {
            tell("What you copied isn't a template.");
        } catch (IOException | IllegalStateException e) {
            LOG.log(Level.WARNING, "Couldn't read the clipboard", e);
            tell("Couldn't read what you copied. Try again.");
        }
    }

    void save(Stored template, BiConsumer<String, String> onSaved) {
        bring(SAVE_TITLE, () -> new Found(List.of(template), 0), onSaved);
    }

    private void bring(String title, Supplier<Found> source, BiConsumer<String, String> then) {
        BackgroundLoader.loadToOpen(asker, title, () -> {
            Found found = source.get();
            return new Ready(folder.find().isPresent(), found, folder.compare(found.templates()));
        }, ready -> decide(title, ready, source, then), "the templates");
    }

    private void decide(String title, Ready ready, Supplier<Found> source, BiConsumer<String, String> then) {
        Import compared = ready.compared();
        if (ready.found().templates().isEmpty()) {
            tell("There is no template of a planetary colony in it.\nTemplates are the JSON files that EVE saves and "
                    + "other players share.");
        } else if (!ready.hasFolder()) {
            if (chooseFolder(asker, folder)) {
                bring(title, source, then);
            }
        } else if (compared.isEmpty()) {
            then.accept(describe(0, 0, 0, compared.same(), ready.found().others()),
                    ready.found().templates().getFirst().fileName());
        } else if (compared.changed().isEmpty()) {
            write(ready, List.of(), List.of(), then);
        } else {
            switch (JOptionPane.showOptionDialog(asker, question(compared.changed()), title,
                    JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, ANSWERS, KEEP_BOTH)) {
                case 0 -> write(ready, compared.changed(), List.of(), then);
                case 1 -> write(ready, List.of(), compared.changed(), then);
                case 2 -> write(ready, List.of(), List.of(), then);
                default -> {
                }
            }
        }
    }

    static boolean chooseFolder(Component asker, PlanetTemplateFolder folder) {
        FileChoice.folder(asker, "Choose EVE's PlanetaryInteractionTemplates folder",
                folder.find().map(Path::toString).orElse(""), true).ifPresent(folder::choose);
        return folder.find().isPresent();
    }

    static String question(List<Stored> changed) {
        List<String> names = changed.stream().map(Stored::name).toList();
        String more = names.size() > NAMES_SHOWN ? "\nand " + (names.size() - NAMES_SHOWN) + " more" : "";
        return (names.size() == 1 ? "A different template with this name is already there:\n\n"
                : names.size() + " different templates with these names are already there:\n\n")
                + String.join("\n", names.subList(0, Math.min(NAMES_SHOWN, names.size()))) + more
                + "\n\nReplacing can't be undone.";
    }

    private void write(Ready ready, List<Stored> replacing, List<Stored> besides,
                       BiConsumer<String, String> then) {
        Import compared = ready.compared();
        List<Stored> added = new ArrayList<>(compared.added());
        added.addAll(besides);
        String done = describe(added.size(), replacing.size(),
                compared.changed().size() - replacing.size() - besides.size(), compared.same(),
                ready.found().others());
        BackgroundSaver.save(() -> {
            folder.write(replacing);
            return folder.add(added);
        }, written -> then.accept(done, written.isEmpty()
                ? replacing.isEmpty() ? null : replacing.getFirst().fileName() : written.getFirst().fileName()),
                "save the templates", failure -> tell("Couldn't save the templates: " + failure.getMessage()));
    }

    static String describe(int added, int replaced, int skipped, int same, int others) {
        List<String> parts = new ArrayList<>();
        if (added > 0) {
            parts.add("added " + Text.count(added, "template"));
        }
        if (replaced > 0) {
            parts.add("replaced " + Text.count(replaced));
        }
        if (skipped > 0) {
            parts.add("skipped " + Text.count(skipped));
        }
        if (same > 0) {
            parts.add(Text.count(same) + (added + replaced > 0 ? "" : same == 1 ? " template" : " templates")
                    + (same == 1 ? " was" : " were") + " already there");
        }
        if (others > 0) {
            parts.add("left out " + Text.count(others, "file") + " that " + (others == 1 ? "isn't a template"
                    : "aren't templates"));
        }
        if (parts.isEmpty()) {
            return "Nothing was imported.";
        }
        String all = String.join(", ", parts);
        return Character.toUpperCase(all.charAt(0)) + all.substring(1) + ".";
    }

    private void tell(String problem) {
        JOptionPane.showMessageDialog(asker, problem, TITLE, JOptionPane.INFORMATION_MESSAGE);
    }
}
