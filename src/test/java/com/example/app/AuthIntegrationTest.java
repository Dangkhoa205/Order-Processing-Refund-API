package com.example.app;

import com.example.app.support.AbstractIntegrationTest;
import com.example.app.user.Role;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.util.Map;

import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies the JWT login flow and that protected endpoints reject anonymous access.
 */
class AuthIntegrationTest extends AbstractIntegrationTest {

    @Test
    @DisplayName("Login returns a JWT for valid credentials")
    void loginSucceeds() throws Exception {
        createUser("alice", Role.USER);
        String body = objectMapper.writeValueAsString(
                Map.of("username", "alice", "password", "password123"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"));
    }

    @Test
    @DisplayName("Login with a wrong password returns 401")
    void loginWithBadPasswordFails() throws Exception {
        createUser("alice", Role.USER);
        String body = objectMapper.writeValueAsString(
                Map.of("username", "alice", "password", "wrong-password"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("An anonymous request to a protected endpoint returns 401")
    void anonymousRequestRejected() throws Exception {
        mockMvc.perform(get("/api/v1/orders"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("A token issued for the current user authorizes protected calls")
    void validTokenAuthorizes() throws Exception {
        var user = createUser("alice", Role.USER);
        mockMvc.perform(get("/api/v1/orders")
                        .header(AUTHORIZATION, bearerFor(user)))
                .andExpect(status().isOk());
    }
}
