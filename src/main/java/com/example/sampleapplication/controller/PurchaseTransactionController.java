package com.example.sampleapplication.controller;

import com.example.sampleapplication.dto.PurchaseTransactionRequest;
import com.example.sampleapplication.dto.PurchaseTransactionResponse;
import com.example.sampleapplication.entity.PurchaseTransaction;
import com.example.sampleapplication.exception.TransactionNotFoundException;
import com.example.sampleapplication.service.PurchaseTransactionService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * REST controller for managing purchase transactions.
 */
@RestController
@RequestMapping("/api/transactions")
public class PurchaseTransactionController {

    private static final Logger log = LoggerFactory.getLogger(PurchaseTransactionController.class);

    private final PurchaseTransactionService service;

    public PurchaseTransactionController(PurchaseTransactionService service) {
        this.service = service;
    }

    /** Creates a new purchase transaction from the given request. */
    @PostMapping
    public ResponseEntity<PurchaseTransactionResponse> createTransaction(
            @Valid @RequestBody PurchaseTransactionRequest request) {
        log.info("Received POST /api/transactions - description='{}', date={}, amount={}",
                request.description(), request.transactionDate(), request.amount());

        PurchaseTransaction transaction = service.createTransaction(request);
        PurchaseTransactionResponse response = new PurchaseTransactionResponse(
                transaction.getId(),
                transaction.getDescription(),
                transaction.getTransactionDate(),
                transaction.getAmount()
        );

        log.info("Transaction created successfully - id={}, amount={}", transaction.getId(), transaction.getAmount());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /** Retrieves a purchase transaction by its unique identifier. */
    @GetMapping("/{id}")
    public ResponseEntity<PurchaseTransactionResponse> getTransaction(@PathVariable UUID id) {
        log.info("Received GET /api/transactions/{}", id);

        PurchaseTransaction transaction = service.getTransaction(id)
                .orElseThrow(() -> {
                    log.warn("Transaction not found - id={}", id);
                    return new TransactionNotFoundException(
                            "No transaction found for identifier: " + id);
                });
        PurchaseTransactionResponse response = new PurchaseTransactionResponse(
                transaction.getId(),
                transaction.getDescription(),
                transaction.getTransactionDate(),
                transaction.getAmount()
        );

        log.info("Transaction retrieved successfully - id={}", id);
        return ResponseEntity.ok(response);
    }
}
