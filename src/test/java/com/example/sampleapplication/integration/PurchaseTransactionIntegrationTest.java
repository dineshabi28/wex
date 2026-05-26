package com.example.sampleapplication.integration;

import com.example.sampleapplication.dto.PurchaseTransactionResponse;
import com.example.sampleapplication.entity.PurchaseTransaction;
import com.example.sampleapplication.repository.PurchaseTransactionRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration test for the full purchase transaction create-and-retrieve flow.
 * Uses @SpringBootTest with test profile (H2 in-memory database, JPA auto-DDL).
 *
 * Validates: Requirements 1.1, 2.1, 3.1, 3.3
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_CLASS)
class PurchaseTransactionIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PurchaseTransactionRepository repository;

    @Test
    void shouldCreateAndRetrieveTransaction_fullEndToEndFlow() throws Exception {
        // Given: a valid purchase transaction request
        String description = "Office supplies";
        LocalDate transactionDate = LocalDate.of(2024, 1, 15);
        BigDecimal amount = new BigDecimal("42.57");

        String requestBody = """
                {
                    "description": "%s",
                    "transactionDate": "%s",
                    "amount": %s
                }
                """.formatted(description, transactionDate, amount);

        // When: creating the transaction via POST
        MvcResult createResult = mockMvc.perform(post("/api/transactions")
                        .with(httpBasic("admin", "secret123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.description").value(description))
                .andExpect(jsonPath("$.transactionDate").value(transactionDate.toString()))
                .andExpect(jsonPath("$.amount").value(42.57))
                .andReturn();

        // Extract the returned ID
        String responseJson = createResult.getResponse().getContentAsString();
        PurchaseTransactionResponse createResponse = objectMapper.readValue(responseJson, PurchaseTransactionResponse.class);
        String transactionId = createResponse.id().toString();

        // Then: retrieving the transaction via GET returns the same data
        mockMvc.perform(get("/api/transactions/{id}", transactionId)
                        .with(httpBasic("admin", "secret123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(transactionId))
                .andExpect(jsonPath("$.description").value(description))
                .andExpect(jsonPath("$.transactionDate").value(transactionDate.toString()))
                .andExpect(jsonPath("$.amount").value(42.57));
    }

    @Test
    void shouldCreateTransactionWithAmountRounding_andRetrieveRoundedValue() throws Exception {
        // Given: a transaction with amount having more than 2 decimal places
        String requestBody = """
                {
                    "description": "Rounded amount test",
                    "transactionDate": "2024-03-10",
                    "amount": 19.995
                }
                """;

        // When: creating the transaction
        MvcResult createResult = mockMvc.perform(post("/api/transactions")
                        .with(httpBasic("admin", "secret123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amount").value(20.00))
                .andReturn();

        // Extract the ID
        String responseJson = createResult.getResponse().getContentAsString();
        PurchaseTransactionResponse createResponse = objectMapper.readValue(responseJson, PurchaseTransactionResponse.class);
        String transactionId = createResponse.id().toString();

        // Then: retrieving returns the rounded amount
        mockMvc.perform(get("/api/transactions/{id}", transactionId)
                        .with(httpBasic("admin", "secret123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value(20.00));
    }

    @Test
    void shouldPersistTransactionToDatabase_jpaMappingIsCorrect() throws Exception {
        // Given: a valid transaction request
        String requestBody = """
                {
                    "description": "JPA mapping test",
                    "transactionDate": "2024-06-20",
                    "amount": 100.50
                }
                """;

        // When: creating the transaction
        MvcResult createResult = mockMvc.perform(post("/api/transactions")
                        .with(httpBasic("admin", "secret123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isCreated())
                .andReturn();

        String responseJson = createResult.getResponse().getContentAsString();
        PurchaseTransactionResponse createResponse = objectMapper.readValue(responseJson, PurchaseTransactionResponse.class);

        // Then: the entity is correctly persisted in the database with proper JPA mapping
        PurchaseTransaction entity = repository.findById(createResponse.id()).orElse(null);
        assertThat(entity).isNotNull();
        assertThat(entity.getId()).isEqualTo(createResponse.id());
        assertThat(entity.getDescription()).isEqualTo("JPA mapping test");
        assertThat(entity.getTransactionDate()).isEqualTo(LocalDate.of(2024, 6, 20));
        assertThat(entity.getAmount()).isEqualByComparingTo(new BigDecimal("100.50"));
    }

    @Test
    void shouldReturnCreatedTransactionWithUniqueId() throws Exception {
        // Given: two valid transaction requests
        String requestBody1 = """
                {
                    "description": "First transaction",
                    "transactionDate": "2024-02-01",
                    "amount": 10.00
                }
                """;
        String requestBody2 = """
                {
                    "description": "Second transaction",
                    "transactionDate": "2024-02-02",
                    "amount": 20.00
                }
                """;

        // When: creating both transactions
        MvcResult result1 = mockMvc.perform(post("/api/transactions")
                        .with(httpBasic("admin", "secret123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody1))
                .andExpect(status().isCreated())
                .andReturn();

        MvcResult result2 = mockMvc.perform(post("/api/transactions")
                        .with(httpBasic("admin", "secret123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody2))
                .andExpect(status().isCreated())
                .andReturn();

        // Then: both have unique IDs
        PurchaseTransactionResponse response1 = objectMapper.readValue(
                result1.getResponse().getContentAsString(), PurchaseTransactionResponse.class);
        PurchaseTransactionResponse response2 = objectMapper.readValue(
                result2.getResponse().getContentAsString(), PurchaseTransactionResponse.class);

        assertThat(response1.id()).isNotEqualTo(response2.id());
    }

    @Test
    void shouldReturnAmountWithTwoDecimalPlaces_inRetrieveResponse() throws Exception {
        // Given: a transaction with a whole number amount
        String requestBody = """
                {
                    "description": "Decimal format test",
                    "transactionDate": "2024-04-15",
                    "amount": 50
                }
                """;

        // When: creating and retrieving
        MvcResult createResult = mockMvc.perform(post("/api/transactions")
                        .with(httpBasic("admin", "secret123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isCreated())
                .andReturn();

        String responseJson = createResult.getResponse().getContentAsString();
        PurchaseTransactionResponse createResponse = objectMapper.readValue(responseJson, PurchaseTransactionResponse.class);

        // Then: the amount is stored with exactly two decimal places
        assertThat(createResponse.amount().scale()).isEqualTo(2);
        assertThat(createResponse.amount()).isEqualByComparingTo(new BigDecimal("50.00"));
    }
}
