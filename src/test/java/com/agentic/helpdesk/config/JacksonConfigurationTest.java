
package com.agentic.helpdesk.config;

import com.agentic.helpdesk.integration.PostgreSqlIntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

class JacksonConfigurationTest extends PostgreSqlIntegrationTestBase {

    @Autowired
    private JsonMapper jsonMapper;

    @Test
    void shouldRejectUnknownJsonProperties() {
        assertThat(
                jsonMapper.isEnabled(
                        DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES
                )
        ).isTrue();
    }
}
