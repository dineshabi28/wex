package com.example.sampleapplication.service;

import com.example.sampleapplication.client.TreasuryApiClient;
import com.example.sampleapplication.dto.ConvertedTransactionResponse;
import com.example.sampleapplication.dto.ExchangeRateRecord;
import com.example.sampleapplication.entity.PurchaseTransaction;
import com.example.sampleapplication.exception.ExchangeRateNotFoundException;
import com.example.sampleapplication.exception.TransactionNotFoundException;
import com.example.sampleapplication.repository.PurchaseTransactionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Service that converts purchase transaction amounts to a target currency using Treasury exchange rates.
 */
@Service
public class CurrencyConversionService {

    private static final Logger log = LoggerFactory.getLogger(CurrencyConversionService.class);

    private final PurchaseTransactionRepository transactionRepository;
    private final TreasuryApiClient treasuryApiClient;

    public CurrencyConversionService(PurchaseTransactionRepository transactionRepository,
                                     TreasuryApiClient treasuryApiClient) {
        this.transactionRepository = transactionRepository;
        this.treasuryApiClient = treasuryApiClient;
    }

    /**
     * Converts a stored transaction's amount to the specified target currency.
     */
    @Transactional(readOnly = true)
    public ConvertedTransactionResponse convert(UUID transactionId, String countryCurrency) {
        log.info("Converting transaction {} to currency '{}'", transactionId, countryCurrency);

        PurchaseTransaction transaction = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new TransactionNotFoundException(
                        "No transaction found for identifier: " + transactionId));

        LocalDate transactionDate = transaction.getTransactionDate();
        LocalDate fromDate = transactionDate.minusMonths(6);
        LocalDate toDate = transactionDate;

        List<ExchangeRateRecord> rates = treasuryApiClient.fetchExchangeRates(countryCurrency, fromDate, toDate);

        if (rates == null || rates.isEmpty()) {
            log.warn("No exchange rates returned for currency '{}' within date window [{}, {}]",
                    countryCurrency, fromDate, toDate);
            throw new ExchangeRateNotFoundException(
                    "The purchase cannot be converted to the target currency");
        }

        ExchangeRateRecord selectedRate = selectRate(rates, transactionDate);
        BigDecimal convertedAmount = calculateConvertedAmount(transaction.getAmount(), selectedRate.exchangeRate());

        log.info("Conversion complete - id={}, rate={}, convertedAmount={}",
                transactionId, selectedRate.exchangeRate(), convertedAmount);

        return new ConvertedTransactionResponse(
                transaction.getId(),
                transaction.getDescription(),
                transaction.getTransactionDate(),
                "USD",
                transaction.getAmount(),
                countryCurrency,
                selectedRate.exchangeRate(),
                convertedAmount
        );
    }

    public BigDecimal calculateConvertedAmount(BigDecimal originalAmount, BigDecimal exchangeRate) {
        return originalAmount.multiply(exchangeRate).setScale(2, RoundingMode.HALF_UP);
    }

    public ExchangeRateRecord selectRate(List<ExchangeRateRecord> rates, LocalDate transactionDate) {
        log.info("Selecting rate from {} candidates for transaction date {}", rates.size(), transactionDate);

        LocalDate windowStart = transactionDate.minusMonths(6);

        return rates.stream()
                .filter(rate -> !rate.effectiveDate().isBefore(windowStart)
                        && !rate.effectiveDate().isAfter(transactionDate))
                .max((r1, r2) -> r1.effectiveDate().compareTo(r2.effectiveDate()))
                .orElseThrow(() -> {
                    log.warn("No exchange rate found within 6-month window for transaction date {}", transactionDate);
                    return new ExchangeRateNotFoundException(
                            "The purchase cannot be converted to the target currency");
                });
    }
}
