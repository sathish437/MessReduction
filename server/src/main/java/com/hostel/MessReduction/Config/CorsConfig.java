package com.hostel.MessReduction.Config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

@Configuration
public class CorsConfig {

    /**
     * The sign-in forms the GCES Hostel server's page posts to when someone opens Mess
     * Reduction from the GCES Hostel app. They are page navigations, not script calls, and a
     * browser sends an Origin header with them (the GCES Hostel address, or "null" because that
     * page sends no referrer). They are protected by their signed, time-limited, single-use
     * fields and use no cookies, so the allowed-origins check does not apply to them; applied,
     * it refused every sign-in from a phone with "Invalid CORS request" (403).
     */
    static final Set<String> SSO_FORM_PATHS = Set.of("/api/auth/hostel-sso", "/api/auth/hostel-staff-sso");

    @org.springframework.beans.factory.annotation.Value("${allowed.origins:http://localhost:5173,http://localhost:5174,http://localhost:3000}")
    private List<String> allowedOrigins;

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(allowedOrigins);
        configuration.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(Arrays.asList("Authorization", "Content-Type", "Accept", "X-Requested-With", "Origin", "Last-Event-ID", "Cache-Control"));
        configuration.setExposedHeaders(Arrays.asList("Authorization", "Content-Type"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        // No configuration (null) means the request is not checked as a cross-origin call.
        return request -> "POST".equals(request.getMethod()) && SSO_FORM_PATHS.contains(request.getRequestURI())
                ? null
                : source.getCorsConfiguration(request);
    }
}
