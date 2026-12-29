package com.evefarm.ui.base;

import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.Component;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.ToIntFunction;

public final class FileChoice {

    public static Optional<Path> folder(Component asker, String title, String startIn, boolean hiddenToo) {
        return ask(title, chooser -> {
            chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
            chooser.setFileHidingEnabled(!hiddenToo);
            if (!startIn.isBlank()) {
                chooser.setCurrentDirectory(new File(startIn.strip()));
            }
            return chooser.showOpenDialog(asker);
        });
    }

    public static Optional<Path> toOpen(Component asker, String title, String kind, String extension, Path startIn) {
        return ask(title, chooser -> {
            chooser.setFileFilter(filter(kind, extension));
            if (Files.isDirectory(startIn)) {
                chooser.setCurrentDirectory(startIn.toFile());
            }
            return chooser.showOpenDialog(asker);
        });
    }

    public static List<Path> several(Component asker, String title, String kind, String... extensions) {
        return chosen(title, chooser -> {
            chooser.setMultiSelectionEnabled(true);
            chooser.setFileSelectionMode(JFileChooser.FILES_AND_DIRECTORIES);
            chooser.setFileFilter(filter(kind, extensions));
            return chooser.showOpenDialog(asker);
        }).stream().flatMap(chooser -> Arrays.stream(chooser.getSelectedFiles())).map(FileChoice::path).toList();
    }

    public static Optional<Path> toSave(Component asker, String title, String kind, String fileName) {
        String extension = fileName.substring(fileName.lastIndexOf('.') + 1);
        return ask(title, chooser -> {
            chooser.setSelectedFile(new File(fileName));
            chooser.setFileFilter(filter(kind, extension));
            return chooser.showSaveDialog(asker);
        }).map(chosen -> withExtension(chosen, extension))
                .filter(target -> !Files.exists(target) || replaces(asker, title, target));
    }

    static Optional<Path> ask(String title, ToIntFunction<JFileChooser> show) {
        return chosen(title, show).map(chooser -> path(chooser.getSelectedFile()));
    }

    private static Optional<JFileChooser> chosen(String title, ToIntFunction<JFileChooser> show) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle(title);
        return show.applyAsInt(chooser) == JFileChooser.APPROVE_OPTION ? Optional.of(chooser) : Optional.empty();
    }

    private static Path path(File file) {
        return file.toPath().toAbsolutePath();
    }

    private static FileNameExtensionFilter filter(String kind, String... extensions) {
        return new FileNameExtensionFilter(kind + " (*." + String.join(", *.", extensions) + ")", extensions);
    }

    private static Path withExtension(Path chosen, String extension) {
        String name = chosen.getFileName().toString();
        return name.toLowerCase(Locale.ROOT).endsWith("." + extension) ? chosen
                : chosen.resolveSibling(name + "." + extension);
    }

    private static boolean replaces(Component asker, String title, Path target) {
        return JOptionPane.showConfirmDialog(asker, target.getFileName() + " already exists. Replace it?", title,
                JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION;
    }

    private FileChoice() {
    }
}
