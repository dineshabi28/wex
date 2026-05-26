package com.example.sampleapplication.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Response payload representing a stored purchase transaction.
 */
public record PurchaseTransactionResponse(
    UUID id,
    String description,
    LocalDate transactionDate,
    BigDecimal amount
) {}
