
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
        this.retryWindow = retryWindow;
    }

    public Duration getExpiredKeyMetadataRetention() {
        return expiredKeyMetadataRetention;
    }

    public void setExpiredKeyMetadataRetention(Duration expiredKeyMetadataRetention) {
        this.expiredKeyMetadataRetention = expiredKeyMetadataRetention;
    }
}
