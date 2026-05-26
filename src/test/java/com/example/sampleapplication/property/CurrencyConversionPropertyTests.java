package com.example.sampleapplication.property;

import com.example.sampleapplication.dto.ExchangeRateRecord;
import com.example.sampleapplication.exception.ExchangeRateNotFoundException;
import com.example.sampleapplication.repository.PurchaseTransactionRepository;
import com.example.sampleapplication.service.CurrencyConversionService;
import net.jqwik.api.*;
import net.jqwik.api.Combinators;
import net.jqwik.spring.JqwikSpringSupport;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Property-based tests for Currency Conversion feature.
 */
@JqwikSpringSupport
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CurrencyConversionPropertyTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private PurchaseTransactionRepository repository;

    private final CurrencyConversionService service = createServiceForUnitTests();

    private static CurrencyConversionService createServiceForUnitTests() {
        return new CurrencyConversionService(null, null);
    }

    // ===== Property 1: Conversion calculation correctness =====

    @Property(tries = 100)
    @Label("Feature: currency-conversion, Property 1: Conversion calculation correctness")
    void conversionCalculationCorrectness(
            @ForAll("validAmounts") BigDecimal amount,
            @ForAll("positiveExchangeRates") BigDecimal exchangeRate
    ) {
        BigDecimal result = service.calculateConvertedAmount(amount, exchangeRate);

        BigDecimal expected = amount.multiply(exchangeRate).setScale(2, RoundingMode.HALF_UP);

        assertThat(result).isEqualByComparingTo(expected);
        assertThat(result.scale()).isEqualTo(2);
    }

    // ===== Property 2: Rate selection picks the most recent within the 6-month window =====

    @Property(tries = 100)
    @Label("Feature: currency-conversion, Property 2: Rate selection picks the most recent within the 6-month window")
    void rateSelectionPicksMostRecentWithinWindow(
            @ForAll("transactionDates") LocalDate transactionDate,
            @ForAll("rateListsWithAtLeastOneInWindow") RateListWithContext rateListWithContext
    ) {
        LocalDate adjustedTransactionDate = rateListWithContext.transactionDate();
        List<ExchangeRateRecord> rates = rateListWithContext.rates();

        ExchangeRateRecord selected = service.selectRate(rates, adjustedTransactionDate);

        LocalDate windowStart = adjustedTransactionDate.minusMonths(6);
        assertThat(selected.effectiveDate()).isAfterOrEqualTo(windowStart);
        assertThat(selected.effectiveDate()).isBeforeOrEqualTo(adjustedTransactionDate);

        for (ExchangeRateRecord rate : rates) {
            if (!rate.effectiveDate().isBefore(windowStart) && !rate.effectiveDate().isAfter(adjustedTransactionDate)) {
                assertThat(selected.effectiveDate()).isAfterOrEqualTo(rate.effectiveDate());
            }
        }
    }

    // ===== Property 3: No valid rate within window produces error =====

    @Property(tries = 100)
    @Label("Feature: currency-conversion, Property 3: No valid rate within window produces error")
    void noValidRateWithinWindowProducesError(
            @ForAll("transactionDates") LocalDate transactionDate,
            @ForAll("rateListsAllOutsideWindow") RateListOutsideWindow rateListOutsideWindow
    ) {
        LocalDate adjustedTransactionDate = rateListOutsideWindow.transactionDate();
        List<ExchangeRateRecord> rates = rateListOutsideWindow.rates();

        assertThatThrownBy(() -> service.selectRate(rates, adjustedTransactionDate))
                .isInstanceOf(ExchangeRateNotFoundException.class);
    }

    // ===== Property 4: Non-existent transaction identifier returns 404 =====

    @Property(tries = 100)
    @Label("Feature: currency-conversion, Property 4: Non-existent transaction identifier returns 404")
    void nonExistentTransactionReturns404(
            @ForAll("randomUuids") UUID nonExistentId
    ) throws Exception {
        assertThat(repository.findById(nonExistentId)).isEmpty();

        mockMvc.perform(get("/api/transactions/{id}/conversion", nonExistentId)
                        .with(httpBasic("admin", "secret123"))
                        .param("currency", "Canada-Dollar"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("No transaction found for identifier: " + nonExistentId));
    }

    // ===== Property 5: Invalid UUID format returns 400 =====

    @Property(tries = 100)
    @Label("Feature: currency-conversion, Property 5: Invalid UUID format returns 400")
    void invalidUuidFormatReturns400(
            @ForAll("invalidUuidStrings") String invalidUuid
    ) throws Exception {
        mockMvc.perform(get("/api/transactions/{id}/conversion", invalidUuid)
                        .with(httpBasic("admin", "secret123"))
                        .param("currency", "Canada-Dollar"))
                .andExpect(status().isBadRequest());
    }

    // ===== Providers =====

    @Provide
    Arbitrary<BigDecimal> validAmounts() {
        return Arbitraries.longs()
                .between(1L, 99999999999L)
                .map(cents -> BigDecimal.valueOf(cents, 2));
    }

    @Provide
    Arbitrary<BigDecimal> positiveExchangeRates() {
        return Arbitraries.longs()
                .between(1L, 9999999L)
                .map(millis -> BigDecimal.valueOf(millis, 3));
    }

    @Provide
    Arbitrary<LocalDate> transactionDates() {
        LocalDate earliest = LocalDate.of(2015, 1, 1);
        LocalDate latest = LocalDate.now();
        long daysBetween = ChronoUnit.DAYS.between(earliest, latest);
        return Arbitraries.longs()
                .between(0, daysBetween)
                .map(earliest::plusDays);
    }

    @Provide
    Arbitrary<RateListWithContext> rateListsWithAtLeastOneInWindow() {
        return transactionDates().flatMap(txnDate -> {
            LocalDate windowStart = txnDate.minusMonths(6);
            long windowDays = ChronoUnit.DAYS.between(windowStart, txnDate);

            Arbitrary<ExchangeRateRecord> withinWindowRate = Arbitraries.longs()
                    .between(0, Math.max(0, windowDays))
                    .flatMap(daysOffset -> positiveExchangeRates().map(rate ->
                            new ExchangeRateRecord("Test-Currency", rate, windowStart.plusDays(daysOffset))
                    ));

            Arbitrary<ExchangeRateRecord> outsideWindowRate = Arbitraries.oneOf(
                    Arbitraries.longs().between(1, 365).flatMap(daysBeforeWindow ->
                            positiveExchangeRates().map(rate ->
                                    new ExchangeRateRecord("Test-Currency", rate, windowStart.minusDays(daysBeforeWindow))
                            )
                    ),
                    Arbitraries.longs().between(1, 365).flatMap(daysAfterTxn ->
                            positiveExchangeRates().map(rate ->
                                    new ExchangeRateRecord("Test-Currency", rate, txnDate.plusDays(daysAfterTxn))
                            )
                    )
            );

            return Combinators.combine(
                    withinWindowRate.list().ofMinSize(1).ofMaxSize(3),
                    outsideWindowRate.list().ofMinSize(0).ofMaxSize(3)
            ).as((withinRates, outsideRates) -> {
                List<ExchangeRateRecord> allRates = new ArrayList<>(withinRates);
                allRates.addAll(outsideRates);
                return new RateListWithContext(txnDate, allRates);
            });
        });
    }

    @Provide
    Arbitrary<RateListOutsideWindow> rateListsAllOutsideWindow() {
        return transactionDates().flatMap(txnDate -> {
            LocalDate windowStart = txnDate.minusMonths(6);

            Arbitrary<ExchangeRateRecord> outsideRate = Arbitraries.oneOf(
                    Arbitraries.longs().between(1, 730).flatMap(daysBefore ->
                            positiveExchangeRates().map(rate ->
                                    new ExchangeRateRecord("Test-Currency", rate, windowStart.minusDays(daysBefore))
                            )
                    ),
                    Arbitraries.longs().between(1, 365).flatMap(daysAfter ->
                            positiveExchangeRates().map(rate ->
                                    new ExchangeRateRecord("Test-Currency", rate, txnDate.plusDays(daysAfter))
                            )
                    )
            );

            return outsideRate.list().ofMinSize(1).ofMaxSize(5)
                    .map(rates -> new RateListOutsideWindow(txnDate, rates));
        });
    }

    @Provide
    Arbitrary<UUID> randomUuids() {
        return Combinators.combine(
                Arbitraries.longs(),
                Arbitraries.longs()
        ).as(UUID::new);
    }

    @Provide
    Arbitrary<String> invalidUuidStrings() {
        Arbitrary<String> randomStrings = Arbitraries.strings()
                .alpha()
                .ofMinLength(1)
                .ofMaxLength(50);

        Arbitrary<String> wrongSegments = Arbitraries.strings()
                .withCharRange('a', 'f')
                .withCharRange('0', '9')
                .ofMinLength(4)
                .ofMaxLength(8)
                .list().ofMinSize(1).ofMaxSize(3)
                .map(parts -> String.join("-", parts));

        Arbitrary<String> invalidChars = Arbitraries.of(
                "zzzzzzzz-zzzz-zzzz-zzzz-zzzzzzzzzzzz",
                "12345678-1234-1234-1234-12345678xxxx",
                "not-a-uuid",
                "12345",
                "abcdefgh-ijkl-mnop-qrst-uvwxyz123456"
        );

        Arbitrary<String> specialChars = Arbitraries.of(
                "hello-world",
                "123e4567-e89b-12d3-a456",
                "too-short",
                "123e4567_e89b_12d3_a456_426614174000",
                "invalid uuid format"
        );

        return Arbitraries.oneOf(randomStrings, wrongSegments, invalidChars, specialChars);
    }

    // ===== Helper Records =====

    record RateListWithContext(LocalDate transactionDate, List<ExchangeRateRecord> rates) {}
    record RateListOutsideWindow(LocalDate transactionDate, List<ExchangeRateRecord> rates) {}
}
