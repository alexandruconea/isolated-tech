package com.evefarm.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BundledTest {

    @Test
    void aFileOfTheAppIsReadAsText() {
        assertTrue(Bundled.text("/market/regions.json").contains("The Forge"));
    }

    @Test
    void aFileThatIsMissingIsNamed() {
        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> Bundled.text("/market/no-such-file.json"));

        assertEquals("/market/no-such-file.json is missing from this build", failure.getMessage());
    }
}
