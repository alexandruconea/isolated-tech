package com.evefarm.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

final class LogTail {

    private static final int MAX_READ_BYTES = 1024 * 1024;
    private static final int MAX_LINE_BYTES = 64 * 1024;
    private static final Duration STILL_WRITTEN = Duration.ofMinutes(2);

    private final Path file;
    private final Charset charset;
    private final int width;
    private final ByteArrayOutputStream partial = new ByteArrayOutputStream();
    private long offset;

    LogTail(Path file, Charset charset, long offset) {
        this.file = file;
        this.charset = charset;
        this.width = StandardCharsets.UTF_16LE.equals(charset) ? 2 : 1;
        this.offset = offset - offset % width;
    }

    Path file() {
        return file;
    }

    static long sizeOf(Path file) {
        try {
            return Files.size(file);
        } catch (IOException e) {
            return 0;
        }
    }

    static boolean stillWritten(Path file) {
        try {
            return Files.getLastModifiedTime(file).toInstant().isAfter(Instant.now().minus(STILL_WRITTEN));
        } catch (IOException e) {
            return false;
        }
    }

    List<String> readNewLines() {
        long size = sizeOf(file);
        if (size < offset) {
            offset = 0;
            partial.reset();
        }
        if (size == offset) {
            return List.of();
        }
        ByteBuffer buffer = ByteBuffer.allocate((int) Math.min(size - offset, MAX_READ_BYTES));
        try (SeekableByteChannel channel = Files.newByteChannel(file, StandardOpenOption.READ)) {
            channel.position(offset);
            int read = 0;
            while (buffer.hasRemaining() && read >= 0) {
                read = channel.read(buffer);
            }
        } catch (IOException e) {
            return List.of();
        }
        offset += buffer.position();
        partial.write(buffer.array(), 0, buffer.position());
        List<String> lines = takeLines();
        dropOverlongLine();
        return lines;
    }

    private void dropOverlongLine() {
        if (partial.size() <= MAX_LINE_BYTES) {
            return;
        }
        byte[] bytes = partial.toByteArray();
        int halfCharacter = bytes.length % width;
        partial.reset();
        partial.write(bytes, bytes.length - halfCharacter, halfCharacter);
    }

    private List<String> takeLines() {
        byte[] bytes = partial.toByteArray();
        List<String> lines = new ArrayList<>();
        int start = 0;
        for (int i = 0; i + width <= bytes.length; i += width) {
            if (bytes[i] == '\n' && (width == 1 || bytes[i + 1] == 0)) {
                lines.add(new String(bytes, start, i - start, charset));
                start = i + width;
            }
        }
        if (start > 0) {
            partial.reset();
            partial.write(bytes, start, bytes.length - start);
        }
        return lines;
    }
}
