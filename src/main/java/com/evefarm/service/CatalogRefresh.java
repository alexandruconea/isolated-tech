package com.evefarm.service;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.util.DateUtil;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.logging.Level;
import java.util.logging.Logger;

final class CatalogRefresh {

    static final Duration MAX_AGE = Duration.ofDays(30);
    static final Duration RETRY_AFTER = Duration.ofHours(1);
    private static final Logger LOG = Logger.getLogger(CatalogRefresh.class.getName());

    private final SettingsDao settingsDao;
    private final String importedAtKey;
    private final String what;
    private final Clock clock;
    private volatile Instant failedAt;
    private volatile int failures;
    private RuntimeException failure;

    CatalogRefresh(SettingsDao settingsDao, String importedAtKey, String what) {
        this(settingsDao, importedAtKey, what, Clock.systemUTC());
    }

    CatalogRefresh(SettingsDao settingsDao, String importedAtKey, String what, Clock clock) {
        this.settingsDao = settingsDao;
        this.importedAtKey = importedAtKey;
        this.what = what;
        this.clock = clock;
    }

    boolean isDue(boolean usable) {
        return !usable || !isFresh() && !justFailed();
    }

    private boolean isFresh() {
        return importedAt().map(at -> at.plus(MAX_AGE).isAfter(clock.instant())).orElse(false);
    }

    private boolean justFailed() {
        Instant failed = failedAt;
        return failed != null && failed.plus(RETRY_AFTER).isAfter(clock.instant());
    }

    private Optional<Instant> importedAt() {
        return settingsDao.get(importedAtKey).flatMap(DateUtil::parseInstant);
    }

    Optional<Instant> oldDataFrom() {
        return failedAt == null ? Optional.empty() : importedAt();
    }

    boolean ifDue(BooleanSupplier usable, Runnable download) {
        int failuresBefore = failures;
        synchronized (this) {
            boolean known = usable.getAsBoolean();
            if (!isDue(known)) {
                return false;
            }
            if (!known && failures != failuresBefore) {
                throw failure;
            }
            Instant started = clock.instant();
            try {
                download.run();
            } catch (RuntimeException e) {
                failure = e;
                failures++;
                if (!known) {
                    throw e;
                }
                failedAt = started;
                LOG.log(Level.WARNING, "Couldn't download " + what + " - using what was downloaded before", e);
                return false;
            }
            settingsDao.set(importedAtKey, started.toString());
            failedAt = null;
            return true;
        }
    }
}
