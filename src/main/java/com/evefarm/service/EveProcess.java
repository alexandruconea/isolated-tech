package com.evefarm.service;

import com.evefarm.util.Platform;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

final class EveProcess {

    static boolean isRunning() {
        try (Stream<ProcessHandle> processes = ProcessHandle.allProcesses()) {
            return processes.anyMatch(process -> {
                ProcessHandle.Info info = process.info();
                List<String> processNames = Platform.isLinux()
                        ? linuxProcessNames(Path.of("/proc", Long.toString(process.pid()))) : List.of();
                return isClient(info.command().orElse(""), info.commandLine().orElse(""), processNames);
            });
        } catch (SecurityException e) {
            return false;
        }
    }

    static boolean isClient(String command, String commandLine, List<String> processNames) {
        String executable = command.replace('\\', '/').toLowerCase(Locale.ROOT);
        if (executable.endsWith("/exefile.exe") || executable.endsWith("/exefile")
                || commandLine.replace('\\', '/').toLowerCase(Locale.ROOT).contains("/exefile.exe")) {
            return true;
        }
        return processNames.stream()
                .map(name -> name.replace('\\', '/').toLowerCase(Locale.ROOT))
                .anyMatch(name -> name.equals("exefile.exe") || name.endsWith("/exefile.exe"));
    }

    static List<String> linuxProcessNames(Path process) {
        List<String> names = new ArrayList<>();
        try {
            names.add(Files.readString(process.resolve("comm")).strip());
        } catch (IOException | SecurityException ignored) {
        }
        try (InputStream input = Files.newInputStream(process.resolve("cmdline"))) {
            byte[] start = input.readNBytes(4096);
            int end = 0;
            while (end < start.length && start[end] != 0) {
                end++;
            }
            names.add(new String(start, 0, end, StandardCharsets.UTF_8));
        } catch (IOException | SecurityException ignored) {
        }
        return names;
    }

    private EveProcess() {
    }
}
