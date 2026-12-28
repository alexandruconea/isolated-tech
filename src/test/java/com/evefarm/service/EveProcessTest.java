package com.evefarm.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EveProcessTest {

    @Test
    void recognisesTheClientRunThroughProtonOrWine(@TempDir Path directory) throws Exception {
        String preloader = "/usr/share/steam/compatibilitytools.d/proton/files/lib/wine/i386-unix/wine64-preloader";
        Path client = process(directory, "8324", "exefile.exe\n",
                "C:\\CCP\\EVE\\tq\\bin64\\exefile.exe\0/noconsole\0/settingsprofile=Default\0");
        Path renamedThread = process(directory, "8325", "MainThread\n",
                "Z:\\home\\alex\\Games\\eve\\drive_c\\EVE\\tq\\bin64\\exefile.exe\0/noconsole\0");
        Path launcher = process(directory, "6653", "CrBrowserMain\n",
                "S:\\steamapps\\common\\Eve Online\\app-1.17.2\\eve-online.exe\0--type=renderer\0");

        assertTrue(EveProcess.isClient(preloader, preloader + " /noconsole",
                EveProcess.linuxProcessNames(client)));
        assertTrue(EveProcess.isClient(preloader, preloader + " /noconsole",
                EveProcess.linuxProcessNames(renamedThread)));
        assertFalse(EveProcess.isClient(preloader, preloader + " --type=renderer",
                EveProcess.linuxProcessNames(launcher)));
        assertFalse(EveProcess.isClient(preloader, preloader,
                EveProcess.linuxProcessNames(directory.resolve("ended"))));
        assertTrue(EveProcess.isClient("C:\\EVE\\tq\\bin64\\exefile.exe", "", List.of()));
    }

    private static Path process(Path directory, String pid, String name, String commandLine) throws IOException {
        Path process = Files.createDirectories(directory.resolve(pid));
        Files.writeString(process.resolve("comm"), name);
        Files.writeString(process.resolve("cmdline"), commandLine);
        return process;
    }
}
