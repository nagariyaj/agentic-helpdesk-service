package com.agentic.helpdesk.config;

import com.agentic.helpdesk.security.HelpdeskUserDetailsService;
import com.agentic.helpdesk.security.JsonAccessDeniedHandler;
import com.agentic.helpdesk.security.JsonAuthenticationEntryPoint;
import com.agentic.helpdesk.security.JsonSecurityResponseWriter;
import com.agentic.helpdesk.security.PlainHttpProtocolFilter;
import com.agentic.helpdesk.security.TrustedProxyProperties;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import com.agentic.helpdesk.config.IdempotencyProperties;

@Configuration
@EnableConfigurationProperties({
        TrustedProxyProperties.class,
        IdempotencyProperties.class
})
public class SecurityConfig {

    private static final String[] SUPPORTED_AUTHORITIES = {
        "ROLE_EMPLOYEE",
        "ROLE_SUPPORT_ENGINEER"
    };

    @Bean
    SecurityFilterChain securityFilterChain(
        HttpSecurity http,
        HelpdeskUserDetailsService userDetailsService,
        PasswordEncoder passwordEncoder,
        JsonAuthenticationEntryPoint authenticationEntryPoint,
        JsonAccessDeniedHandler accessDeniedHandler,
        PlainHttpProtocolFilter plainHttpProtocolFilter
    ) throws Exception {
        DaoAuthenticationProvider authenticationProvider =
            new DaoAuthenticationProvider(userDetailsService);
        authenticationProvider.setPasswordEncoder(passwordEncoder);

        return http
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authenticationProvider(authenticationProvider)
            .exceptionHandling(exceptions -> exceptions
                .authenticationEntryPoint(authenticationEntryPoint)
                .accessDeniedHandler(accessDeniedHandler))
            .authorizeHttpRequests(authorize -> authorize
                .anyRequest().hasAnyAuthority(SUPPORTED_AUTHORITIES))
            .httpBasic(basic -> basic.authenticationEntryPoint(authenticationEntryPoint))
            .addFilterBefore(plainHttpProtocolFilter, BasicAuthenticationFilter.class)
            .build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    JsonSecurityResponseWriter jsonSecurityResponseWriter(JsonMapper jsonMapper) {
        return new JsonSecurityResponseWriter(jsonMapper);
    }

    @Bean
    JsonAuthenticationEntryPoint jsonAuthenticationEntryPoint(
        JsonSecurityResponseWriter responseWriter
    ) {
        return new JsonAuthenticationEntryPoint(responseWriter);
    }

    @Bean
    JsonAccessDeniedHandler jsonAccessDeniedHandler(JsonSecurityResponseWriter responseWriter) {
        return new JsonAccessDeniedHandler(responseWriter);
    }

    @Bean
    PlainHttpProtocolFilter plainHttpProtocolFilter(
        TrustedProxyProperties trustedProxyProperties,
        JsonSecurityResponseWriter responseWriter
    ) {
        return new PlainHttpProtocolFilter(trustedProxyProperties, responseWriter);
    }

    @Bean
    FilterRegistrationBean<PlainHttpProtocolFilter> plainHttpProtocolFilterRegistration(
        PlainHttpProtocolFilter plainHttpProtocolFilter
    ) {
        FilterRegistrationBean<PlainHttpProtocolFilter> registration =
            new FilterRegistrationBean<>(plainHttpProtocolFilter);
        registration.setEnabled(false);
        return registration;
    }
}
