package com.example.sampleapplication.property;

import com.example.sampleapplication.dto.PurchaseTransactionRequest;
import com.example.sampleapplication.entity.PurchaseTransaction;
import com.example.sampleapplication.repository.PurchaseTransactionRepository;
import com.example.sampleapplication.service.PurchaseTransactionService;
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
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Property-based tests for PurchaseTransaction persistence.
 *
 * Validates: Requirements 1.1, 1.2, 2.1, 2.2, 2.4, 2.5, 2.6, 3.1, 3.3
 */
@JqwikSpringSupport
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PurchaseTransactionPropertyTests {

    @Autowired
    private PurchaseTransactionService service;

    @Autowired
    private PurchaseTransactionRepository repository;

    @Autowired
    private MockMvc mockMvc;

    /**
     * Property 1: Persistence round-trip preserves transaction data
     */
    @Property(tries = 100)
    @Label("Feature: purchase-transaction, Property 1: Persistence round-trip preserves transaction data")
    void persistenceRoundTripPreservesTransactionData(
            @ForAll("validDescriptions") String description,
            @ForAll("validTransactionDates") LocalDate transactionDate,
            @ForAll("validAmounts") BigDecimal amount
    ) {
        PurchaseTransactionRequest request = new PurchaseTransactionRequest(description, transactionDate, amount);
        PurchaseTransaction created = service.createTransaction(request);

        Optional<PurchaseTransaction> retrieved = service.getTransaction(created.getId());

        assertThat(retrieved).isPresent();

        PurchaseTransaction transaction = retrieved.get();

        assertThat(transaction.getId()).isEqualTo(created.getId());
        assertThat(transaction.getDescription()).isEqualTo(description);
        assertThat(transaction.getTransactionDate()).isEqualTo(transactionDate);

        BigDecimal expectedAmount = amount.setScale(2, RoundingMode.HALF_UP);
        assertThat(transaction.getAmount()).isEqualByComparingTo(expectedAmount);
    }

    /**
     * Property 2: Amount rounding uses half-up to two decimal places
     */
    @Property(tries = 100)
    @Label("Feature: purchase-transaction, Property 2: Amount rounding uses half-up to two decimal places")
    void amountRoundingUsesHalfUpToTwoDecimalPlaces(
            @ForAll("validDescriptions") String description,
            @ForAll("validTransactionDates") LocalDate transactionDate,
            @ForAll("amountsWithMoreThanTwoDecimalPlaces") BigDecimal amount
    ) {
        PurchaseTransactionRequest request = new PurchaseTransactionRequest(description, transactionDate, amount);
        PurchaseTransaction created = service.createTransaction(request);

        Optional<PurchaseTransaction> retrieved = service.getTransaction(created.getId());

        assertThat(retrieved).isPresent();

        PurchaseTransaction transaction = retrieved.get();

        BigDecimal expectedAmount = amount.setScale(2, RoundingMode.HALF_UP);
        assertThat(transaction.getAmount()).isEqualByComparingTo(expectedAmount);
        assertThat(created.getAmount()).isEqualByComparingTo(expectedAmount);
    }

    /**
     * Property 3: Invalid descriptions are rejected without persistence
     */
    @Property(tries = 100)
    @Label("Feature: purchase-transaction, Property 3: Invalid descriptions are rejected without persistence")
    void invalidDescriptionsAreRejectedWithoutPersistence(
            @ForAll("invalidDescriptions") String description,
            @ForAll("validTransactionDates") LocalDate transactionDate,
            @ForAll("validAmounts") BigDecimal amount
    ) {
        long countBefore = repository.count();

        PurchaseTransactionRequest request = new PurchaseTransactionRequest(description, transactionDate, amount);

        assertThatThrownBy(() -> service.createTransaction(request))
                .isInstanceOf(IllegalArgumentException.class);

        long countAfter = repository.count();
        assertThat(countAfter).isEqualTo(countBefore);
    }

    /**
     * Property 4: Non-positive or excessive amounts are rejected without persistence
     */
    @Property(tries = 100)
    @Label("Feature: purchase-transaction, Property 4: Non-positive or excessive amounts are rejected without persistence")
    void nonPositiveOrExcessiveAmountsAreRejectedWithoutPersistence(
            @ForAll("validDescriptions") String description,
            @ForAll("validTransactionDates") LocalDate transactionDate,
            @ForAll("invalidAmounts") BigDecimal invalidAmount
    ) {
        long countBefore = repository.count();

        PurchaseTransactionRequest request = new PurchaseTransactionRequest(description, transactionDate, invalidAmount);

        assertThatThrownBy(() -> service.createTransaction(request))
                .isInstanceOf(IllegalArgumentException.class);

        long countAfter = repository.count();
        assertThat(countAfter).isEqualTo(countBefore);
    }

    /**
     * Property 5: Future dates are rejected without persistence
     */
    @Property(tries = 100)
    @Label("Feature: purchase-transaction, Property 5: Future dates are rejected without persistence")
    void futureDatesAreRejectedWithoutPersistence(
            @ForAll("validDescriptions") String description,
            @ForAll("futureDates") LocalDate futureDate,
            @ForAll("validAmounts") BigDecimal amount
    ) {
        long countBefore = repository.count();

        PurchaseTransactionRequest request = new PurchaseTransactionRequest(description, futureDate, amount);

        assertThatThrownBy(() -> service.createTransaction(request))
                .isInstanceOf(IllegalArgumentException.class);

        long countAfter = repository.count();
        assertThat(countAfter).isEqualTo(countBefore);
    }

    /**
     * Property 6: All generated UUIDs are unique
     */
    @Property(tries = 100)
    @Label("Feature: purchase-transaction, Property 6: All generated UUIDs are unique")
    void allGeneratedUuidsAreUnique(
            @ForAll("validTransactionLists") List<PurchaseTransactionRequest> requests
    ) {
        Set<UUID> collectedIds = new HashSet<>();

        for (PurchaseTransactionRequest request : requests) {
            PurchaseTransaction created = service.createTransaction(request);
            UUID id = created.getId();

            assertThat(collectedIds.add(id))
                    .as("UUID %s was already generated for a previous transaction", id)
                    .isTrue();
        }

        assertThat(collectedIds).hasSize(requests.size());
    }

    /**
     * Property 7: Non-existent UUIDs return not found
     */
    @Property(tries = 100)
    @Label("Feature: purchase-transaction, Property 7: Non-existent UUIDs return not found")
    void nonExistentUuidsReturnNotFound(
            @ForAll("randomUuids") UUID nonExistentId
    ) throws Exception {
        assertThat(repository.findById(nonExistentId)).isEmpty();

        mockMvc.perform(get("/api/transactions/{id}", nonExistentId)
                        .with(httpBasic("admin", "secret123")))
                .andExpect(status().isNotFound());
    }

    /**
     * Property 8: Invalid UUID format strings return bad request
     */
    @Property(tries = 100)
    @Label("Feature: purchase-transaction, Property 8: Invalid UUID format strings return bad request")
    void invalidUuidFormatStringsReturnBadRequest(
            @ForAll("invalidUuidStrings") String invalidUuid
    ) throws Exception {
        mockMvc.perform(get("/api/transactions/{id}", invalidUuid)
                        .with(httpBasic("admin", "secret123")))
                .andExpect(status().isBadRequest());
    }

    // --- Providers ---

    @Provide
    Arbitrary<UUID> randomUuids() {
        return Combinators.combine(
                Arbitraries.longs(),
                Arbitraries.longs()
        ).as(UUID::new);
    }

    @Provide
    Arbitrary<BigDecimal> amountsWithMoreThanTwoDecimalPlaces() {
        return Arbitraries.integers().between(3, 6).flatMap(scale ->
                Arbitraries.longs()
                        .between(1L, (long) (999999999.99 * Math.pow(10, scale)))
                        .filter(value -> {
                            BigDecimal bd = BigDecimal.valueOf(value, scale);
                            BigDecimal rounded = bd.setScale(2, RoundingMode.HALF_UP);
                            return rounded.compareTo(new BigDecimal("0.01")) >= 0
                                    && rounded.compareTo(new BigDecimal("999999999.99")) <= 0
                                    && bd.stripTrailingZeros().scale() > 2;
                        })
                        .map(value -> BigDecimal.valueOf(value, scale))
        );
    }

    @Provide
    Arbitrary<String> invalidDescriptions() {
        Arbitrary<String> empty = Arbitraries.just("");

        Arbitrary<String> whitespaceOnly = Arbitraries.strings()
                .withChars(' ', '\t', '\n', '\r')
                .ofMinLength(1)
                .ofMaxLength(50);

        Arbitrary<String> tooLong = Arbitraries.strings()
                .alpha()
                .ofMinLength(51)
                .ofMaxLength(200);

        return Arbitraries.oneOf(empty, whitespaceOnly, tooLong);
    }

    @Provide
    Arbitrary<BigDecimal> invalidAmounts() {
        Arbitrary<BigDecimal> zeroAmount = Arbitraries.just(BigDecimal.ZERO);

        Arbitrary<BigDecimal> negativeAmounts = Arbitraries.longs()
                .between(-99999999999L, -1L)
                .map(cents -> BigDecimal.valueOf(cents, 2));

        Arbitrary<BigDecimal> excessiveAmounts = Arbitraries.longs()
                .between(100000000000L, 999999999999L)
                .map(cents -> BigDecimal.valueOf(cents, 2));

        return Arbitraries.oneOf(zeroAmount, negativeAmounts, excessiveAmounts);
    }

    @Provide
    Arbitrary<LocalDate> futureDates() {
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        LocalDate maxFuture = tomorrow.plusYears(10);
        long daysBetween = java.time.temporal.ChronoUnit.DAYS.between(tomorrow, maxFuture);
        return Arbitraries.longs()
                .between(0, daysBetween)
                .map(tomorrow::plusDays);
    }

    @Provide
    Arbitrary<String> validDescriptions() {
        return Arbitraries.strings()
                .ofMinLength(1)
                .ofMaxLength(50)
                .alpha()
                .filter(s -> !s.isBlank());
    }

    @Provide
    Arbitrary<LocalDate> validTransactionDates() {
        LocalDate today = LocalDate.now();
        LocalDate earliest = today.minusYears(10);
        long daysBetween = java.time.temporal.ChronoUnit.DAYS.between(earliest, today);
        return Arbitraries.longs()
                .between(0, daysBetween)
                .map(earliest::plusDays);
    }

    @Provide
    Arbitrary<BigDecimal> validAmounts() {
        return Arbitraries.longs()
                .between(1L, 99999999999L)
                .map(cents -> BigDecimal.valueOf(cents, 2));
    }

    @Provide
    Arbitrary<List<PurchaseTransactionRequest>> validTransactionLists() {
        Arbitrary<PurchaseTransactionRequest> validRequest = Combinators.combine(
                validDescriptions(),
                validTransactionDates(),
                validAmounts()
        ).as(PurchaseTransactionRequest::new);

        return validRequest.list().ofMinSize(2).ofMaxSize(20);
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
}
