package com.agentic.helpdesk.ticket;

import com.agentic.helpdesk.api.dto.CreateTicketRequest;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;

public final class TicketPayloadHasher {

    private TicketPayloadHasher() {
    }

    public static String hash(CreateTicketRequest request) {
        Objects.requireNonNull(request, "Request must not be null");

        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");

            updateLengthPrefixed(digest, request.subject());
            updateLengthPrefixed(digest, request.description());
            updateLengthPrefixed(digest, request.category());
            updateLengthPrefixed(digest, request.priority());

            return HexFormat.of().formatHex(digest.digest());

        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(
                    "SHA-256 algorithm is unavailable", exception);
        }
    }

    private static void updateLengthPrefixed(
            MessageDigest digest, String value) {

        Objects.requireNonNull(value, "Payload fields must not be null");

        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);

        // Four-byte, big-endian length prefix.
        digest.update(ByteBuffer.allocate(Integer.BYTES)
                .putInt(bytes.length)
                .array());

        digest.update(bytes);
    }
}