package com.example.sampleapplication.exception;

import com.example.sampleapplication.config.SecurityConfig;
import com.example.sampleapplication.controller.CurrencyConversionController;
import com.example.sampleapplication.controller.PurchaseTransactionController;
import com.example.sampleapplication.dto.ErrorResponse;
import com.example.sampleapplication.dto.PurchaseTransactionRequest;
import com.example.sampleapplication.service.CurrencyConversionService;
import com.example.sampleapplication.service.PurchaseTransactionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tests for GlobalExceptionHandler to cover uncovered exception paths.
 */
@WebMvcTest({PurchaseTransactionController.class, CurrencyConversionController.class})
@Import(SecurityConfig.class)
class GlobalExceptionHandlerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private PurchaseTransactionService service;

    @MockBean
    private CurrencyConversionService currencyConversionService;

    @Test
    void handleDatabaseError_returnsInternalServerError() throws Exception {
        when(service.createTransaction(any(PurchaseTransactionRequest.class)))
                .thenThrow(new DataAccessException("Connection refused") {});

        String requestBody = """
                {
                    "description": "Test item",
                    "transactionDate": "2024-01-15",
                    "amount": 10.00
                }
                """;

        mockMvc.perform(post("/api/transactions")
                        .with(httpBasic("admin", "secret123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("Transaction could not be persisted. Please try again later."))
                .andExpect(jsonPath("$.errors").isEmpty());
    }

    @Test
    void handleTypeMismatch_uuidType_returnsInvalidIdentifier() throws Exception {
        mockMvc.perform(get("/api/transactions/{id}", "not-a-uuid")
                        .with(httpBasic("admin", "secret123")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Transaction identifier format is invalid"));
    }

    @Test
    void handleTypeMismatch_nonUuidType_returnsInvalidParameter() {
        // Directly invoke the handler to cover the else branch (non-UUID type mismatch)
        // since all existing endpoints only use UUID path variables.
        GlobalExceptionHandler handler = new GlobalExceptionHandler();

        MethodArgumentTypeMismatchException ex = mock(MethodArgumentTypeMismatchException.class);
        when(ex.getRequiredType()).thenReturn((Class) Integer.class);
        when(ex.getName()).thenReturn("page");

        ResponseEntity<ErrorResponse> response = handler.handleTypeMismatch(ex);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().message()).isEqualTo("Invalid parameter: page");
    }

    @Test
    void handleInvalidUuid_returnsBadRequest() throws Exception {
        // Trigger InvalidUuidException through the service layer
        when(service.getTransaction(any(UUID.class)))
                .thenThrow(new InvalidUuidException("Transaction identifier format is invalid"));

        UUID id = UUID.randomUUID();
        mockMvc.perform(get("/api/transactions/{id}", id)
                        .with(httpBasic("admin", "secret123")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Transaction identifier format is invalid"))
                .andExpect(jsonPath("$.errors").isEmpty());
    }

    @Test
    void handleValidationErrors_multipleFieldErrors_returnsAllErrors() throws Exception {
        // Send a request missing multiple required fields to trigger multiple validation errors
        String requestBody = """
                {
                    "description": "",
                    "amount": -5.00
                }
                """;

        mockMvc.perform(post("/api/transactions")
                        .with(httpBasic("admin", "secret123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.errors").isArray())
                .andExpect(jsonPath("$.errors.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(2)));
    }

    @Test
    void handleExchangeRateNotFound_returnsBadRequest() throws Exception {
        UUID id = UUID.randomUUID();
        when(currencyConversionService.convert(any(UUID.class), any(String.class)))
                .thenThrow(new ExchangeRateNotFoundException("The purchase cannot be converted to the target currency"));

        mockMvc.perform(get("/api/transactions/{id}/conversion", id)
                        .with(httpBasic("admin", "secret123"))
                        .param("currency", "Unknown-Currency"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The purchase cannot be converted to the target currency"));
    }

    @Test
    void handleExchangeRateServiceError_returnsBadGateway() throws Exception {
        UUID id = UUID.randomUUID();
        when(currencyConversionService.convert(any(UUID.class), any(String.class)))
                .thenThrow(new ExchangeRateServiceException("Exchange rate service is currently unavailable"));

        mockMvc.perform(get("/api/transactions/{id}/conversion", id)
                        .with(httpBasic("admin", "secret123"))
                        .param("currency", "Canada-Dollar"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.message").value("Exchange rate service is currently unavailable"));
    }

    @Test
    void handleIllegalArgument_returnsBadRequest() throws Exception {
        when(service.createTransaction(any(PurchaseTransactionRequest.class)))
                .thenThrow(new IllegalArgumentException("Transaction date must not be in the future"));

        String requestBody = """
                {
                    "description": "Test item",
                    "transactionDate": "2024-01-15",
                    "amount": 10.00
                }
                """;

        mockMvc.perform(post("/api/transactions")
                        .with(httpBasic("admin", "secret123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Transaction date must not be in the future"));
    }

    @Test
    void handleHttpMessageNotReadable_returnsBadRequest() throws Exception {
        String malformedJson = "{ this is not valid json }";

        mockMvc.perform(post("/api/transactions")
                        .with(httpBasic("admin", "secret123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(malformedJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Malformed request body"));
    }
}
