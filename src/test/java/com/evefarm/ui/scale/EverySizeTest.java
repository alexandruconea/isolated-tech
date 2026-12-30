package com.evefarm.ui.scale;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EverySizeTest {

    private static final Path WINDOWS = Path.of("src/main/java/com/evefarm/ui");
    private static final Pattern NOT_SCALED = Pattern.compile(String.join("|",
            "new GridBagLayout\\(", "new (Border|Flow)Layout\\([^)]*[1-9]", "new GridLayout\\([^,)]*,[^,)]*,",
            "create(Matte|Line)Border\\(", "createEmptyBorder\\([^)]*[1-9]", "new (Empty|Matte|Line)Border\\(",
            "create(Horizontal|Vertical)Strut\\(", "createRigidArea\\(", "setRowHeight\\(\\d",
            "set(Preferred|Minimum|Maximum)?Size\\((new Dimension\\()?[1-9]", "deriveFont\\((Font\\.\\w+, )?\\d"));

    @Test
    void windowsWriteNoSizeThatStaysTheSameInALargerApp() throws IOException {
        try (Stream<Path> files = Files.walk(WINDOWS)) {
            List<Path> sources = files.filter(file -> file.toString().endsWith(".java")
                    && !file.startsWith(WINDOWS.resolve("scale"))).toList();
            assertTrue(sources.size() > 300, () -> "only " + sources.size() + " files found");
            assertEquals(List.of(), sources.stream().flatMap(EverySizeTest::notScaled).toList(),
                    "use the classes of com.evefarm.ui.scale: Sizes, Layouts, Gaps, Borders, Fonts");
        }
    }

    private static Stream<String> notScaled(Path source) {
        try {
            return NOT_SCALED.matcher(Files.readString(source)).results()
                    .map(found -> source.getFileName() + ": " + found.group());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
