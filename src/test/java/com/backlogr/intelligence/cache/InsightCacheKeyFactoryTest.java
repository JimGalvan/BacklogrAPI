package com.backlogr.intelligence.cache;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class InsightCacheKeyFactoryTest {

    private final InsightCacheKeyFactory factory = new InsightCacheKeyFactory();

    @Test
    void createsStableOpaqueKeysAndChangesThemWithContent() {
        UUID workspaceId = UUID.randomUUID();
        UUID ticketId = UUID.randomUUID();

        String first = factory.create("refinement", workspaceId, ticketId, List.of("private ticket text"));
        String same = factory.create("refinement", workspaceId, ticketId, List.of("private ticket text"));
        String changed = factory.create("refinement", workspaceId, ticketId, List.of("changed ticket text"));

        assertEquals(first, same);
        assertNotEquals(first, changed);
        assertFalse(first.contains("private ticket text"));
    }

    @Test
    void lengthPrefixesPartsToAvoidAmbiguousFingerprints() {
        assertNotEquals(
                factory.fingerprint(List.of("ab", "c")),
                factory.fingerprint(List.of("a", "bc")));
    }
}
