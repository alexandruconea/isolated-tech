package com.evefarm.service;

import com.evefarm.service.EveSettingsService.CopyRequest;
import com.evefarm.service.EveSettingsService.CopyResult;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

import static com.evefarm.service.EveSettingsService.ACCOUNT_FILE;
import static com.evefarm.service.EveSettingsService.CHARACTER_FILE;

final class EveSettingsCopy {

    private static final DateTimeFormatter BACKUP_TIMESTAMP =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS").withZone(ZoneOffset.UTC);

    @FunctionalInterface
    interface Replacement {
        void replace(Path source, Path target) throws IOException;
    }

    private record FileCopy(Path source, Path target) {
    }

    static CopyResult copy(CopyRequest request) throws IOException {
        return copy(request, EveSettingsCopy::replace);
    }

    static CopyResult copy(CopyRequest request, Replacement replacement) throws IOException {
        Path root = requireRoot(request.settingsRoot());
        List<FileCopy> copies = validated(root, request);
        Map<Path, Path> staged = new LinkedHashMap<>();
        Map<Path, Path> backups = new LinkedHashMap<>();
        List<Path> committed = new ArrayList<>();
        try {
            stage(copies, staged);
            Optional<Path> backupDirectory = backUp(root, copies, backups);
            for (FileCopy copy : copies) {
                replacement.replace(staged.get(copy.target()), copy.target());
                committed.add(copy.target());
            }
            return new CopyResult(List.copyOf(committed), backupDirectory);
        } catch (Exception failure) {
            IOException error = failure instanceof IOException io ? io
                    : new IOException("Copying EVE settings failed", failure);
            rollback(committed, backups, error);
            throw error;
        } finally {
            for (Path temporary : staged.values()) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException ignored) {
                }
            }
        }
    }

    private static List<FileCopy> validated(Path root, CopyRequest request) throws IOException {
        List<FileCopy> copies = new ArrayList<>();
        copies.add(validatedCopy(root, request.sourceCharacter(), request.targetCharacter(), CHARACTER_FILE,
                "character"));
        if (request.sourceAccount() != null) {
            Path sourceAccount = request.sourceAccount().toAbsolutePath().normalize();
            Path targetAccount = request.targetAccount().toAbsolutePath().normalize();
            if (!sourceAccount.equals(targetAccount)) {
                copies.add(validatedCopy(root, sourceAccount, targetAccount, ACCOUNT_FILE, "account"));
            }
        }
        return copies;
    }

    private static void stage(List<FileCopy> copies, Map<Path, Path> staged) throws IOException {
        for (FileCopy copy : copies) {
            Path targetParent = copy.target().getParent();
            if (targetParent == null) {
                throw new IOException("Target settings file has no parent directory: " + copy.target());
            }
            Path temporary = Files.createTempFile(targetParent, copy.target().getFileName() + ".evefarm-", ".tmp");
            Files.copy(copy.source(), temporary, StandardCopyOption.REPLACE_EXISTING);
            forceFile(temporary);
            verifyIdentical(copy.source(), temporary);
            staged.put(copy.target(), temporary);
        }
    }

    private static Optional<Path> backUp(Path root, List<FileCopy> copies, Map<Path, Path> backups)
            throws IOException {
        List<Path> replaced = copies.stream().map(FileCopy::target)
                .filter(target -> Files.exists(target, LinkOption.NOFOLLOW_LINKS)).toList();
        if (replaced.isEmpty()) {
            return Optional.empty();
        }
        Path directory = createBackupDirectory(root);
        for (Path target : replaced) {
            Path backup = directory.resolve(root.relativize(target));
            Path backupParent = backup.getParent();
            if (backupParent == null) {
                throw new IOException("Backup file has no parent directory: " + backup);
            }
            Files.createDirectories(backupParent);
            Files.copy(target, backup, StandardCopyOption.COPY_ATTRIBUTES);
            verifyIdentical(target, backup);
            backups.put(target, backup);
        }
        return Optional.of(directory);
    }

    private static FileCopy validatedCopy(Path root, Path source, Path target, Pattern expectedName, String kind)
            throws IOException {
        Path realSource = validateSettingsPath(root, source.toAbsolutePath().normalize(), expectedName, kind, true);
        Path realTarget = validateSettingsPath(root, target.toAbsolutePath().normalize(), expectedName, kind, false);
        if (realSource.equals(realTarget)) {
            throw new IOException("Source and target " + kind + " files are the same.");
        }
        return new FileCopy(realSource, realTarget);
    }

    private static Path validateSettingsPath(Path root, Path path, Pattern expectedName, String kind,
                                             boolean mustExist) throws IOException {
        Path filename = path.getFileName();
        if (filename == null || !expectedName.matcher(filename.toString()).matches()) {
            throw new IOException("Invalid EVE " + kind + " settings filename: " + filename);
        }
        Path parent = path.getParent();
        if (parent == null || !Files.isDirectory(parent, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(parent)) {
            throw new IOException("Invalid EVE settings profile directory: " + parent);
        }
        Path realParent = parent.toRealPath(LinkOption.NOFOLLOW_LINKS);
        Path profileParent = realParent.getParent();
        Path profileName = realParent.getFileName();
        if (!root.equals(profileParent) || profileName == null || !profileName.toString().startsWith("settings_")) {
            throw new IOException("The " + kind + " settings file is outside the selected EVE profile.");
        }
        if (mustExist && (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(path))) {
            throw new IOException("Source EVE " + kind + " settings file does not exist: " + path);
        }
        if (!mustExist && Files.exists(path, LinkOption.NOFOLLOW_LINKS)
                && (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(path))) {
            throw new IOException("Target EVE " + kind + " settings path is not a regular file: " + path);
        }
        return realParent.resolve(filename);
    }

    private static Path requireRoot(Path root) throws IOException {
        if (root == null || !Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(root)) {
            throw new IOException("The EVE settings directory is unavailable.");
        }
        Path real = root.toRealPath(LinkOption.NOFOLLOW_LINKS);
        Path rootName = real.getFileName();
        if (rootName == null || !rootName.toString().endsWith("_tranquility")) {
            throw new IOException("The EVE settings directory must end in _tranquility.");
        }
        return real;
    }

    private static Path createBackupDirectory(Path root) throws IOException {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Path directory = root.resolve(".evefarm-backups")
                .resolve(BACKUP_TIMESTAMP.format(Instant.now()) + "-" + suffix);
        return Files.createDirectories(directory);
    }

    private static void verifyIdentical(Path expected, Path actual) throws IOException {
        if (Files.size(expected) != Files.size(actual)
                || !MessageDigest.isEqual(sha256(expected), sha256(actual))) {
            throw new IOException("Copied EVE settings failed verification for " + actual.getFileName());
        }
    }

    private static byte[] sha256(Path file) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (var input = Files.newInputStream(file)) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = input.read(buffer)) >= 0) {
                    if (read > 0) {
                        digest.update(buffer, 0, read);
                    }
                }
            }
            return digest.digest();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }

    private static void forceFile(Path file) throws IOException {
        try (FileChannel channel = FileChannel.open(file, StandardOpenOption.WRITE)) {
            channel.force(true);
        }
    }

    private static void replace(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void rollback(List<Path> committed, Map<Path, Path> backups, IOException original) {
        for (int index = committed.size() - 1; index >= 0; index--) {
            Path target = committed.get(index);
            try {
                Path backup = backups.get(target);
                if (backup == null) {
                    Files.deleteIfExists(target);
                } else {
                    Path targetParent = target.getParent();
                    if (targetParent == null) {
                        throw new IOException("Target settings file has no parent directory: " + target);
                    }
                    Path temporary = Files.createTempFile(targetParent,
                            target.getFileName() + ".evefarm-rollback-", ".tmp");
                    try {
                        Files.copy(backup, temporary, StandardCopyOption.REPLACE_EXISTING);
                        forceFile(temporary);
                        replace(temporary, target);
                    } finally {
                        Files.deleteIfExists(temporary);
                    }
                }
            } catch (IOException rollbackFailure) {
                original.addSuppressed(rollbackFailure);
            }
        }
    }

    private EveSettingsCopy() {
    }
}
