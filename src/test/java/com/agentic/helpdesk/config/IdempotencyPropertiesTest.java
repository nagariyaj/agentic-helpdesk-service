package com.agentic.helpdesk.config;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IdempotencyPropertiesTest {

    @Test
    void preservesDefaultDurations() {
        IdempotencyProperties properties = new IdempotencyProperties();

        assertThat(properties.getRetryWindow()).isEqualTo(Duration.ofHours(24));
        assertThat(properties.getExpiredKeyMetadataRetention())
                .isEqualTo(Duration.ofDays(30));
    }

    @Test
    void acceptsPositiveWholeSecondDurations() {
        IdempotencyProperties properties = new IdempotencyProperties();

        properties.setRetryWindow(Duration.ofSeconds(90));
        properties.setExpiredKeyMetadataRetention(Duration.ofSeconds(120));

        assertThat(properties.getRetryWindow()).isEqualTo(Duration.ofSeconds(90));
        assertThat(properties.getExpiredKeyMetadataRetention())
                .isEqualTo(Duration.ofSeconds(120));
    }

    @Test
    void rejectsFractionalRetryWindowAndNamesProperty() {
        IdempotencyProperties properties = new IdempotencyProperties();

        assertThatThrownBy(() -> properties.setRetryWindow(Duration.parse("PT1.5S")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("helpdesk.idempotency.retry-window")
                .hasMessageContaining("whole number of seconds");
    }

    @Test
    void rejectsFractionalMetadataRetentionAndNamesProperty() {
        IdempotencyProperties properties = new IdempotencyProperties();

        assertThatThrownBy(() ->
                properties.setExpiredKeyMetadataRetention(Duration.parse("PT1.5S"))
        )
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(
                        "helpdesk.idempotency.expired-key-metadata-retention"
                )
                .hasMessageContaining("whole number of seconds");
    }
}
