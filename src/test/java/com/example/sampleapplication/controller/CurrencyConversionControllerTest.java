package com.example.sampleapplication.controller;

import com.example.sampleapplication.config.SecurityConfig;
import com.example.sampleapplication.dto.ConvertedTransactionResponse;
import com.example.sampleapplication.exception.ExchangeRateNotFoundException;
import com.example.sampleapplication.exception.ExchangeRateServiceException;
import com.example.sampleapplication.exception.TransactionNotFoundException;
import com.example.sampleapplication.service.CurrencyConversionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Unit tests for CurrencyConversionController using MockMvc with mocked service.
 *
 * Requirements: 1.1, 4.2, 4.3
 */
@WebMvcTest(CurrencyConversionController.class)
@Import(SecurityConfig.class)
class CurrencyConversionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private CurrencyConversionService currencyConversionService;

    @Test
    void successfulConversion_returnsCorrectJsonStructure() throws Exception {
        UUID id = UUID.fromString("a1b2c3d4-e5f6-7890-abcd-ef1234567890");
        ConvertedTransactionResponse response = new ConvertedTransactionResponse(
                id,
                "Office supplies",
                LocalDate.of(2024, 6, 15),
                "USD",
                new BigDecimal("100.00"),
                "Canada-Dollar",
                new BigDecimal("1.440"),
                new BigDecimal("144.00")
        );

        when(currencyConversionService.convert(eq(id), eq("Canada-Dollar"))).thenReturn(response);

        mockMvc.perform(get("/api/transactions/{id}/conversion", id)
                        .with(httpBasic("admin", "secret123"))
                        .param("currency", "Canada-Dollar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.description").value("Office supplies"))
                .andExpect(jsonPath("$.transactionDate").value("2024-06-15"))
                .andExpect(jsonPath("$.originalCurrency").value("USD"))
                .andExpect(jsonPath("$.originalAmount").value(100.00))
                .andExpect(jsonPath("$.targetCurrency").value("Canada-Dollar"))
                .andExpect(jsonPath("$.exchangeRate").value(1.440))
                .andExpect(jsonPath("$.convertedAmount").value(144.00));
    }

    @Test
    void missingCurrencyParameter_returns400() throws Exception {
        UUID id = UUID.randomUUID();

        mockMvc.perform(get("/api/transactions/{id}/conversion", id)
                        .with(httpBasic("admin", "secret123")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void emptyCurrencyParameter_returns400() throws Exception {
        UUID id = UUID.randomUUID();

        mockMvc.perform(get("/api/transactions/{id}/conversion", id)
                        .with(httpBasic("admin", "secret123"))
                        .param("currency", "   "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Country-currency is required"));
    }

    @Test
    void transactionNotFound_returns404() throws Exception {
        UUID id = UUID.randomUUID();

        when(currencyConversionService.convert(eq(id), any()))
                .thenThrow(new TransactionNotFoundException("No transaction found for identifier: " + id));

        mockMvc.perform(get("/api/transactions/{id}/conversion", id)
                        .with(httpBasic("admin", "secret123"))
                        .param("currency", "Canada-Dollar"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("No transaction found for identifier: " + id));
    }

    @Test
    void exchangeRateNotFound_returns400() throws Exception {
        UUID id = UUID.randomUUID();

        when(currencyConversionService.convert(eq(id), any()))
                .thenThrow(new ExchangeRateNotFoundException("The purchase cannot be converted to the target currency"));

        mockMvc.perform(get("/api/transactions/{id}/conversion", id)
                        .with(httpBasic("admin", "secret123"))
                        .param("currency", "Unknown-Currency"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The purchase cannot be converted to the target currency"));
    }

    @Test
    void exchangeRateServiceError_returns502() throws Exception {
        UUID id = UUID.randomUUID();

        when(currencyConversionService.convert(eq(id), any()))
                .thenThrow(new ExchangeRateServiceException("Exchange rate service is currently unavailable"));

        mockMvc.perform(get("/api/transactions/{id}/conversion", id)
                        .with(httpBasic("admin", "secret123"))
                        .param("currency", "Canada-Dollar"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.message").value("Exchange rate service is currently unavailable"));
    }

    @Test
    void invalidUuidFormat_returns400() throws Exception {
        mockMvc.perform(get("/api/transactions/{id}/conversion", "not-a-valid-uuid")
                        .with(httpBasic("admin", "secret123"))
                        .param("currency", "Canada-Dollar"))
                .andExpect(status().isBadRequest());
    }
}
