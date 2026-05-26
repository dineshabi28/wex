package com.example.sampleapplication.service;

import com.example.sampleapplication.dto.PurchaseTransactionRequest;
import com.example.sampleapplication.entity.PurchaseTransaction;
import com.example.sampleapplication.repository.PurchaseTransactionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

/**
 * Service responsible for creating and retrieving purchase transactions.
 */
@Service
public class PurchaseTransactionService {

    private static final Logger log = LoggerFactory.getLogger(PurchaseTransactionService.class);

    private final PurchaseTransactionRepository repository;

    public PurchaseTransactionService(PurchaseTransactionRepository repository) {
        this.repository = repository;
    }

    /**
     * Creates a new purchase transaction after validating and rounding the amount.
     */
    @Transactional
    public PurchaseTransaction createTransaction(PurchaseTransactionRequest request) {
        String trimmedDescription = request.description().trim();

        log.info("Validating transaction - description='{}', date={}, amount={}",
                trimmedDescription, request.transactionDate(), request.amount());

        validateDescription(trimmedDescription);
        validateTransactionDate(request.transactionDate());
        validateAmount(request.amount());

        BigDecimal roundedAmount = request.amount().setScale(2, RoundingMode.HALF_UP);
        if (roundedAmount.compareTo(request.amount()) != 0) {
            log.info("Amount rounded from {} to {}", request.amount(), roundedAmount);
        }

        UUID id = UUID.randomUUID();

        PurchaseTransaction transaction = new PurchaseTransaction(
                id,
                trimmedDescription,
                request.transactionDate(),
                roundedAmount
        );

        log.info("Persisting transaction - id={}", id);
        PurchaseTransaction saved = repository.save(transaction);
        log.info("Transaction persisted successfully - id={}", saved.getId());

        return saved;
    }

    /**
     * Retrieves a purchase transaction by its unique identifier.
     */
    @Transactional(readOnly = true)
    public Optional<PurchaseTransaction> getTransaction(UUID id) {
        log.info("Retrieving transaction - id={}", id);
        Optional<PurchaseTransaction> result = repository.findById(id);
        if (result.isEmpty()) {
            log.warn("Transaction not found in database - id={}", id);
        }
        return result;
    }

    private void validateDescription(String description) {
        if (description == null || description.isBlank()) {
            throw new IllegalArgumentException("Description is required and must contain at least one non-whitespace character");
        }
        if (description.length() > 50) {
            throw new IllegalArgumentException("Description must not exceed 50 characters");
        }
    }

    private void validateTransactionDate(LocalDate transactionDate) {
        if (transactionDate == null) {
            throw new IllegalArgumentException("Transaction date is required");
        }
        if (transactionDate.isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("Transaction date must not be in the future");
        }
    }

    private void validateAmount(BigDecimal amount) {
        if (amount == null) {
            throw new IllegalArgumentException("Purchase amount is required");
        }
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Amount must be a positive value");
        }
        if (amount.compareTo(new BigDecimal("999999999.99")) > 0) {
            throw new IllegalArgumentException("Amount must not exceed 999,999,999.99");
        }
    }
}
