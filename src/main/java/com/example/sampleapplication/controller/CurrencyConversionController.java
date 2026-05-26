package com.example.sampleapplication.controller;

import com.example.sampleapplication.dto.ConvertedTransactionResponse;
import com.example.sampleapplication.service.CurrencyConversionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * REST controller for retrieving purchase transactions converted to a target currency.
 */
@RestController
@RequestMapping("/api/transactions")
public class CurrencyConversionController {

    private static final Logger log = LoggerFactory.getLogger(CurrencyConversionController.class);

    private final CurrencyConversionService currencyConversionService;

    public CurrencyConversionController(CurrencyConversionService currencyConversionService) {
        this.currencyConversionService = currencyConversionService;
    }

    /** Retrieves a transaction with its amount converted to the specified target currency. */
    @GetMapping("/{id}/conversion")
    public ResponseEntity<ConvertedTransactionResponse> getConvertedTransaction(
            @PathVariable UUID id,
            @RequestParam("currency") String currency) {

        if (currency == null || currency.isBlank()) {
            throw new IllegalArgumentException("Country-currency is required");
        }

        log.info("Received GET /api/transactions/{}/conversion?currency={}", id, currency);

        ConvertedTransactionResponse response = currencyConversionService.convert(id, currency);
        return ResponseEntity.ok(response);
    }
}
