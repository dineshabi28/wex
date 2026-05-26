package com.example.sampleapplication.integration;

import com.example.sampleapplication.client.TreasuryApiClient;
import com.example.sampleapplication.dto.ExchangeRateRecord;
import com.example.sampleapplication.entity.PurchaseTransaction;
import com.example.sampleapplication.repository.PurchaseTransactionRepository;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Smoke tests that call the real Treasury API.
 * These tests are excluded from the default Maven test run.
 * Run with: mvn test -Psmoke
 *
 * Requirements: 1.1, 2.1, 2.2
 */
@Tag("smoke")
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TreasuryApiSmokeTest {

    @Autowired
    private TreasuryApiClient treasuryApiClient;

    @Autowired
    private PurchaseTransactionRepository repository;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void fetchExchangeRates_realApi_returnsValidData() {
        // Use a date range that should have data
        LocalDate toDate = LocalDate.now().minusMonths(1);
        LocalDate fromDate = toDate.minusMonths(6);

        List<ExchangeRateRecord> records = treasuryApiClient.fetchExchangeRates("Canada-Dollar", fromDate, toDate);

        assertThat(records).isNotEmpty();
        ExchangeRateRecord record = records.get(0);
        assertThat(record.countryCurrencyDesc()).isEqualTo("Canada-Dollar");
        assertThat(record.exchangeRate()).isGreaterThan(BigDecimal.ZERO);
        assertThat(record.effectiveDate()).isNotNull();
        assertThat(record.effectiveDate()).isAfterOrEqualTo(fromDate);
        assertThat(record.effectiveDate()).isBeforeOrEqualTo(toDate);
    }

    @Test
    void fullConversionEndpoint_realApi_returnsAllExpectedFields() throws Exception {
        // Create a transaction with a date that should have exchange rate data
        UUID id = UUID.randomUUID();
        LocalDate txnDate = LocalDate.now().minusMonths(2);
        PurchaseTransaction transaction = new PurchaseTransaction(
                id, "Smoke test purchase", txnDate, new BigDecimal("250.00"));
        repository.save(transaction);

        try {
            MvcResult result = mockMvc.perform(get("/api/transactions/{id}/conversion", id)
                            .param("currency", "Canada-Dollar"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(id.toString()))
                    .andExpect(jsonPath("$.description").value("Smoke test purchase"))
                    .andExpect(jsonPath("$.transactionDate").exists())
                    .andExpect(jsonPath("$.originalCurrency").value("USD"))
                    .andExpect(jsonPath("$.originalAmount").value(250.00))
                    .andExpect(jsonPath("$.targetCurrency").value("Canada-Dollar"))
                    .andExpect(jsonPath("$.exchangeRate").exists())
                    .andExpect(jsonPath("$.convertedAmount").exists())
                    .andReturn();

            // Additional assertions on the response content
            String responseBody = result.getResponse().getContentAsString();
            assertThat(responseBody).contains("\"exchangeRate\"");
            assertThat(responseBody).contains("\"convertedAmount\"");
        } finally {
            repository.deleteById(id);
        }
    }
}
