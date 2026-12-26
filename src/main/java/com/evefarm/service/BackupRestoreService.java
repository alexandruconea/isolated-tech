package com.evefarm.service;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.util.AppPaths;
import com.evefarm.util.PasswordProtection;
import com.evefarm.util.TokenCipher;
import org.sqlite.SQLiteConfig;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class BackupRestoreService {

    private static final Logger LOG = Logger.getLogger(BackupRestoreService.class.getName());
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    static final Duration AUTO_BACKUP_INTERVAL = Duration.ofHours(20);
    static final int KEEP_DAILY = 7;
    static final int KEEP_MONTHLY = 12;
    private static final String AUTO_BACKUP_PREFIX = "evefarm-auto-";
    private static final DateTimeFormatter AUTO_BACKUP_STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmm");
    private static final Pattern AUTO_BACKUP_NAME =
            Pattern.compile("^evefarm-auto-(\\d{4}-\\d{2}-\\d{2}_\\d{4})\\.db$");
    private static final String UNFINISHED_AUTO_BACKUPS = "{,.}" + AUTO_BACKUP_PREFIX + "*.partial*";
    private static final Duration UNFINISHED_FOR_GOOD = Duration.ofDays(1);
    static final int KEEP_BEFORE_RESTORE = 3;
    private static final String BEFORE_RESTORE_PREFIX = "evefarm-before-restore-";
    private static final Pattern BEFORE_RESTORE_NAME = Pattern.compile("^evefarm-before-restore-\\d{8}-\\d{6}\\.db$");
    private static final List<String> SIDE_FILES = List.of("-wal", "-shm");

    private final Database database;
    private final SettingsDao settingsDao;
    private final Supplier<Path> gamelogDirectory;

    public record Staged(List<String> toAddAgain, int gamelogsRestored, Path gamelogDirectory) {
    }

    public record Restore(Optional<Path> previous, boolean failed) {
    }

    public BackupRestoreService(Database database, SettingsDao settingsDao, Supplier<Path> gamelogDirectory) {
        this.database = database;
        this.settingsDao = settingsDao;
        this.gamelogDirectory = gamelogDirectory;
    }

    public static String defaultBackupFileName() {
        return "evefarm-backup-" + LocalDateTime.now().format(TIMESTAMP) + ".db";
    }

    public void backupTo(Path destination) throws IOException {
        writeSnapshot(destination);
    }

    private void writeSnapshot(Path destination) throws IOException {
        Path target = destination.toAbsolutePath().normalize();
        ensureSafeBackupTarget(target, AppPaths.databaseFile(), AppPaths.pendingRestoreFile());
        Files.createDirectories(target.getParent());
        Path partial = target.resolveSibling("." + target.getFileName() + "." + UUID.randomUUID() + ".partial");
        try {
            database.copyTo(partial);
            BackupGamelogs.addTo(partial, gamelogDirectory.get());
            backupPassword().ifPresent(password ->
                    BackupLogins.addPortableCopies(partial, new PasswordProtection(password)));
            moveReplacing(partial, target);
        } catch (SQLException e) {
            throw new IOException("Failed to write the backup to " + target, e);
        } finally {
            Files.deleteIfExists(partial);
        }
    }

    private Optional<String> backupPassword() {
        String stored = settingsDao.getOrDefault(SettingsDao.BACKUP_PASSWORD, "");
        if (stored.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(TokenCipher.decrypt(stored)).filter(password -> !password.isBlank());
        } catch (IllegalStateException e) {
            LOG.log(Level.WARNING, "The backup password couldn't be read, so this backup's logins work only on "
                    + "this computer", e);
            return Optional.empty();
        }
    }

    static void moveReplacing(Path from, Path to) throws IOException {
        try {
            Files.move(from, to, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    static void ensureSafeBackupTarget(Path target, Path liveDatabase, Path pendingRestore) throws IOException {
        Path normalizedTarget = target.toAbsolutePath().normalize();
        Path normalizedLive = liveDatabase.toAbsolutePath().normalize();
        Path normalizedPending = pendingRestore.toAbsolutePath().normalize();
        List<Path> reserved = new ArrayList<>(sideFiles(normalizedLive));
        reserved.add(normalizedLive);
        reserved.add(normalizedPending);
        for (Path path : reserved) {
            if (normalizedTarget.equals(path)
                    || (Files.exists(normalizedTarget) && Files.exists(path)
                    && Files.isSameFile(normalizedTarget, path))) {
                throw new IOException("Refusing to overwrite an Isolated Tech working database file: " + target);
            }
        }
    }

    record AutoBackup(Path file, LocalDateTime takenAt) {
    }

    public Optional<Path> autoBackupIfDue() {
        try {
            Path directory = AppPaths.backupDir();
            Optional<LocalDateTime> newest = listAutoBackups(directory).stream()
                    .map(AutoBackup::takenAt).max(Comparator.naturalOrder());
            LocalDateTime now = LocalDateTime.now();
            if (newest.isPresent() && newest.get().plus(AUTO_BACKUP_INTERVAL).isAfter(now)) {
                return Optional.empty();
            }
            Path file = directory.resolve(AUTO_BACKUP_PREFIX + now.format(AUTO_BACKUP_STAMP) + ".db");
            writeSnapshot(file);
            prune(directory);
            copyToExtraFolder(file);
            LOG.info("Automatic backup written to " + file);
            return Optional.of(file);
        } catch (Exception e) {
            LOG.log(Level.WARNING, "Automatic backup failed", e);
            return Optional.empty();
        }
    }

    private void copyToExtraFolder(Path file) {
        String extra = settingsDao.get(SettingsDao.BACKUP_COPY_DIRECTORY).orElse("");
        if (extra.isBlank()) {
            return;
        }
        Optional<Path> configured = AppPaths.configuredPath(extra);
        if (configured.isEmpty()) {
            LOG.warning("The extra backup folder " + extra + " isn't a full path on this computer, so the "
                    + "automatic backup wasn't copied there - choose the folder again in Options > Settings");
            return;
        }
        try {
            Path directory = configured.get();
            Files.createDirectories(directory);
            Path partial = directory.resolve(file.getFileName() + ".partial");
            try {
                Files.copy(file, partial, StandardCopyOption.REPLACE_EXISTING);
                moveReplacing(partial, directory.resolve(file.getFileName()));
            } finally {
                deleteIfExists(partial);
            }
            prune(directory);
        } catch (Exception e) {
            LOG.log(Level.WARNING, "Couldn't copy the automatic backup to " + extra, e);
        }
    }

    private static void prune(Path directory) throws IOException {
        backupsToDelete(listAutoBackups(directory)).forEach(BackupRestoreService::deleteIfExists);
        long longAgo = System.currentTimeMillis() - UNFINISHED_FOR_GOOD.toMillis();
        try (DirectoryStream<Path> unfinished = Files.newDirectoryStream(directory, UNFINISHED_AUTO_BACKUPS)) {
            for (Path file : unfinished) {
                if (file.toFile().lastModified() < longAgo) {
                    deleteIfExists(file);
                }
            }
        }
    }

    static List<AutoBackup> listAutoBackups(Path directory) throws IOException {
        List<AutoBackup> backups = new ArrayList<>();
        if (!Files.isDirectory(directory)) {
            return backups;
        }
        try (DirectoryStream<Path> files = Files.newDirectoryStream(directory, AUTO_BACKUP_PREFIX + "*.db")) {
            for (Path file : files) {
                Matcher name = AUTO_BACKUP_NAME.matcher(file.getFileName().toString());
                if (name.matches()) {
                    backups.add(new AutoBackup(file, LocalDateTime.parse(name.group(1), AUTO_BACKUP_STAMP)));
                }
            }
        }
        return backups;
    }

    static List<Path> backupsToDelete(List<AutoBackup> backups) {
        List<AutoBackup> newestFirst = new ArrayList<>(backups);
        newestFirst.sort(Comparator.comparing(AutoBackup::takenAt).reversed());
        Set<Path> keep = new HashSet<>();
        for (int i = 0; i < Math.min(KEEP_DAILY, newestFirst.size()); i++) {
            keep.add(newestFirst.get(i).file());
        }
        Map<YearMonth, Path> newestPerMonth = new LinkedHashMap<>();
        for (AutoBackup backup : newestFirst) {
            newestPerMonth.putIfAbsent(YearMonth.from(backup.takenAt()), backup.file());
        }
        newestPerMonth.values().stream().limit(KEEP_MONTHLY).forEach(keep::add);
        List<Path> delete = new ArrayList<>();
        for (AutoBackup backup : newestFirst) {
            if (!keep.contains(backup.file())) {
                delete.add(backup.file());
            }
        }
        return delete;
    }

    public String validateBackupFile(Path file) {
        if (!Files.isRegularFile(file)) {
            return "Not a file.";
        }
        SQLiteConfig readOnly = new SQLiteConfig();
        readOnly.setReadOnly(true);
        try (Connection connection = readOnly.createConnection("jdbc:sqlite:" + file);
             Statement statement = connection.createStatement()) {
            try (ResultSet rs = statement.executeQuery("PRAGMA integrity_check")) {
                if (!rs.next() || !"ok".equalsIgnoreCase(rs.getString(1))) {
                    return "The file failed SQLite's integrity check - it may be corrupt.";
                }
            }
            try (ResultSet rs = statement.executeQuery(
                    "SELECT name FROM sqlite_master WHERE type='table' AND name='schema_version'")) {
                if (!rs.next()) {
                    return "This doesn't look like an Isolated Tech database (no schema_version table).";
                }
            }
            try (ResultSet rs = statement.executeQuery("SELECT COALESCE(MAX(version), 0) FROM schema_version")) {
                if (rs.next() && rs.getInt(1) > MigrationRunner.latestVersion()) {
                    return "This backup was made by a newer version of Isolated Tech. Update Isolated Tech first, "
                            + "then restore it.";
                }
            }
        } catch (SQLException e) {
            return "Failed to open the file as a SQLite database: " + e.getMessage();
        }
        return checkUpgradedCopy(file);
    }

    static String checkUpgradedCopy(Path file) {
        Path copy = null;
        try {
            copy = Files.createTempFile(AppPaths.createAppDataDir(), "restore-check-", ".db");
            copyContent(file, copy);
            Database restored = new Database(copy.toString());
            Database reference = new Database(":memory:");
            try {
                MigrationRunner.run(restored);
                MigrationRunner.run(reference);
                String missing = missingSchema(reference.connection(), restored.connection());
                return missing == null ? null : "The backup is incomplete: " + missing + ".";
            } finally {
                restored.close();
                reference.close();
            }
        } catch (Exception e) {
            return "The backup can't be upgraded to this version of Isolated Tech: " + e.getMessage();
        } finally {
            if (copy != null) {
                deleteIfExists(copy);
                sideFiles(copy).forEach(BackupRestoreService::deleteIfExists);
            }
        }
    }

    private static void copyContent(Path from, Path to) throws IOException {
        try (OutputStream out = Files.newOutputStream(to)) {
            Files.copy(from, out);
        }
    }

    static String missingSchema(Connection expected, Connection actual) throws SQLException {
        Map<String, Set<String>> actualTables = tables(actual);
        for (Map.Entry<String, Set<String>> table : tables(expected).entrySet()) {
            Set<String> columns = actualTables.get(table.getKey());
            if (columns == null) {
                return "table " + table.getKey() + " is missing";
            }
            for (String column : table.getValue()) {
                if (!columns.contains(column)) {
                    return "column " + table.getKey() + "." + column + " is missing";
                }
            }
        }
        return null;
    }

    private static Map<String, Set<String>> tables(Connection connection) throws SQLException {
        Map<String, Set<String>> tables = new LinkedHashMap<>();
        try (Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery(
                     "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'")) {
            while (rs.next()) {
                tables.put(rs.getString(1), new HashSet<>());
            }
        }
        for (Map.Entry<String, Set<String>> table : tables.entrySet()) {
            try (Statement statement = connection.createStatement();
                 ResultSet rs = statement.executeQuery(
                         "PRAGMA table_info('" + table.getKey().replace("'", "''") + "')")) {
                while (rs.next()) {
                    table.getValue().add(rs.getString("name"));
                }
            }
        }
        return tables;
    }

    public record PasswordNeeds(List<String> characters, boolean janiceKey) {
        public boolean any() {
            return !characters.isEmpty() || janiceKey;
        }
    }

    public PasswordNeeds passwordNeeds(Path backup) {
        return BackupLogins.passwordNeeds(backup, BackupLogins.here(database));
    }

    public Staged stageRestore(Path sourceBackupFile, String password) throws IOException {
        return stage(sourceBackupFile, AppPaths.pendingRestoreFile(), password);
    }

    Staged stage(Path source, Path pending, String password) throws IOException {
        BackupLogins.Here here = BackupLogins.here(database);
        Path partial = pending.resolveSibling("." + pending.getFileName() + "." + UUID.randomUUID() + ".partial");
        try {
            copyContent(source, partial);
            List<String> toAddAgain;
            BackupGamelogs.Restored gamelogs;
            Database staged = new Database(partial.toString());
            try {
                MigrationRunner.run(staged);
                toAddAgain = BackupLogins.carryOver(staged, here, password);
                gamelogs = BackupGamelogs.restoreFrom(staged.connection(), gamelogDirectory.get());
                try (Statement statement = staged.connection().createStatement()) {
                    statement.execute("PRAGMA journal_mode = DELETE");
                    if (gamelogs.included()) {
                        statement.execute("VACUUM");
                    }
                }
            } catch (SQLException e) {
                throw new IOException("Couldn't prepare the backup for restoring", e);
            } finally {
                staged.close();
            }
            moveReplacing(partial, pending);
            return new Staged(toAddAgain, gamelogs.files(), gamelogs.directory());
        } finally {
            Files.deleteIfExists(partial);
            deleteSideFiles(partial);
        }
    }

    public static Restore applyPendingRestoreIfAny() {
        return applyRestore(AppPaths.pendingRestoreFile(), AppPaths.databaseFile());
    }

    static Restore applyRestore(Path pending, Path live) {
        if (!Files.exists(pending)) {
            return new Restore(Optional.empty(), false);
        }
        Path previous = live.resolveSibling(BEFORE_RESTORE_PREFIX + LocalDateTime.now().format(TIMESTAMP) + ".db");
        try {
            boolean hadData = Files.exists(live);
            if (hadData) {
                Files.copy(live, previous, StandardCopyOption.REPLACE_EXISTING);
                copyMissingSideFiles(live, previous);
                LOG.info("Backed up pre-restore database to " + previous);
            }
            deleteSideFiles(live);
            moveReplacing(pending, live);
            LOG.info("Applied staged database restore from " + pending);
            pruneBeforeRestoreCopies(live.toAbsolutePath().getParent(), KEEP_BEFORE_RESTORE);
            return new Restore(hadData ? Optional.of(previous) : Optional.empty(), false);
        } catch (IOException e) {
            LOG.log(Level.SEVERE, "Failed to apply staged database restore - keeping the previous database", e);
            try {
                copyMissingSideFiles(previous, live);
            } catch (IOException notPutBack) {
                LOG.log(Level.SEVERE, "The previous database is complete only in " + previous, notPutBack);
            }
            deleteIfExists(pending);
            return new Restore(Optional.empty(), true);
        }
    }

    static void pruneBeforeRestoreCopies(Path directory, int keep) {
        List<Path> copies = new ArrayList<>();
        try (DirectoryStream<Path> files = Files.newDirectoryStream(directory, BEFORE_RESTORE_PREFIX + "*.db")) {
            for (Path file : files) {
                if (BEFORE_RESTORE_NAME.matcher(file.getFileName().toString()).matches()) {
                    copies.add(file);
                }
            }
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Couldn't list the copies saved before earlier restores", e);
            return;
        }
        copies.sort(Comparator.comparing((Path file) -> file.getFileName().toString()).reversed());
        for (Path old : copies.subList(Math.min(keep, copies.size()), copies.size())) {
            deleteIfExists(old);
            sideFiles(old).forEach(BackupRestoreService::deleteIfExists);
        }
    }

    public static void undoRestore(Path databaseBeforeRestore) throws IOException {
        putBack(databaseBeforeRestore, AppPaths.databaseFile());
        LOG.warning("The restored database couldn't be opened - put back " + databaseBeforeRestore);
    }

    static void putBack(Path previous, Path live) throws IOException {
        deleteSideFiles(live);
        Files.copy(previous, live, StandardCopyOption.REPLACE_EXISTING);
        copyMissingSideFiles(previous, live);
    }

    private static List<Path> sideFiles(Path databaseFile) {
        return SIDE_FILES.stream()
                .map(suffix -> databaseFile.resolveSibling(databaseFile.getFileName() + suffix)).toList();
    }

    private static void deleteSideFiles(Path databaseFile) throws IOException {
        for (Path file : sideFiles(databaseFile)) {
            Files.deleteIfExists(file);
        }
    }

    private static void copyMissingSideFiles(Path from, Path to) throws IOException {
        List<Path> sources = sideFiles(from);
        List<Path> targets = sideFiles(to);
        for (int i = 0; i < sources.size(); i++) {
            if (Files.exists(sources.get(i)) && Files.notExists(targets.get(i))) {
                Files.copy(sources.get(i), targets.get(i));
            }
        }
    }

    private static void deleteIfExists(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
        }
    }
}
