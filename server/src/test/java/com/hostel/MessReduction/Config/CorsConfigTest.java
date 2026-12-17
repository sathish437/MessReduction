package com.hostel.MessReduction.Config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.DefaultCorsProcessor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CorsConfigTest {

    private final CorsConfigurationSource source = source();

    private static CorsConfigurationSource source() {
        CorsConfig config = new CorsConfig();
        ReflectionTestUtils.setField(config, "allowedOrigins", List.of("https://messreduction.gces.net.in"));
        return config.corsConfigurationSource();
    }

    /** What the browser does: the GCES Hostel page posts the sign-in form with its own Origin. */
    private boolean allowed(String method, String path, String origin) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.addHeader("Origin", origin);
        MockHttpServletResponse response = new MockHttpServletResponse();
        boolean ok = new DefaultCorsProcessor().processRequest(source.getCorsConfiguration(request), request, response);
        return ok && response.getStatus() != 403;
    }

    @Test
    @DisplayName("Sign-in forms from the GCES Hostel page are accepted whatever Origin the browser sends")
    void ssoFormsAcceptBrowserOrigins() throws Exception {
        for (String path : List.of("/api/auth/hostel-staff-sso", "/api/auth/hostel-sso")) {
            assertTrue(allowed("POST", path, "https://hostel-api.gces.net.in"), path);
            assertTrue(allowed("POST", path, "null"), path);
        }
    }

    @Test
    @DisplayName("Every other call still needs an allowed origin")
    void otherCallsStillChecked() throws Exception {
        assertFalse(allowed("POST", "/api/staff/login", "https://hostel-api.gces.net.in"));
        assertFalse(allowed("POST", "/api/auth/staff-sso-exchange", "null"));
        assertFalse(allowed("GET", "/api/auth/hostel-staff-sso", "https://evil.example"));
        assertTrue(allowed("POST", "/api/staff/login", "https://messreduction.gces.net.in"));
    }
}
