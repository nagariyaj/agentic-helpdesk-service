
package com.agentic.helpdesk.api.dto;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IdempotencyKeyParserTest {

    @Test
    void shouldParseValidUuid() {
        String value = "550e8400-e29b-41d4-a716-446655440000";

        UUID result = IdempotencyKeyParser.parse(value);

        assertThat(result).isEqualTo(UUID.fromString(value));
    }

    @Test
    void shouldRejectNullKey() {
        assertThatThrownBy(() -> IdempotencyKeyParser.parse(null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldRejectBlankKey() {
        assertThatThrownBy(() -> IdempotencyKeyParser.parse(" "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldRejectMalformedUuid() {
        assertThatThrownBy(() -> IdempotencyKeyParser.parse("not-a-valid-uuid"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldRejectNonCanonicalUuid() {
        assertThatThrownBy(() -> IdempotencyKeyParser.parse("1-1-1-1-1"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
