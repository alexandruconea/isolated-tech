package com.evefarm.db;

import com.evefarm.util.AppPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

public final class Database {

    public interface Work {
        void run(Connection connection) throws SQLException;
    }

    public interface ResultWork<T> {
        T run(Connection connection) throws SQLException;
    }

    private final Connection connection;
    private final String usualSync;

    public Database() {
        this(AppPaths.databaseFile().toString());
    }

    public Database(String jdbcPathOrFile) {
        Connection opened = null;
        try {
            Files.createDirectories(AppPaths.appDataDir());
            Class.forName("org.sqlite.JDBC");
            opened = DriverManager.getConnection("jdbc:sqlite:" + jdbcPathOrFile);
            try (Statement statement = opened.createStatement()) {
                statement.execute("PRAGMA foreign_keys = ON");
                usualSync = writesAhead(statement) ? "NORMAL" : "FULL";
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

    private static void closeQuietly(Connection connection) {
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

    public void transaction(String failure, Work work) {
        transactionResult(failure, current -> {
            work.run(current);
            return null;
        });
    }

    public synchronized <T> T transactionResult(String failure, ResultWork<T> work) {
        try {
            connection.setAutoCommit(false);
        } catch (SQLException e) {
            throw new IllegalStateException(failure, e);
        }
        try {
            T result = work.run(connection);
            connection.commit();
            return result;
        } catch (SQLException e) {
            rollback(e);
            throw new IllegalStateException(failure, e);
        } catch (RuntimeException | Error e) {
            rollback(e);
            throw e;
        } finally {
            try {
                connection.setAutoCommit(true);
            } catch (SQLException ignored) {
            }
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

    private void rollback(Throwable failure) {
        try {
            connection.rollback();
        } catch (SQLException e) {
            failure.addSuppressed(e);
        }
    }

    public void close() {
        closeQuietly(connection);
    }
}
