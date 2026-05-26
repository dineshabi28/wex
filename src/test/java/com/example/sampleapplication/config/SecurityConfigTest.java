package com.example.sampleapplication.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tests for SecurityConfig to verify authentication and authorization rules.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityConfigTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void apiEndpoint_withoutCredentials_returns401() throws Exception {
        mockMvc.perform(post("/api/transactions")
                        .contentType("application/json")
                        .content("{\"description\":\"Test\",\"transactionDate\":\"2024-01-15\",\"amount\":10.00}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void apiEndpoint_withValidCredentials_returnsSuccess() throws Exception {
        mockMvc.perform(post("/api/transactions")
                        .with(httpBasic("admin", "secret123"))
                        .contentType("application/json")
                        .content("{\"description\":\"Test\",\"transactionDate\":\"2024-01-15\",\"amount\":10.00}"))
                .andExpect(status().isCreated());
    }

    @Test
    void apiEndpoint_withWrongCredentials_returns401() throws Exception {
        mockMvc.perform(post("/api/transactions")
                        .with(httpBasic("admin", "wrongpassword"))
                        .contentType("application/json")
                        .content("{\"description\":\"Test\",\"transactionDate\":\"2024-01-15\",\"amount\":10.00}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void actuatorHealth_withoutCredentials_returns200() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk());
    }

    @Test
    void swaggerUi_withoutCredentials_returnsSuccessOrRedirect() throws Exception {
        mockMvc.perform(get("/swagger-ui.html"))
                .andExpect(status().is3xxRedirection());
    }
}
