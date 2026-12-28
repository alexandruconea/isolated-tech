package com.evefarm.db;

import com.evefarm.util.Threads;

import javax.swing.SwingUtilities;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class SavedTexts {

    private static final Logger LOG = Logger.getLogger(SavedTexts.class.getName());
    private static final ExecutorService WRITER = Threads.single("saved-texts");

    private final Database database;
    private final String table;
    private final String keyColumn;
    private final String textColumn;
    private final Map<String, String> texts;
    private final Map<String, String> unsaved = new LinkedHashMap<>();

    SavedTexts(Database database, String table, String keyColumn, String textColumn) {
        this.database = database;
        this.table = table;
        this.keyColumn = keyColumn;
        this.textColumn = textColumn;
        this.texts = readAll();
    }

    private Map<String, String> readAll() {
        String sql = "SELECT " + keyColumn + ", " + textColumn + " FROM " + table
                + " WHERE " + keyColumn + " IS NOT NULL AND " + textColumn + " IS NOT NULL";
        return database.read(table, connection -> {
            Map<String, String> read = new ConcurrentHashMap<>();
            try (PreparedStatement ps = connection.prepareStatement(sql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    read.put(rs.getString(1), rs.getString(2));
                }
            }
            return read;
        });
    }

    public Optional<String> find(String key) {
        return Optional.ofNullable(texts.get(key));
    }

    public <T> Optional<T> read(String key, Function<String, T> reader) {
        return find(key).filter(text -> !text.isBlank()).flatMap(text -> {
            try {
                return Optional.ofNullable(reader.apply(text));
            } catch (IllegalStateException e) {
                LOG.log(Level.WARNING, "Couldn't read " + key + " from " + table + ", so its usual value is used", e);
                return Optional.empty();
            }
        });
    }

    public void remove(String key) {
        save(key, null);
    }

    public void save(String key, String text) {
        synchronized (unsaved) {
            String before = text == null ? texts.remove(key) : texts.put(key, text);
            if (!Objects.equals(before, text)) {
                unsaved.put(key, text);
            }
            if (unsaved.isEmpty()) {
                return;
            }
        }
        if (SwingUtilities.isEventDispatchThread() || database.inUseHere()) {
            WRITER.execute(this::writeOrLog);
        } else {
            write();
        }
    }

    void writeOrLog() {
        if (changes().isEmpty()) {
            return;
        }
        try {
            write();
        } catch (RuntimeException e) {
            LOG.log(Level.SEVERE, "Couldn't save the last changes to " + table, e);
        }
    }

    private Map<String, String> changes() {
        synchronized (unsaved) {
            return new LinkedHashMap<>(unsaved);
        }
    }

    private void write() {
        synchronized (database) {
            Map<String, String> changes = changes();
            if (changes.isEmpty()) {
                return;
            }
            database.transaction("Failed to save to " + table, connection -> write(connection, changes));
            synchronized (unsaved) {
                changes.forEach(unsaved::remove);
            }
        }
    }

    private void write(Connection connection, Map<String, String> changes) throws SQLException {
        String upsert = "INSERT INTO " + table + "(" + keyColumn + ", " + textColumn + ") VALUES (?, ?) ON CONFLICT("
                + keyColumn + ") DO UPDATE SET " + textColumn + " = excluded." + textColumn;
        String delete = "DELETE FROM " + table + " WHERE " + keyColumn + " = ?";
        try (PreparedStatement saved = connection.prepareStatement(upsert);
             PreparedStatement removed = connection.prepareStatement(delete)) {
            for (Map.Entry<String, String> change : changes.entrySet()) {
                PreparedStatement ps = change.getValue() == null ? removed : saved;
                ps.setString(1, change.getKey());
                if (change.getValue() != null) {
                    ps.setString(2, change.getValue());
                }
                ps.executeUpdate();
            }
        }
    }
}
