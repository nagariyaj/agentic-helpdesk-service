
package com.agentic.helpdesk.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "helpdesk.idempotency")
public class IdempotencyProperties {

    private Duration retryWindow = Duration.ofHours(24);

    private Duration expiredKeyMetadataRetention = Duration.ofDays(30);

    public Duration getRetryWindow() {
        return retryWindow;
    }

    public void setRetryWindow(Duration retryWindow) {
        requirePositiveWholeSeconds(
                retryWindow,
                "helpdesk.idempotency.retry-window"
        );
        this.retryWindow = retryWindow;
    }

    public Duration getExpiredKeyMetadataRetention() {
        return expiredKeyMetadataRetention;
    }

    public void setExpiredKeyMetadataRetention(Duration expiredKeyMetadataRetention) {
        requirePositiveWholeSeconds(
                expiredKeyMetadataRetention,
                "helpdesk.idempotency.expired-key-metadata-retention"
        );
        this.expiredKeyMetadataRetention = expiredKeyMetadataRetention;
    }

    private static void requirePositiveWholeSeconds(
            Duration duration,
            String propertyName
    ) {
        if (duration == null
                || duration.isZero()
                || duration.isNegative()
                || duration.getNano() != 0) {
            throw new IllegalArgumentException(
                    propertyName + " must be a positive whole number of seconds"
            );
        }
    }
}
