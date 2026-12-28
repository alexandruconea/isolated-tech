package com.evefarm.db;

import com.evefarm.util.AppPaths;
import org.sqlite.SQLiteConfig;

import javax.swing.SwingUtilities;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.sql.Statement;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;

public final class Database {

    public interface Work {
        void run(Connection connection) throws SQLException;
    }

    public interface ResultWork<T> {
        T run(Connection connection) throws SQLException;
    }

    private interface Undo {
        void run() throws SQLException;
    }

    private record InUse(Connection connection, boolean saving) {
    }

    private static final Logger LOG = Logger.getLogger(Database.class.getName());
    private static final String IN_MEMORY = ":memory:";
    static final long SLOW_FOR_THE_WINDOW_MILLIS = 100;
    private static final long SLOW_MILLIS = 2_000;

    private final String location;
    private final Connection connection;
    private final String usualSync;
    private final ReadConnections readers;
    private final ThreadLocal<InUse> inUse = new ThreadLocal<>();
    private final Map<String, SavedTexts> savedTexts = new ConcurrentHashMap<>();

    public Database() {
        this(AppPaths.databaseFile().toString());
    }

    public Database(String location) {
        this.location = location;
        String url = "jdbc:sqlite:" + location;
        Connection opened = null;
        try {
            Files.createDirectories(AppPaths.appDataDir());
            Class.forName("org.sqlite.JDBC");
            opened = DriverManager.getConnection(url);
            try (Statement statement = opened.createStatement()) {
                statement.execute("PRAGMA foreign_keys = ON");
                boolean writesAhead = writesAhead(statement);
                usualSync = writesAhead ? "NORMAL" : "FULL";
                readers = writesAhead ? new ReadConnections(url) : null;
                statement.execute("PRAGMA synchronous = " + usualSync);
            }
            this.connection = opened;
        } catch (ClassNotFoundException | SQLException | IOException e) {
            closeQuietly(opened);
            throw new IllegalStateException("Failed to open database", e);
        }
    }

    private static boolean writesAhead(Statement statement) throws SQLException {
        try (ResultSet mode = statement.executeQuery("PRAGMA journal_mode = WAL")) {
            return mode.next() && "wal".equalsIgnoreCase(mode.getString(1));
        }
    }

    static void closeQuietly(Connection connection) {
        if (connection != null) {
            try {
                connection.close();
            } catch (SQLException ignored) {
            }
        }
    }

    public Connection connection() {
        return connection;
    }

    public synchronized SavedTexts savedTexts(String table, String keyColumn, String textColumn) {
        return savedTexts.computeIfAbsent(table, name -> new SavedTexts(this, name, keyColumn, textColumn));
    }

    public <T> T read(String what, ResultWork<T> work) {
        InUse current = inUse.get();
        long started = System.nanoTime();
        try {
            if (current != null) {
                return work.run(current.connection());
            }
            T result = readers == null ? readAlone(work) : readers.read(reader -> use(reader, false, work));
            logIfSlow(what, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
            return result;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to read " + what, e);
        }
    }

    private synchronized <T> T readAlone(ResultWork<T> work) throws SQLException {
        try (Statement only = connection.createStatement()) {
            only.execute("PRAGMA query_only = ON");
            try {
                return use(connection, false, work);
            } finally {
                only.execute("PRAGMA query_only = OFF");
            }
        }
    }

    private <T> T use(Connection used, boolean saving, ResultWork<T> work) throws SQLException {
        inUse.set(new InUse(used, saving));
        try {
            return work.run(used);
        } finally {
            inUse.remove();
        }
    }

    boolean inUseHere() {
        return inUse.get() != null;
    }

    private static void logIfSlow(String what, long millis) {
        if (millis < SLOW_FOR_THE_WINDOW_MILLIS) {
            return;
        }
        if (SwingUtilities.isEventDispatchThread()) {
            LOG.info("Reading " + what + " took " + millis + " ms, and the window waited for it");
        } else if (millis >= SLOW_MILLIS) {
            LOG.info("Reading " + what + " took " + millis + " ms");
        }
    }

    public void transaction(String failure, Work work) {
        transactionResult(failure, current -> {
            work.run(current);
            return null;
        });
    }

    public <T> T transactionResult(String failure, ResultWork<T> work) {
        assert !SwingUtilities.isEventDispatchThread() : failure + " on the window's own thread";
        InUse current = inUse.get();
        if (current != null && !current.saving()) {
            throw new IllegalStateException(failure + " in the middle of a read");
        }
        try {
            return current == null ? save(work) : saveWithin(work);
        } catch (SQLException e) {
            throw new IllegalStateException(failure, e);
        }
    }

    private synchronized <T> T save(ResultWork<T> work) throws SQLException {
        connection.setAutoCommit(false);
        try {
            T result = use(connection, true, work);
            connection.commit();
            return result;
        } catch (SQLException | RuntimeException | Error e) {
            undo(connection::rollback, e);
            throw e;
        } finally {
            backToAutoCommit();
        }
    }

    private <T> T saveWithin(ResultWork<T> work) throws SQLException {
        Savepoint before = connection.setSavepoint();
        try {
            T result = work.run(connection);
            connection.releaseSavepoint(before);
            return result;
        } catch (SQLException | RuntimeException | Error e) {
            undo(() -> connection.rollback(before), e);
            throw e;
        }
    }

    private static void undo(Undo undo, Throwable failure) {
        try {
            undo.run();
        } catch (SQLException e) {
            failure.addSuppressed(e);
        }
    }

    private void backToAutoCommit() {
        try {
            connection.setAutoCommit(true);
        } catch (SQLException ignored) {
        }
    }

    public synchronized <T> T durableTransaction(String failure, ResultWork<T> work) {
        try (Statement sync = connection.createStatement()) {
            sync.execute("PRAGMA synchronous = FULL");
            try {
                return transactionResult(failure, work);
            } finally {
                backToUsualSync(sync);
            }
        } catch (SQLException e) {
            throw new IllegalStateException(failure, e);
        }
    }

    private void backToUsualSync(Statement sync) {
        try {
            sync.execute("PRAGMA synchronous = " + usualSync);
        } catch (SQLException ignored) {
        }
    }

    public void copyTo(Path file) throws SQLException {
        savedTexts.values().forEach(SavedTexts::writeOrLog);
        if (location.equals(IN_MEMORY)) {
            synchronized (this) {
                copy(connection, file);
            }
            return;
        }
        SQLiteConfig readOnly = new SQLiteConfig();
        readOnly.setReadOnly(true);
        try (Connection reader = readOnly.createConnection("jdbc:sqlite:" + location)) {
            copy(reader, file);
        }
    }

    private static void copy(Connection from, Path file) throws SQLException {
        try (PreparedStatement ps = from.prepareStatement("VACUUM INTO ?")) {
            ps.setString(1, file.toString());
            ps.execute();
        }
    }

    public void close() {
        savedTexts.values().forEach(SavedTexts::writeOrLog);
        if (readers != null) {
            readers.close();
        }
        closeQuietly(connection);
    }
}
