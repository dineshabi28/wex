package com.example.sampleapplication.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Request payload for creating a new purchase transaction.
 */
public record PurchaseTransactionRequest(
    @NotBlank(message = "Description is required")
    @Size(max = 50, message = "Description must not exceed 50 characters")
    String description,

    @NotNull(message = "Transaction date is required")
    LocalDate transactionDate,

    @NotNull(message = "Purchase amount is required")
    @DecimalMin(value = "0.01", message = "Amount must be a positive value")
    @DecimalMax(value = "999999999.99", message = "Amount must not exceed 999,999,999.99")
    BigDecimal amount
) {}
