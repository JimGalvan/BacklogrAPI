package com.backlogr.intelligence.cache;

import jakarta.enterprise.context.ApplicationScoped;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class InsightCacheKeyFactory {

    public String create(
            String operation,
            UUID workspaceId,
            UUID ticketId,
            List<String> fingerprintParts) {
        return "%s:%s:%s:%s:%s".formatted(
                InsightCacheConstants.KEY_NAMESPACE,
                workspaceId,
                ticketId,
                operation,
                fingerprint(fingerprintParts));
    }

    String fingerprint(List<String> parts) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (String part : parts) {
                byte[] bytes = (part == null ? "<null>" : part).getBytes(StandardCharsets.UTF_8);
                digest.update(ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array());
                digest.update(bytes);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }
}
