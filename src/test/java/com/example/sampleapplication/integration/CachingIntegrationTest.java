package com.example.sampleapplication.integration;

import com.example.sampleapplication.entity.PurchaseTransaction;
import com.example.sampleapplication.repository.PurchaseTransactionRepository;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration test verifying that exchange rate caching works correctly.
 * Overrides the test profile's spring.cache.type=none to enable Caffeine caching.
 * Uses MockWebServer to verify that cached responses bypass the Treasury API.
 */
@SpringBootTest(properties = {
    "spring.cache.type=caffeine",
    "spring.cache.caffeine.spec=maximumSize=100,expireAfterWrite=3600s",
    "spring.cache.cache-names=exchangeRates"
})
@ActiveProfiles("test")
@DirtiesContext
@AutoConfigureMockMvc
class CachingIntegrationTest {

    private static MockWebServer mockWebServer;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private PurchaseTransactionRepository transactionRepository;

    @BeforeAll
    static void startMockServer() throws IOException {
        mockWebServer = new MockWebServer();
        mockWebServer.start();
    }

    @AfterAll
    static void stopMockServer() throws IOException {
        mockWebServer.shutdown();
    }

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("treasury.api.base-url", () -> mockWebServer.url("/").toString());
    }

    @BeforeEach
    void setUp() {
        transactionRepository.deleteAll();
    }

    @Test
    void caching_secondCallWithSameKeyUsesCache_differentKeyMakesNewRequest() throws Exception {
        // Create a transaction in the database
        PurchaseTransaction transaction = new PurchaseTransaction(
                UUID.randomUUID(),
                "Cache test",
                LocalDate.of(2024, 6, 15),
                new BigDecimal("100.00")
        );
        transaction = transactionRepository.save(transaction);
        UUID transactionId = transaction.getId();

        // Enqueue response for first call (Canada-Dollar - cache miss)
        String canadaDollarResponse = """
                {
                  "data": [
                    {
                      "country_currency_desc": "Canada-Dollar",
                      "exchange_rate": "1.36",
                      "effective_date": "2024-06-10"
                    }
                  ]
                }
                """;
        mockWebServer.enqueue(new MockResponse()
                .setBody(canadaDollarResponse)
                .setHeader("Content-Type", "application/json"));

        // Enqueue response for third call (Japan-Yen - different cache key, cache miss)
        String japanYenResponse = """
                {
                  "data": [
                    {
                      "country_currency_desc": "Japan-Yen",
                      "exchange_rate": "157.50",
                      "effective_date": "2024-06-10"
                    }
                  ]
                }
                """;
        mockWebServer.enqueue(new MockResponse()
                .setBody(japanYenResponse)
                .setHeader("Content-Type", "application/json"));

        int initialRequestCount = mockWebServer.getRequestCount();

        // 1. First call - Canada-Dollar (cache miss, should hit Treasury API)
        mockMvc.perform(get("/api/transactions/{id}/conversion", transactionId)
                        .with(httpBasic("admin", "secret123"))
                        .param("currency", "Canada-Dollar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.targetCurrency").value("Canada-Dollar"))
                .andExpect(jsonPath("$.exchangeRate").value(1.36))
                .andExpect(jsonPath("$.convertedAmount").value(136.00));

        assertThat(mockWebServer.getRequestCount() - initialRequestCount)
                .as("First call should make exactly 1 HTTP request (cache miss)")
                .isEqualTo(1);

        // 2. Second call - same Canada-Dollar (cache hit, should NOT hit Treasury API)
        mockMvc.perform(get("/api/transactions/{id}/conversion", transactionId)
                        .with(httpBasic("admin", "secret123"))
                        .param("currency", "Canada-Dollar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.targetCurrency").value("Canada-Dollar"))
                .andExpect(jsonPath("$.exchangeRate").value(1.36))
                .andExpect(jsonPath("$.convertedAmount").value(136.00));

        assertThat(mockWebServer.getRequestCount() - initialRequestCount)
                .as("Second call with same currency should NOT make another HTTP request (cache hit)")
                .isEqualTo(1);

        // 3. Third call - Japan-Yen (different cache key, cache miss, should hit Treasury API)
        mockMvc.perform(get("/api/transactions/{id}/conversion", transactionId)
                        .with(httpBasic("admin", "secret123"))
                        .param("currency", "Japan-Yen"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.targetCurrency").value("Japan-Yen"))
                .andExpect(jsonPath("$.exchangeRate").value(157.50))
                .andExpect(jsonPath("$.convertedAmount").value(15750.00));

        assertThat(mockWebServer.getRequestCount() - initialRequestCount)
                .as("Third call with different currency should make a new HTTP request (cache miss)")
                .isEqualTo(2);
    }
}
