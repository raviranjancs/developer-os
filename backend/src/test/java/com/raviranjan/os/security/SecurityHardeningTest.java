package com.raviranjan.os.security;

import com.raviranjan.os.config.SecurityConfig;
import com.raviranjan.os.controller.PublicProjectController;
import com.raviranjan.os.service.ProjectService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;

import jakarta.servlet.http.HttpServletRequest;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Phase 8: security headers on API responses + CORS wildcard policy. */
@WebMvcTest(PublicProjectController.class)
@AutoConfigureMockMvc
@Import(SecurityConfig.class)
class SecurityHardeningTest {

    @Autowired MockMvc mockMvc;
    @MockBean ProjectService projectService;
    @MockBean JwtTokenProvider jwtTokenProvider;
    @MockBean CustomUserDetailsService customUserDetailsService;
    @MockBean JwtAuthenticationFilter jwtAuthenticationFilter;

    @Test
    void apiResponsesCarrySecurityHeaders() throws Exception {
        doAnswer(inv -> {
            jakarta.servlet.FilterChain chain = inv.getArgument(2);
            chain.doFilter(inv.getArgument(0), inv.getArgument(1));
            return null;
        }).when(jwtAuthenticationFilter).doFilter(any(), any(), any());

        mockMvc.perform(get("/api/projects"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Security-Policy",
                        org.hamcrest.Matchers.containsString("default-src 'none'")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
                .andExpect(header().exists("Permissions-Policy"));
    }

    @Test
    void actuatorAndSwaggerAreNotPublic() throws Exception {
        doAnswer(inv -> {
            jakarta.servlet.FilterChain chain = inv.getArgument(2);
            chain.doFilter(inv.getArgument(0), inv.getArgument(1));
            return null;
        }).when(jwtAuthenticationFilter).doFilter(any(), any(), any());

        // No authentication: non-health actuator + swagger must not be permitAll.
        mockMvc.perform(get("/actuator/env")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/actuator/metrics")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/v3/api-docs")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/swagger-ui.html")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/super-admin/overview")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/me/analytics")).andExpect(status().isUnauthorized());
    }

    @Test
    void corsWildcardFailsFastInProdAndFallsBackOutsideProd() {
        Environment prod = mock(Environment.class);
        when(prod.getActiveProfiles()).thenReturn(new String[]{"prod"});
        SecurityConfig prodConfig = new SecurityConfig(
                mock(CustomUserDetailsService.class), mock(JwtAuthenticationFilter.class), prod);
        ReflectionTestUtils.setField(prodConfig, "corsAllowedOrigins", "*");
        assertThrows(IllegalStateException.class, prodConfig::corsConfigurationSource);
        ReflectionTestUtils.setField(prodConfig, "corsAllowedOrigins", "");
        assertThrows(IllegalStateException.class, prodConfig::corsConfigurationSource);
        ReflectionTestUtils.setField(prodConfig, "corsAllowedOrigins", "https://app.example.com");
        assertNotNull(prodConfig.corsConfigurationSource());

        Environment dev = mock(Environment.class);
        when(dev.getActiveProfiles()).thenReturn(new String[]{"dev"});
        SecurityConfig devConfig = new SecurityConfig(
                mock(CustomUserDetailsService.class), mock(JwtAuthenticationFilter.class), dev);
        ReflectionTestUtils.setField(devConfig, "corsAllowedOrigins", "*");
        CorsConfigurationSource source = devConfig.corsConfigurationSource();
        HttpServletRequest request = new org.springframework.mock.web.MockHttpServletRequest(
                "GET", "/api/projects");
        CorsConfiguration cors = source.getCorsConfiguration(request);
        assertNotNull(cors);
        assertFalse(cors.getAllowedOriginPatterns().contains("*"));
        assertFalse(cors.getAllowedHeaders().contains("*"));
    }
}
