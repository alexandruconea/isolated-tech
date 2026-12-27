package com.evefarm.ui;

import com.evefarm.ui.base.FileChoice;

import javax.swing.JOptionPane;
import javax.swing.SwingWorker;
import java.awt.Component;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

final class TextReportSaver {

    private static final Logger LOG = Logger.getLogger(TextReportSaver.class.getName());

    static void save(Component parent, String title, String fileName, Supplier<List<String>> lines,
                     Consumer<Boolean> busy) {
        FileChoice.toSave(parent, title, "Text file", fileName)
                .ifPresent(target -> save(parent, title, target, lines, busy));
    }

    private static void save(Component parent, String title, Path target, Supplier<List<String>> lines,
                             Consumer<Boolean> busy) {
        busy.accept(true);
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws Exception {
                Files.write(target, lines.get(), StandardCharsets.UTF_8);
                return null;
            }

            @Override
            protected void done() {
                busy.accept(false);
                try {
                    get();
                    JOptionPane.showMessageDialog(parent, "Report saved to:\n" + target, title,
                            JOptionPane.INFORMATION_MESSAGE);
                } catch (Exception e) {
                    LOG.log(Level.WARNING, "Failed to save " + target, e);
                    Throwable cause = e.getCause() == null ? e : e.getCause();
                    JOptionPane.showMessageDialog(parent, "Couldn't save the report: " + cause.getMessage(), title,
                            JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }

    private TextReportSaver() {
    }
}
