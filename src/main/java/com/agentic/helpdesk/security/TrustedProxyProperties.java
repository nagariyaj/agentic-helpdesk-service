package com.agentic.helpdesk.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@ConfigurationProperties(prefix = "helpdesk.security")
public class TrustedProxyProperties {

    private List<String> trustedProxies = new ArrayList<>();

    public List<String> getTrustedProxies() {
        return trustedProxies;
    }

    public void setTrustedProxies(List<String> trustedProxies) {
        this.trustedProxies = trustedProxies == null
            ? new ArrayList<>()
            : trustedProxies.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(proxy -> !proxy.isEmpty())
                .toList();
    }
}
