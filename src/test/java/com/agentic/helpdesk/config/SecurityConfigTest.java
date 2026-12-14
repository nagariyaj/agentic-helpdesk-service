package com.agentic.helpdesk.config;

import com.agentic.helpdesk.HomeController;
import com.agentic.helpdesk.security.HelpdeskUserDetailsService;
import com.agentic.helpdesk.security.PlainHttpProtocolFilter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
    controllers = HomeController.class,
    properties = "helpdesk.security.trusted-proxies=127.0.0.1,10.0.0.0/8"
)
@Import(SecurityConfig.class)
class SecurityConfigTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private FilterChainProxy filterChainProxy;

    @MockitoBean
    private HelpdeskUserDetailsService userDetailsService;

    @Test
    void requiresAuthentication() throws Exception {
        mockMvc.perform(get("/").secure(true))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsInvalidPassword() throws Exception {
        when(userDetailsService.loadUserByUsername("jane")).thenReturn(
            User.withUsername("jane")
                .password(passwordEncoder.encode("password"))
                .authorities("ROLE_EMPLOYEE")
                .build()
        );

        mockMvc.perform(get("/").secure(true).with(httpBasic("jane", "wrong-password")))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.timestamp").exists())
            .andExpect(jsonPath("$.status").value(401))
            .andExpect(jsonPath("$.error").value("Unauthorized"))
            .andExpect(jsonPath("$.message").value("Authentication is required"))
            .andExpect(jsonPath("$.path").value("/"))
            .andExpect(jsonPath("$.fieldErrors").isArray());
    }

    @Test
    void acceptsValidCredentialsForSupportedRole() throws Exception {
        when(userDetailsService.loadUserByUsername("jane")).thenReturn(
            User.withUsername("jane")
                .password(passwordEncoder.encode("password"))
                .authorities("ROLE_EMPLOYEE")
                .build()
        );

        mockMvc.perform(get("/").secure(true).with(httpBasic("jane", "password")))
            .andExpect(status().isOk());
    }

    @Test
    void acceptsSupportEngineerRole() throws Exception {
        when(userDetailsService.loadUserByUsername("jane")).thenReturn(
            User.withUsername("jane")
                .password(passwordEncoder.encode("password"))
                .authorities("ROLE_SUPPORT_ENGINEER")
                .build()
        );

        mockMvc.perform(get("/").secure(true).with(httpBasic("jane", "password")))
            .andExpect(status().isOk());
    }

    @Test
    void rejectsDisabledEmployee() throws Exception {
        when(userDetailsService.loadUserByUsername("jane")).thenReturn(
            User.withUsername("jane")
                .password(passwordEncoder.encode("password"))
                .authorities("ROLE_EMPLOYEE")
                .disabled(true)
                .build()
        );

        mockMvc.perform(get("/").secure(true).with(httpBasic("jane", "password")))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void doesNotCreateAnHttpSession() throws Exception {
        when(userDetailsService.loadUserByUsername("jane")).thenReturn(
            User.withUsername("jane")
                .password(passwordEncoder.encode("password"))
                .authorities("ROLE_EMPLOYEE")
                .build()
        );

        MvcResult result = mockMvc.perform(get("/").secure(true).with(httpBasic("jane", "password")))
            .andExpect(status().isOk())
            .andReturn();

        assertThat(result.getRequest().getSession(false)).isNull();
    }

    @Test
    void rejectsAuthenticatedUserWithUnsupportedRole() throws Exception {
        when(userDetailsService.loadUserByUsername("jane")).thenReturn(
            User.withUsername("jane")
                .password(passwordEncoder.encode("password"))
                .authorities("ROLE_ADMIN")
                .build()
        );

        mockMvc.perform(get("/").secure(true).with(httpBasic("jane", "password")))
            .andExpect(status().isForbidden())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.timestamp").exists())
            .andExpect(jsonPath("$.status").value(403))
            .andExpect(jsonPath("$.error").value("Forbidden"))
            .andExpect(jsonPath("$.message").value("Access is denied"))
            .andExpect(jsonPath("$.path").value("/"))
            .andExpect(jsonPath("$.fieldErrors").isArray());
    }

    @Test
    void protocolFilterRunsBeforeBasicAuthenticationFilter() {
        List<jakarta.servlet.Filter> filters = filterChainProxy.getFilters("/");

        assertThat(filters).isNotNull();
        assertThat(indexOf(filters, PlainHttpProtocolFilter.class))
            .isLessThan(indexOf(filters, BasicAuthenticationFilter.class));
    }

    @Test
    void rejectsPlainHttpBeforeProcessingBasicCredentials() throws Exception {
        mockMvc.perform(get("/")
                .header("Authorization", "Basic amFuZTpwYXNzd29yZA=="))
            .andExpect(status().isUpgradeRequired())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.timestamp").exists())
            .andExpect(jsonPath("$.status").value(426))
            .andExpect(jsonPath("$.error").value("Upgrade Required"))
            .andExpect(jsonPath("$.message").value("HTTPS is required"))
            .andExpect(jsonPath("$.path").value("/"))
            .andExpect(jsonPath("$.fieldErrors").isArray());

        verifyNoInteractions(userDetailsService);
    }

    @Test
    void enforcesHttpsForActuatorHealth() throws Exception {
        mockMvc.perform(get("/actuator/health"))
            .andExpect(status().isUpgradeRequired())
            .andExpect(jsonPath("$.status").value(426));
    }

    @Test
    void acceptsDirectHttps() throws Exception {
        mockMvc.perform(get("/").secure(true))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void acceptsHttpsForwardedByTrustedProxy() throws Exception {
        mockMvc.perform(get("/")
                .with(request -> {
                    request.setRemoteAddr("127.0.0.1");
                    return request;
                })
                .header("X-Forwarded-Proto", "https"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void acceptsCidrConfiguredTrustedProxy() throws Exception {
        mockMvc.perform(get("/")
                .with(request -> {
                    request.setRemoteAddr("10.2.3.4");
                    return request;
                })
                .header("X-Forwarded-Proto", "https"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsHttpForwardedByTrustedProxyWith426() throws Exception {
        mockMvc.perform(get("/")
                .with(request -> {
                    request.setRemoteAddr("127.0.0.1");
                    return request;
                })
                .header("X-Forwarded-Proto", "http"))
            .andExpect(status().isUpgradeRequired())
            .andExpect(jsonPath("$.status").value(426));
    }

    @Test
    void rejectsForwardedHttpsClaimFromUntrustedPeer() throws Exception {
        mockMvc.perform(get("/")
                .with(request -> {
                    request.setRemoteAddr("192.0.2.10");
                    return request;
                })
                .header("X-Forwarded-Proto", "https"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void rejectsDuplicateForwardedProtoHeaders() throws Exception {
        mockMvc.perform(get("/")
                .with(request -> {
                    request.setRemoteAddr("127.0.0.1");
                    return request;
                })
                .header("X-Forwarded-Proto", "https", "http"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void rejectsCommaSeparatedForwardedProtoValues() throws Exception {
        mockMvc.perform(get("/")
                .with(request -> {
                    request.setRemoteAddr("127.0.0.1");
                    return request;
                })
                .header("X-Forwarded-Proto", "https,http"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void rejectsMalformedForwardedProtoValue() throws Exception {
        mockMvc.perform(get("/")
                .with(request -> {
                    request.setRemoteAddr("127.0.0.1");
                    return request;
                })
                .header("X-Forwarded-Proto", "ftp"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void rejectsConflictingForwardedProtoAndDirectTls() throws Exception {
        mockMvc.perform(get("/")
                .secure(true)
                .with(request -> {
                    request.setRemoteAddr("127.0.0.1");
                    return request;
                })
                .header("X-Forwarded-Proto", "http"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void rejectsAlternativeForwardedProtocolHeader() throws Exception {
        mockMvc.perform(get("/")
                .with(request -> {
                    request.setRemoteAddr("127.0.0.1");
                    return request;
                })
                .header("X-Forwarded-Proto", "https")
                .header("Forwarded", "proto=http"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400));
    }

    private static int indexOf(List<jakarta.servlet.Filter> filters, Class<?> filterType) {
        for (int index = 0; index < filters.size(); index++) {
            if (filterType.isInstance(filters.get(index))) {
                return index;
            }
        }
        return Integer.MAX_VALUE;
    }
}
