package com.example.sampleapplication.controller;

import com.example.sampleapplication.config.SecurityConfig;
import com.example.sampleapplication.dto.PurchaseTransactionRequest;
import com.example.sampleapplication.entity.PurchaseTransaction;
import com.example.sampleapplication.service.PurchaseTransactionService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PurchaseTransactionController.class)
@Import(SecurityConfig.class)
class PurchaseTransactionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private PurchaseTransactionService service;

    @Test
    void createTransaction_validRequest_returns201() throws Exception {
        UUID id = UUID.randomUUID();
        PurchaseTransaction entity = new PurchaseTransaction(
                id, "Office supplies", LocalDate.of(2024, 1, 15), new BigDecimal("42.57"));

        when(service.createTransaction(any(PurchaseTransactionRequest.class))).thenReturn(entity);

        String requestBody = """
                {
                    "description": "Office supplies",
                    "transactionDate": "2024-01-15",
                    "amount": 42.567
                }
                """;

        mockMvc.perform(post("/api/transactions")
                        .with(httpBasic("admin", "secret123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.description").value("Office supplies"))
                .andExpect(jsonPath("$.transactionDate").value("2024-01-15"))
                .andExpect(jsonPath("$.amount").value(42.57));
    }

    @Test
    void createTransaction_missingDescription_returns400() throws Exception {
        String requestBody = """
                {
                    "transactionDate": "2024-01-15",
                    "amount": 42.57
                }
                """;

        mockMvc.perform(post("/api/transactions")
                        .with(httpBasic("admin", "secret123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.errors").isArray())
                .andExpect(jsonPath("$.errors[0].field").value("description"));
    }

    @Test
    void createTransaction_emptyDescription_returns400() throws Exception {
        String requestBody = """
                {
                    "description": "",
                    "transactionDate": "2024-01-15",
                    "amount": 42.57
                }
                """;

        mockMvc.perform(post("/api/transactions")
                        .with(httpBasic("admin", "secret123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.errors").isArray());
    }

    @Test
    void createTransaction_descriptionExceeds50Characters_returns400() throws Exception {
        String longDescription = "A".repeat(51);
        String requestBody = """
                {
                    "description": "%s",
                    "transactionDate": "2024-01-15",
                    "amount": 42.57
                }
                """.formatted(longDescription);

        mockMvc.perform(post("/api/transactions")
                        .with(httpBasic("admin", "secret123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.errors[?(@.field == 'description')]").exists());
    }

    @Test
    void createTransaction_missingTransactionDate_returns400() throws Exception {
        String requestBody = """
                {
                    "description": "Office supplies",
                    "amount": 42.57
                }
                """;

        mockMvc.perform(post("/api/transactions")
                        .with(httpBasic("admin", "secret123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.errors[?(@.field == 'transactionDate')]").exists());
    }

    @Test
    void createTransaction_invalidDateFormat_returns400() throws Exception {
        String requestBody = """
                {
                    "description": "Office supplies",
                    "transactionDate": "15-01-2024",
                    "amount": 42.57
                }
                """;

        mockMvc.perform(post("/api/transactions")
                        .with(httpBasic("admin", "secret123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest());
    }

    @Test
    void createTransaction_missingAmount_returns400() throws Exception {
        String requestBody = """
                {
                    "description": "Office supplies",
                    "transactionDate": "2024-01-15"
                }
                """;

        mockMvc.perform(post("/api/transactions")
                        .with(httpBasic("admin", "secret123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.errors[?(@.field == 'amount')]").exists());
    }

    @Test
    void createTransaction_zeroAmount_returns400() throws Exception {
        String requestBody = """
                {
                    "description": "Office supplies",
                    "transactionDate": "2024-01-15",
                    "amount": 0
                }
                """;

        mockMvc.perform(post("/api/transactions")
                        .with(httpBasic("admin", "secret123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.errors[?(@.field == 'amount')]").exists());
    }

    @Test
    void createTransaction_negativeAmount_returns400() throws Exception {
        String requestBody = """
                {
                    "description": "Office supplies",
                    "transactionDate": "2024-01-15",
                    "amount": -10.00
                }
                """;

        mockMvc.perform(post("/api/transactions")
                        .with(httpBasic("admin", "secret123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.errors[?(@.field == 'amount')]").exists());
    }

    @Test
    void createTransaction_amountExceedsMax_returns400() throws Exception {
        String requestBody = """
                {
                    "description": "Office supplies",
                    "transactionDate": "2024-01-15",
                    "amount": 1000000000.00
                }
                """;

        mockMvc.perform(post("/api/transactions")
                        .with(httpBasic("admin", "secret123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.errors[?(@.field == 'amount')]").exists());
    }

    @Test
    void getTransaction_existingId_returns200() throws Exception {
        UUID id = UUID.randomUUID();
        PurchaseTransaction entity = new PurchaseTransaction(
                id, "Office supplies", LocalDate.of(2024, 1, 15), new BigDecimal("42.57"));

        when(service.getTransaction(id)).thenReturn(Optional.of(entity));

        mockMvc.perform(get("/api/transactions/{id}", id)
                        .with(httpBasic("admin", "secret123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.description").value("Office supplies"))
                .andExpect(jsonPath("$.transactionDate").value("2024-01-15"))
                .andExpect(jsonPath("$.amount").value(42.57));
    }

    @Test
    void getTransaction_nonExistentId_returns404() throws Exception {
        UUID id = UUID.randomUUID();

        when(service.getTransaction(id)).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/transactions/{id}", id)
                        .with(httpBasic("admin", "secret123")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("No transaction found for identifier: " + id));
    }

    @Test
    void getTransaction_invalidUuidFormat_returns400() throws Exception {
        mockMvc.perform(get("/api/transactions/{id}", "not-a-valid-uuid")
                        .with(httpBasic("admin", "secret123")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Transaction identifier format is invalid"));
    }
}
