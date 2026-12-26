package com.evefarm.db;

import org.sqlite.ProgressHandler;
import org.sqlite.SQLiteConfig;

import javax.swing.SwingUtilities;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Semaphore;

final class ReadConnections {

    private static final int FOR_BACKGROUND = 3;
    private static final int STEPS_BETWEEN_CHECKS = 100_000;

    private final String url;
    private final Pool forWindow = new Pool(1);
    private final Pool forBackground = new Pool(FOR_BACKGROUND);
    private final Set<Connection> open = ConcurrentHashMap.newKeySet();
    private volatile boolean closed;

    private record Pool(Semaphore places, Queue<Connection> idle) {
        Pool(int places) {
            this(new Semaphore(places), new ConcurrentLinkedQueue<>());
        }
    }

    ReadConnections(String url) {
        this.url = url;
    }

    <T> T read(Database.ResultWork<T> work) throws SQLException {
        Pool pool = SwingUtilities.isEventDispatchThread() ? forWindow : forBackground;
        pool.places().acquireUninterruptibly();
        try {
            Connection idle = pool.idle().poll();
            Connection reader = idle == null ? open() : idle;
            try {
                return work.run(reader);
            } finally {
                if (endedSnapshot(reader)) {
                    pool.idle().add(reader);
                }
            }
        } finally {
            pool.places().release();
        }
    }

    private synchronized Connection open() throws SQLException {
        if (closed) {
            throw new SQLException("The database is closed");
        }
        SQLiteConfig config = new SQLiteConfig();
        config.setReadOnly(true);
        Connection reader = config.createConnection(url);
        open.add(reader);
        ProgressHandler.setHandler(reader, STEPS_BETWEEN_CHECKS, new ProgressHandler() {
            @Override
            protected int progress() {
                return closed ? 1 : 0;
            }
        });
        reader.setAutoCommit(false);
        return reader;
    }

    private boolean endedSnapshot(Connection reader) {
        try {
            reader.rollback();
            return true;
        } catch (SQLException e) {
            open.remove(reader);
            Database.closeQuietly(reader);
            return false;
        }
    }

    void close() {
        closed = true;
        synchronized (this) {
            open.forEach(Database::closeQuietly);
            open.clear();
        }
    }
}
