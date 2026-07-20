package com.backlogr.common;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CorsFilterTest {

    @Test
    void unsetAllowlistEchoesAnyOrigin() throws Exception {
        assertTrue(isAllowed(Optional.empty(), "https://anything.example"));
        assertTrue(isAllowed(Optional.of(List.of()), "https://anything.example"));
    }

    @Test
    void configuredAllowlistRejectsUnlistedOrigins() throws Exception {
        Optional<List<String>> origins = Optional.of(List.of("http://localhost:4200", "https://app.example"));

        assertTrue(isAllowed(origins, "http://localhost:4200"));
        assertTrue(isAllowed(origins, "https://app.example"));
        assertFalse(isAllowed(origins, "https://evil.example"));
        // Prefix matches must not pass — the comparison is exact.
        assertFalse(isAllowed(origins, "https://app.example.evil.com"));
    }

    private boolean isAllowed(Optional<List<String>> allowedOrigins, String origin) throws Exception {
        CorsFilter filter = new CorsFilter();
        filter.allowedOrigins = allowedOrigins;
        Method method = CorsFilter.class.getDeclaredMethod("isAllowed", String.class);
        method.setAccessible(true);
        return (boolean) method.invoke(filter, origin);
    }
}
