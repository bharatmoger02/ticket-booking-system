package com.bharat.ticketbook.config;

import com.bharat.ticketbook.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * Checks the URL rules in SecurityConfig for each role.
 * No controllers exist yet, so "allowed" shows up as 404 (security let it through)
 * and "blocked" as 401 (not logged in) or 403 (logged in, wrong role).
 */
@IntegrationTest
@AutoConfigureMockMvc
class SecurityRulesTest {

    @Autowired
    MockMvc mockMvc;

    private static RequestPostProcessor as(String role) {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    @Test
    void protectedEndpointWithoutTokenIs401() throws Exception {
        mockMvc.perform(get("/api/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", startsWith("Bearer")))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.detail").isNotEmpty());
    }

    @Test
    void malformedTokenIs401WithBody() throws Exception {
        mockMvc.perform(get("/api/users/me").header("Authorization", "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void publicEndpointNeedsNoToken() throws Exception {
        mockMvc.perform(get("/api/cities"))
                .andExpect(status().isOk());              // now a real endpoint
    }

    @Test
    void protectedEndpointWithTokenIsAllowed() throws Exception {
        mockMvc.perform(get("/api/nothing-here").with(as("CUSTOMER")))
                .andExpect(status().isNotFound());
    }

    @Test
    void customerCannotReachAdminEndpoints() throws Exception {
        mockMvc.perform(get("/api/admin/cities").with(as("CUSTOMER")))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.detail").value("You do not have permission to perform this action"));
    }

    @Test
    void adminCanReachAdminEndpoints() throws Exception {
        mockMvc.perform(get("/api/admin/nothing-here").with(as("ADMIN")))
                .andExpect(status().isNotFound());
    }

    @Test
    void customerCannotCheckIn() throws Exception {
        mockMvc.perform(post("/api/check-ins").with(as("CUSTOMER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void staffCanCheckIn() throws Exception {
        mockMvc.perform(post("/api/check-ins").with(as("STAFF"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"no-such-code\"}"))
                .andExpect(status().isNotFound());     // got past security; the code just doesn't exist
    }

    @Test
    void healthIsPublic() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void apiDocsArePublic() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/bookings']").exists());
    }
}