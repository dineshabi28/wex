package com.example.sampleapplication.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Response payload representing a purchase transaction with its amount converted to a target currency.
 */
public record ConvertedTransactionResponse(
    UUID id,
    String description,
    LocalDate transactionDate,
    String originalCurrency,
    BigDecimal originalAmount,
    String targetCurrency,
    BigDecimal exchangeRate,
    BigDecimal convertedAmount
) {}
