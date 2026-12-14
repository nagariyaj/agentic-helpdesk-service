
package com.agentic.helpdesk.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class JacksonConfigurationTest {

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
