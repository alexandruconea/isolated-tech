package com.evefarm.service;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.util.AppPaths;
import com.evefarm.util.Platform;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

public final class EveSettingsService {

    static final Pattern CHARACTER_FILE = Pattern.compile("core_char_(\\d+)\\.dat");
    static final Pattern ACCOUNT_FILE = Pattern.compile("core_user_(\\d+)\\.dat");

    private final SettingsDao settingsDao;
    private final BooleanSupplier eveRunning;
    private final EveLauncherLogs launcherLogs;

    public EveSettingsService(SettingsDao settingsDao) {
        this(settingsDao, EveProcess::isRunning, new EveLauncherLogs(EveLauncherLogs::usualDirectories));
    }

    EveSettingsService(SettingsDao settingsDao, BooleanSupplier eveRunning, Path... launcherLogsDirectories) {
        this(settingsDao, eveRunning, new EveLauncherLogs(() -> List.of(launcherLogsDirectories)));
    }

    private EveSettingsService(SettingsDao settingsDao, BooleanSupplier eveRunning, EveLauncherLogs launcherLogs) {
        this.settingsDao = settingsDao;
        this.eveRunning = eveRunning;
        this.launcherLogs = launcherLogs;
    }

    public boolean isEveRunning() {
        return eveRunning.getAsBoolean();
    }

    public Optional<Path> findSettingsDirectory() {
        Optional<Path> configured = settingsDao.get(SettingsDao.EVE_SETTINGS_DIRECTORY)
                .filter(value -> !value.isBlank())
                .map(Path::of)
                .flatMap(this::resolveTranquilityDirectory);
        if (configured.isPresent()) {
            return configured;
        }

        String home = System.getProperty("user.home", "");
        if (home.isBlank()) {
            return Optional.empty();
        }
        Path userHome = Path.of(home);
        List<Path> candidates = new ArrayList<>();
        if (Platform.current() == Platform.MAC) {
            candidates.add(userHome.resolve("Library/Application Support/CCP/EVE"));
        } else {
            for (Path userDirectory : AppPaths.eveUserDirectories()) {
                candidates.add(userDirectory.resolve("AppData/Local/CCP/EVE"));
            }
        }
        return candidates.stream()
                .map(this::resolveTranquilityDirectory)
                .flatMap(Optional::stream)
                .max(Comparator.comparingLong(this::newestCharacterSettingsTimestamp));
    }

    public Path setSettingsDirectory(Path selected) throws IOException {
        Path resolved = resolveTranquilityDirectory(selected)
                .orElseThrow(() -> new IOException("The selected folder does not contain an EVE Tranquility settings profile."));
        settingsDao.set(SettingsDao.EVE_SETTINGS_DIRECTORY, resolved.toString());
        return resolved;
    }

    public ScanResult scan() throws IOException {
        Path root = findSettingsDirectory()
                .orElseThrow(() -> new IOException("EVE settings were not found. Select the folder ending in _tranquility."));
        return scan(root);
    }

    public ScanResult scan(Path selected) throws IOException {
        Path root = resolveTranquilityDirectory(selected)
                .orElseThrow(() -> new IOException("The folder does not contain EVE Tranquility settings."));
        List<Profile> profiles = new ArrayList<>();
        try (DirectoryStream<Path> directories = Files.newDirectoryStream(root, "settings_*")) {
            for (Path directory : directories) {
                if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(directory)) {
                    continue;
                }
                Map<Long, SettingsFile> characters = new LinkedHashMap<>();
                Map<Long, SettingsFile> accounts = new LinkedHashMap<>();
                try (DirectoryStream<Path> files = Files.newDirectoryStream(directory, "*.dat")) {
                    for (Path file : files) {
                        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(file)) {
                            continue;
                        }
                        Path filename = file.getFileName();
                        if (filename == null) {
                            continue;
                        }
                        Matcher character = CHARACTER_FILE.matcher(filename.toString());
                        Matcher account = ACCOUNT_FILE.matcher(filename.toString());
                        if (character.matches()) {
                            addSettingsFile(characters, Long.parseLong(character.group(1)), file);
                        } else if (account.matches()) {
                            addSettingsFile(accounts, Long.parseLong(account.group(1)), file);
                        }
                    }
                }
                if (!characters.isEmpty() || !accounts.isEmpty()) {
                    Path profileName = directory.getFileName();
                    if (profileName == null) {
                        continue;
                    }
                    profiles.add(new Profile(profileName.toString().substring("settings_".length()),
                            directory.toAbsolutePath().normalize(), List.copyOf(characters.values()),
                            List.copyOf(accounts.values())));
                }
            }
        }
        profiles.sort(Comparator.comparing(Profile::name, String.CASE_INSENSITIVE_ORDER));
        if (profiles.isEmpty()) {
            throw new IOException("No settings_* profiles containing core_char or core_user files were found.");
        }
        return new ScanResult(root.toAbsolutePath().normalize(), List.copyOf(profiles));
    }

    public Map<Long, List<Long>> findAccountCharacters() {
        return launcherLogs.accountCharacters();
    }

    public CopyResult copy(CopyRequest request) throws IOException {
        if (isEveRunning()) {
            throw new IOException("EVE Online is running. Close every EVE client before copying settings.");
        }
        if ((request.sourceAccount() == null) != (request.targetAccount() == null)) {
            throw new IOException("Both source and target account files are required for account settings.");
        }
        return EveSettingsCopy.copy(request);
    }

    private Optional<Path> resolveTranquilityDirectory(Path selected) {
        if (selected == null) {
            return Optional.empty();
        }
        Path path = selected.toAbsolutePath().normalize();
        Path selectedName = path.getFileName();
        if (selectedName != null && selectedName.toString().startsWith("settings_")) {
            Path parent = path.getParent();
            if (parent == null) {
                return Optional.empty();
            }
            path = parent;
        }
        if (isTranquilityDirectory(path)) {
            return realPath(path);
        }
        if (!Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
            return Optional.empty();
        }
        try (Stream<Path> children = Files.list(path)) {
            return children.filter(this::isTranquilityDirectory)
                    .max(Comparator.comparingLong(this::newestCharacterSettingsTimestamp))
                    .flatMap(EveSettingsService::realPath);
        } catch (IOException | SecurityException e) {
            return Optional.empty();
        }
    }

    private boolean isTranquilityDirectory(Path path) {
        Path filename = path == null ? null : path.getFileName();
        if (filename == null || !filename.toString().endsWith("_tranquility")
                || !Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(path)) {
            return false;
        }
        try (DirectoryStream<Path> profiles = Files.newDirectoryStream(path, "settings_*")) {
            for (Path profile : profiles) {
                if (Files.isDirectory(profile, LinkOption.NOFOLLOW_LINKS) && !Files.isSymbolicLink(profile)) {
                    return true;
                }
            }
        } catch (IOException | SecurityException ignored) {
            return false;
        }
        return false;
    }

    private long newestCharacterSettingsTimestamp(Path root) {
        long newest = 0;
        try (DirectoryStream<Path> profiles = Files.newDirectoryStream(root, "settings_*")) {
            for (Path profile : profiles) {
                if (!Files.isDirectory(profile, LinkOption.NOFOLLOW_LINKS)) {
                    continue;
                }
                try (DirectoryStream<Path> files = Files.newDirectoryStream(profile, "core_char_*.dat")) {
                    for (Path file : files) {
                        Path filename = file.getFileName();
                        if (Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)
                                && filename != null && CHARACTER_FILE.matcher(filename.toString()).matches()) {
                            newest = Math.max(newest, Files.getLastModifiedTime(file, LinkOption.NOFOLLOW_LINKS).toMillis());
                        }
                    }
                }
            }
        } catch (IOException | SecurityException ignored) {
            return 0;
        }
        return newest;
    }

    private static void addSettingsFile(Map<Long, SettingsFile> target, long id, Path file) throws IOException {
        target.put(id, new SettingsFile(id, file.toAbsolutePath().normalize(),
                Files.getLastModifiedTime(file, LinkOption.NOFOLLOW_LINKS).toInstant()));
    }

    private static Optional<Path> realPath(Path path) {
        try {
            return Optional.of(path.toRealPath(LinkOption.NOFOLLOW_LINKS));
        } catch (IOException | SecurityException e) {
            return Optional.empty();
        }
    }

    public record SettingsFile(long id, Path path, Instant modifiedAt) {
    }

    public record Profile(String name, Path directory, List<SettingsFile> characterFiles,
                          List<SettingsFile> accountFiles) {
        public Profile {
            characterFiles = List.copyOf(characterFiles);
            accountFiles = List.copyOf(accountFiles);
        }

        @Override
        public String toString() {
            return name;
        }
    }

    public record ScanResult(Path settingsRoot, List<Profile> profiles) {
        public ScanResult {
            profiles = List.copyOf(profiles);
        }
    }

    public record CopyRequest(Path settingsRoot, Path sourceCharacter, Path targetCharacter,
                              Path sourceAccount, Path targetAccount) {
    }

    public record CopyResult(List<Path> copiedFiles, Optional<Path> backupDirectory) {
        public CopyResult {
            copiedFiles = List.copyOf(copiedFiles);
        }
    }
}
