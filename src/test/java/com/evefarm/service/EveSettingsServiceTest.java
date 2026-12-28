package com.evefarm.service;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.service.EveSettingsService.CopyRequest;
import com.evefarm.service.EveSettingsService.CopyResult;
import com.evefarm.service.EveSettingsService.ScanResult;
import com.evefarm.util.AppPaths;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockStatic;

class EveSettingsServiceTest {

    private SettingsDao settings;

    @BeforeEach
    void setUp() {
        Database database = new Database(":memory:");
        MigrationRunner.run(database);
        settings = new SettingsDao(database);
    }

    @Test
    void scansProfilesAndExtractsCharacterAndAccountIds(@TempDir Path directory) throws Exception {
        Path root = tranquility(directory);
        Path defaultProfile = Files.createDirectories(root.resolve("settings_Default"));
        Files.writeString(defaultProfile.resolve("core_char_90000001.dat"), "character");
        Files.writeString(defaultProfile.resolve("core_user_123456.dat"), "account");
        Files.writeString(defaultProfile.resolve("core_char_90000001_rift_backup_old.dat"), "ignored");
        Files.writeString(defaultProfile.resolve("notes.dat"), "ignored");

        ScanResult result = service(false).scan(directory);

        assertEquals(root.toRealPath(), result.settingsRoot());
        assertEquals(1, result.profiles().size());
        assertEquals("Default", result.profiles().getFirst().name());
        assertEquals(90000001L, result.profiles().getFirst().characterFiles().getFirst().id());
        assertEquals(123456L, result.profiles().getFirst().accountFiles().getFirst().id());
    }

    @Test
    void storesTheResolvedTranquilityDirectory(@TempDir Path directory) throws Exception {
        Path root = tranquility(directory);
        Files.createDirectories(root.resolve("settings_Default"));

        Path selected = service(false).setSettingsDirectory(directory);

        assertEquals(root.toRealPath(), selected);
        assertEquals(root.toRealPath().toString(), settings.get(SettingsDao.EVE_SETTINGS_DIRECTORY).orElseThrow());
    }

    @Test
    void copiesCharacterAndAccountAndBacksUpExistingTargets(@TempDir Path directory) throws Exception {
        Path root = tranquility(directory);
        Path profile = Files.createDirectories(root.resolve("settings_Default"));
        Path sourceCharacter = write(profile, "core_char_1.dat", "source character");
        Path targetCharacter = write(profile, "core_char_2.dat", "old character");
        Path sourceAccount = write(profile, "core_user_10.dat", "source account");
        Path targetAccount = write(profile, "core_user_20.dat", "old account");

        CopyResult result = service(false).copy(new CopyRequest(root, sourceCharacter, targetCharacter,
                sourceAccount, targetAccount));

        assertEquals("source character", Files.readString(targetCharacter));
        assertEquals("source account", Files.readString(targetAccount));
        assertEquals(2, result.copiedFiles().size());
        Path backup = result.backupDirectory().orElseThrow();
        assertEquals("old character", Files.readString(backup.resolve("settings_Default/core_char_2.dat")));
        assertEquals("old account", Files.readString(backup.resolve("settings_Default/core_user_20.dat")));
    }

    @Test
    void backsUpNextToTheRealFilesWhenTheFolderIsReachedThroughALink(@TempDir Path directory) throws Exception {
        Path real = Files.createDirectories(directory.resolve("real"));
        Path link;
        try {
            link = Files.createSymbolicLink(directory.resolve("link"), real);
        } catch (IOException | UnsupportedOperationException e) {
            Assumptions.abort("symbolic links are not available here: " + e.getMessage());
            return;
        }
        Path root = tranquility(link);
        Path profile = Files.createDirectories(root.resolve("settings_Default"));
        Path source = write(profile, "core_char_1.dat", "source character");
        Path target = write(profile, "core_char_2.dat", "old character");

        CopyResult result = service(false).copy(new CopyRequest(root, source, target, null, null));

        assertEquals("source character", Files.readString(target));
        Path backup = result.backupDirectory().orElseThrow();
        assertEquals("old character", Files.readString(backup.resolve("settings_Default/core_char_2.dat")));
    }

    @Test
    void createsANewTargetWithoutPretendingABackupExists(@TempDir Path directory) throws Exception {
        Path root = tranquility(directory);
        Path profile = Files.createDirectories(root.resolve("settings_Default"));
        Path source = write(profile, "core_char_1.dat", "source");
        Path target = profile.resolve("core_char_2.dat");

        CopyResult result = service(false).copy(new CopyRequest(root, source, target, null, null));

        assertEquals("source", Files.readString(target));
        assertTrue(result.backupDirectory().isEmpty());
    }

    @Test
    void validatesEverySourceBeforeChangingAnyTarget(@TempDir Path directory) throws Exception {
        Path root = tranquility(directory);
        Path profile = Files.createDirectories(root.resolve("settings_Default"));
        Path sourceCharacter = write(profile, "core_char_1.dat", "source character");
        Path targetCharacter = write(profile, "core_char_2.dat", "old character");
        Path missingAccount = profile.resolve("core_user_10.dat");
        Path targetAccount = write(profile, "core_user_20.dat", "old account");

        assertThrows(IOException.class, () -> service(false).copy(new CopyRequest(root, sourceCharacter,
                targetCharacter, missingAccount, targetAccount)));

        assertEquals("old character", Files.readString(targetCharacter));
        assertEquals("old account", Files.readString(targetAccount));
    }

    @Test
    void refusesToCopyWhileEveIsRunning(@TempDir Path directory) throws Exception {
        Path root = tranquility(directory);
        Path profile = Files.createDirectories(root.resolve("settings_Default"));
        Path source = write(profile, "core_char_1.dat", "source");
        Path target = write(profile, "core_char_2.dat", "target");

        IOException error = assertThrows(IOException.class,
                () -> service(true).copy(new CopyRequest(root, source, target, null, null)));

        assertTrue(error.getMessage().contains("running"));
        assertEquals("target", Files.readString(target));
    }

    @Test
    void refusesTargetsOutsideTheSelectedProfile(@TempDir Path directory) throws Exception {
        Path root = tranquility(directory);
        Path profile = Files.createDirectories(root.resolve("settings_Default"));
        Path source = write(profile, "core_char_1.dat", "source");
        Path outside = Files.createDirectories(directory.resolve("settings_Other")).resolve("core_char_2.dat");

        assertThrows(IOException.class,
                () -> service(false).copy(new CopyRequest(root, source, outside, null, null)));
        assertFalse(Files.exists(outside));
    }

    @Test
    void associatesAccountsAndCharactersFromLauncherLogs(@TempDir Path directory) throws Exception {
        Path logs = Files.createDirectories(directory.resolve("logs"));
        Files.writeString(logs.resolve("eve-online-launcher-2026.09.25-10.17.01.log"), """
                [esi] Fetching details for 2 character(s)    { characterIds: [ 2124165849, 2124195413 ] }
                unrelated launcher output
                [esi] Fetched 2 character details    { userId: 30089031 }
                [client-queue] Queued client startup    {
                  product: 'eve-online',
                  userId: 30491279,
                  characterId: 2122680043,
                }
                """);

        Map<Long, List<Long>> result = new EveSettingsService(settings, () -> false, logs)
                .findAccountCharacters();

        assertEquals(List.of(2124165849L, 2124195413L), result.get(30089031L));
        assertEquals(List.of(2122680043L), result.get(30491279L));
    }

    @Test
    void readsTheLauncherLogsOfEveryEveFolder(@TempDir Path directory) throws Exception {
        Path proton = Files.createDirectories(directory.resolve("proton/logs"));
        Path wine = Files.createDirectories(directory.resolve("wine/logs"));
        Files.writeString(proton.resolve("eve-online-launcher-2026.10.19-11.17.19.log"), """
                [esi] Fetching details for 1 character(s)    { characterIds: [ 2124165849 ] }
                [esi] Fetched 1 character details    { userId: 30089031 }
                """);
        Files.writeString(wine.resolve("eve-online-launcher-2026.09.25-10.17.01.log"), """
                [esi] Fetching details for 1 character(s)    { characterIds: [ 2122680043 ] }
                [esi] Fetched 1 character details    { userId: 30491279 }
                """);

        Map<Long, List<Long>> result = new EveSettingsService(settings, () -> false, proton,
                directory.resolve("missing"), wine).findAccountCharacters();

        assertEquals(Map.of(30089031L, List.of(2124165849L), 30491279L, List.of(2122680043L)), result);
    }

    private static Path usedAt(Path home, String installation, String day) throws IOException {
        Path root = home.resolve("AppData/Local/CCP/EVE").resolve(installation);
        Path file = write(Files.createDirectories(root.resolve("settings_Default")), "core_char_1.dat", installation);
        Files.setLastModifiedTime(file, FileTime.from(Instant.parse(day + "T12:00:00Z")));
        return root.toRealPath();
    }

    private Optional<Path> foundIn(Path... homes) {
        try (MockedStatic<AppPaths> paths = mockStatic(AppPaths.class, CALLS_REAL_METHODS)) {
            paths.when(AppPaths::eveUserDirectories).thenReturn(List.of(homes));
            return service(false).findSettingsDirectory();
        }
    }

    @Test
    void theInstallationThatWasPlayedLastIsFoundByItself(@TempDir Path home, @TempDir Path otherHome)
            throws Exception {
        usedAt(home, "c_eve_sharedcache_tq_tranquility", "2025-03-01");
        Path newest = usedAt(home, "d_games_eve_tranquility", "2026-12-20");
        usedAt(otherHome, "z_eve_tranquility", "2026-11-30");
        usedAt(home, "the_test_server_singularity", "2026-12-24");
        write(newest.resolve("settings_Default"), "core_user_5.dat", "an account isn't a character");

        assertEquals(Optional.of(newest), foundIn(otherHome, home));
    }

    @Test
    void theChosenFolderIsUsedUntilItIsGone(@TempDir Path home) throws Exception {
        Path chosen = usedAt(home, "c_old_tranquility", "2020-01-01");
        Path newest = usedAt(home, "d_new_tranquility", "2026-12-20");
        settings.set(SettingsDao.EVE_SETTINGS_DIRECTORY, chosen.toString());
        assertEquals(Optional.of(chosen), foundIn(home));

        settings.set(SettingsDao.EVE_SETTINGS_DIRECTORY, chosen.resolveSibling("gone_tranquility").toString());
        assertEquals(Optional.of(newest), foundIn(home));

        settings.set(SettingsDao.EVE_SETTINGS_DIRECTORY, "not\0a path");
        assertEquals(Optional.of(newest), foundIn(home), "what can't be a folder doesn't stop the search");
    }

    @Test
    void aProfileCanBeChosenInsteadOfItsFolder(@TempDir Path home) throws Exception {
        Path root = usedAt(home, "c_eve_tranquility", "2026-12-20");

        assertEquals(root, service(false).setSettingsDirectory(root.resolve("settings_Default")));
        assertEquals(root, service(false).setSettingsDirectory(root.getParent()));
    }

    @Test
    void aFolderWithoutProfilesIsNotTakenForEve(@TempDir Path home) throws Exception {
        Path empty = Files.createDirectories(home.resolve("AppData/Local/CCP/EVE/c_eve_tranquility"));
        write(empty, "settings_Default", "a file, not a profile");

        assertEquals(Optional.empty(), foundIn(home));
        EveSettingsService service = service(false);
        assertThrows(IOException.class, () -> service.setSettingsDirectory(empty));
        assertThrows(IOException.class, () -> service.setSettingsDirectory(home.resolve("nowhere")));
        assertEquals("", settings.getOrDefault(SettingsDao.EVE_SETTINGS_DIRECTORY, ""));
    }

    @Test
    void withoutAnyEveTheUserIsToldWhatToChoose(@TempDir Path home) {
        try (MockedStatic<AppPaths> paths = mockStatic(AppPaths.class, CALLS_REAL_METHODS)) {
            paths.when(AppPaths::eveUserDirectories).thenReturn(List.of(home));
            EveSettingsService service = service(false);

            IOException told = assertThrows(IOException.class, service::scan);

            assertEquals("EVE settings were not found. Select the folder ending in _tranquility.", told.getMessage());
        }
    }

    private EveSettingsService service(boolean running) {
        return new EveSettingsService(settings, () -> running);
    }

    private static Path tranquility(Path directory) throws IOException {
        return Files.createDirectories(directory.resolve("c_ccp_eve_tq_tranquility"));
    }

    private static Path write(Path directory, String filename, String contents) throws IOException {
        Path file = directory.resolve(filename);
        Files.writeString(file, contents);
        return file;
    }
}
