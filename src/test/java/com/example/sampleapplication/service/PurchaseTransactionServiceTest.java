package com.example.sampleapplication.service;

import com.example.sampleapplication.dto.PurchaseTransactionRequest;
import com.example.sampleapplication.entity.PurchaseTransaction;
import com.example.sampleapplication.repository.PurchaseTransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Unit tests for PurchaseTransactionService.
 *
 * Validates: Requirements 1.9, 2.7, 4.1, 4.2, 4.3, 4.4, 4.5
 */
@ExtendWith(MockitoExtension.class)
class PurchaseTransactionServiceTest {

    @Mock
    private PurchaseTransactionRepository repository;

    @InjectMocks
    private PurchaseTransactionService service;

    /**
     * Tests for future date rejection.
     * Validates: Requirements 4.2
     */
    @Nested
    @DisplayName("Future date rejection")
    class FutureDateRejection {

        @Test
        @DisplayName("rejects transaction date one day in the future")
        void rejectsDateOneDayInFuture() {
            LocalDate tomorrow = LocalDate.now().plusDays(1);
            PurchaseTransactionRequest request = new PurchaseTransactionRequest(
                    "Valid description", tomorrow, new BigDecimal("10.00"));

            assertThatThrownBy(() -> service.createTransaction(request))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Transaction date must not be in the future");

            verify(repository, never()).save(any());
        }

        @Test
        @DisplayName("rejects transaction date far in the future")
        void rejectsDateFarInFuture() {
            LocalDate futureDate = LocalDate.now().plusYears(5);
            PurchaseTransactionRequest request = new PurchaseTransactionRequest(
                    "Valid description", futureDate, new BigDecimal("25.50"));

            assertThatThrownBy(() -> service.createTransaction(request))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Transaction date must not be in the future");

            verify(repository, never()).save(any());
        }

        @Test
        @DisplayName("accepts transaction date of today")
        void acceptsToday() {
            LocalDate today = LocalDate.now();
            PurchaseTransactionRequest request = new PurchaseTransactionRequest(
                    "Valid description", today, new BigDecimal("10.00"));

            when(repository.save(any(PurchaseTransaction.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            PurchaseTransaction result = service.createTransaction(request);

            assertThat(result.getTransactionDate()).isEqualTo(today);
            verify(repository).save(any(PurchaseTransaction.class));
        }

        @Test
        @DisplayName("accepts transaction date in the past")
        void acceptsPastDate() {
            LocalDate pastDate = LocalDate.now().minusDays(30);
            PurchaseTransactionRequest request = new PurchaseTransactionRequest(
                    "Valid description", pastDate, new BigDecimal("10.00"));

            when(repository.save(any(PurchaseTransaction.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            PurchaseTransaction result = service.createTransaction(request);

            assertThat(result.getTransactionDate()).isEqualTo(pastDate);
            verify(repository).save(any(PurchaseTransaction.class));
        }
    }

    /**
     * Tests for amount rounding.
     * Validates: Requirements 1.9, 4.4
     */
    @Nested
    @DisplayName("Amount rounding")
    class AmountRounding {

        @Test
        @DisplayName("rounds amount with 3 decimal places using HALF_UP")
        void roundsThreeDecimalPlacesHalfUp() {
            PurchaseTransactionRequest request = new PurchaseTransactionRequest(
                    "Test item", LocalDate.now(), new BigDecimal("42.567"));

            when(repository.save(any(PurchaseTransaction.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            PurchaseTransaction result = service.createTransaction(request);

            assertThat(result.getAmount()).isEqualByComparingTo(new BigDecimal("42.57"));
        }

        @Test
        @DisplayName("rounds amount at half boundary up")
        void roundsHalfBoundaryUp() {
            PurchaseTransactionRequest request = new PurchaseTransactionRequest(
                    "Test item", LocalDate.now(), new BigDecimal("10.125"));

            when(repository.save(any(PurchaseTransaction.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            PurchaseTransaction result = service.createTransaction(request);

            // 10.125 rounds to 10.13 with HALF_UP
            assertThat(result.getAmount()).isEqualByComparingTo(new BigDecimal("10.13"));
        }

        @Test
        @DisplayName("rounds amount below half boundary down")
        void roundsBelowHalfDown() {
            PurchaseTransactionRequest request = new PurchaseTransactionRequest(
                    "Test item", LocalDate.now(), new BigDecimal("10.124"));

            when(repository.save(any(PurchaseTransaction.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            PurchaseTransaction result = service.createTransaction(request);

            // 10.124 rounds to 10.12
            assertThat(result.getAmount()).isEqualByComparingTo(new BigDecimal("10.12"));
        }

        @Test
        @DisplayName("preserves amount already at two decimal places")
        void preservesTwoDecimalPlaces() {
            PurchaseTransactionRequest request = new PurchaseTransactionRequest(
                    "Test item", LocalDate.now(), new BigDecimal("99.99"));

            when(repository.save(any(PurchaseTransaction.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            PurchaseTransaction result = service.createTransaction(request);

            assertThat(result.getAmount()).isEqualByComparingTo(new BigDecimal("99.99"));
        }

        @Test
        @DisplayName("rounds amount with many decimal places")
        void roundsManyDecimalPlaces() {
            PurchaseTransactionRequest request = new PurchaseTransactionRequest(
                    "Test item", LocalDate.now(), new BigDecimal("1.999999"));

            when(repository.save(any(PurchaseTransaction.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            PurchaseTransaction result = service.createTransaction(request);

            // 1.999999 rounds to 2.00
            assertThat(result.getAmount()).isEqualByComparingTo(new BigDecimal("2.00"));
        }
    }

    /**
     * Tests for successful persistence delegation.
     * Validates: Requirements 4.1, 4.3
     */
    @Nested
    @DisplayName("Successful persistence delegation")
    class PersistenceDelegation {

        @Test
        @DisplayName("delegates to repository with correct entity fields")
        void delegatesToRepositoryWithCorrectFields() {
            PurchaseTransactionRequest request = new PurchaseTransactionRequest(
                    "Office supplies", LocalDate.of(2024, 1, 15), new BigDecimal("42.567"));

            when(repository.save(any(PurchaseTransaction.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            service.createTransaction(request);

            ArgumentCaptor<PurchaseTransaction> captor = ArgumentCaptor.forClass(PurchaseTransaction.class);
            verify(repository).save(captor.capture());

            PurchaseTransaction saved = captor.getValue();
            assertThat(saved.getId()).isNotNull();
            assertThat(saved.getDescription()).isEqualTo("Office supplies");
            assertThat(saved.getTransactionDate()).isEqualTo(LocalDate.of(2024, 1, 15));
            assertThat(saved.getAmount()).isEqualByComparingTo(new BigDecimal("42.57"));
        }

        @Test
        @DisplayName("generates a UUID for the transaction")
        void generatesUuid() {
            PurchaseTransactionRequest request = new PurchaseTransactionRequest(
                    "Test", LocalDate.now(), new BigDecimal("5.00"));

            when(repository.save(any(PurchaseTransaction.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            PurchaseTransaction result = service.createTransaction(request);

            assertThat(result.getId()).isNotNull();
            assertThat(result.getId()).isInstanceOf(UUID.class);
        }

        @Test
        @DisplayName("returns the persisted entity from repository")
        void returnsPersistedEntity() {
            PurchaseTransactionRequest request = new PurchaseTransactionRequest(
                    "Lunch", LocalDate.now().minusDays(1), new BigDecimal("15.00"));

            PurchaseTransaction expectedEntity = new PurchaseTransaction(
                    UUID.randomUUID(), "Lunch", LocalDate.now().minusDays(1), new BigDecimal("15.00"));

            when(repository.save(any(PurchaseTransaction.class))).thenReturn(expectedEntity);

            PurchaseTransaction result = service.createTransaction(request);

            assertThat(result).isEqualTo(expectedEntity);
        }

        @Test
        @DisplayName("getTransaction delegates to repository findById")
        void getTransactionDelegatesToRepository() {
            UUID id = UUID.randomUUID();
            PurchaseTransaction entity = new PurchaseTransaction(
                    id, "Test", LocalDate.now(), new BigDecimal("10.00"));

            when(repository.findById(id)).thenReturn(Optional.of(entity));

            Optional<PurchaseTransaction> result = service.getTransaction(id);

            assertThat(result).isPresent();
            assertThat(result.get()).isEqualTo(entity);
            verify(repository).findById(id);
        }

        @Test
        @DisplayName("getTransaction returns empty when not found")
        void getTransactionReturnsEmptyWhenNotFound() {
            UUID id = UUID.randomUUID();
            when(repository.findById(id)).thenReturn(Optional.empty());

            Optional<PurchaseTransaction> result = service.getTransaction(id);

            assertThat(result).isEmpty();
            verify(repository).findById(id);
        }
    }

    /**
     * Tests for database error propagation.
     * Validates: Requirements 2.7, 4.5
     */
    @Nested
    @DisplayName("Database error propagation")
    class DatabaseErrorPropagation {

        @Test
        @DisplayName("propagates DataAccessException from repository save")
        void propagatesDataAccessExceptionOnSave() {
            PurchaseTransactionRequest request = new PurchaseTransactionRequest(
                    "Valid item", LocalDate.now(), new BigDecimal("10.00"));

            when(repository.save(any(PurchaseTransaction.class)))
                    .thenThrow(new DataAccessException("Connection refused") {});

            assertThatThrownBy(() -> service.createTransaction(request))
                    .isInstanceOf(DataAccessException.class);
        }

        @Test
        @DisplayName("propagates RuntimeException from repository save")
        void propagatesRuntimeExceptionOnSave() {
            PurchaseTransactionRequest request = new PurchaseTransactionRequest(
                    "Valid item", LocalDate.now(), new BigDecimal("10.00"));

            when(repository.save(any(PurchaseTransaction.class)))
                    .thenThrow(new RuntimeException("Unexpected database error"));

            assertThatThrownBy(() -> service.createTransaction(request))
                    .isInstanceOf(RuntimeException.class)
                    .hasMessageContaining("Unexpected database error");
        }

        @Test
        @DisplayName("does not catch or swallow database exceptions")
        void doesNotSwallowDatabaseExceptions() {
            PurchaseTransactionRequest request = new PurchaseTransactionRequest(
                    "Valid item", LocalDate.now(), new BigDecimal("50.00"));

            DataAccessException dbException = new DataAccessException("Timeout") {};
            when(repository.save(any(PurchaseTransaction.class))).thenThrow(dbException);

            assertThatThrownBy(() -> service.createTransaction(request))
                    .isSameAs(dbException);
        }
    }

    /**
     * Additional validation tests for description and amount.
     * Validates: Requirements 4.1, 4.3
     */
    @Nested
    @DisplayName("Validation")
    class Validation {

        @Test
        @DisplayName("rejects empty description")
        void rejectsEmptyDescription() {
            PurchaseTransactionRequest request = new PurchaseTransactionRequest(
                    "", LocalDate.now(), new BigDecimal("10.00"));

            assertThatThrownBy(() -> service.createTransaction(request))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Description is required");

            verify(repository, never()).save(any());
        }

        @Test
        @DisplayName("rejects whitespace-only description")
        void rejectsWhitespaceOnlyDescription() {
            PurchaseTransactionRequest request = new PurchaseTransactionRequest(
                    "   ", LocalDate.now(), new BigDecimal("10.00"));

            assertThatThrownBy(() -> service.createTransaction(request))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Description is required");

            verify(repository, never()).save(any());
        }

        @Test
        @DisplayName("rejects description exceeding 50 characters")
        void rejectsDescriptionExceeding50Characters() {
            String longDescription = "A".repeat(51);
            PurchaseTransactionRequest request = new PurchaseTransactionRequest(
                    longDescription, LocalDate.now(), new BigDecimal("10.00"));

            assertThatThrownBy(() -> service.createTransaction(request))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Description must not exceed 50 characters");

            verify(repository, never()).save(any());
        }

        @Test
        @DisplayName("rejects zero amount")
        void rejectsZeroAmount() {
            PurchaseTransactionRequest request = new PurchaseTransactionRequest(
                    "Valid", LocalDate.now(), BigDecimal.ZERO);

            assertThatThrownBy(() -> service.createTransaction(request))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Amount must be a positive value");

            verify(repository, never()).save(any());
        }

        @Test
        @DisplayName("rejects negative amount")
        void rejectsNegativeAmount() {
            PurchaseTransactionRequest request = new PurchaseTransactionRequest(
                    "Valid", LocalDate.now(), new BigDecimal("-5.00"));

            assertThatThrownBy(() -> service.createTransaction(request))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Amount must be a positive value");

            verify(repository, never()).save(any());
        }

        @Test
        @DisplayName("rejects amount exceeding maximum")
        void rejectsAmountExceedingMaximum() {
            PurchaseTransactionRequest request = new PurchaseTransactionRequest(
                    "Valid", LocalDate.now(), new BigDecimal("1000000000.00"));

            assertThatThrownBy(() -> service.createTransaction(request))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Amount must not exceed");

            verify(repository, never()).save(any());
        }
    }

    /**
     * Tests for null parameter handling in service validation.
     * Validates: null-check branches for coverage.
     */
    @Nested
    @DisplayName("Null parameter handling")
    class NullParameterHandling {

        @Test
        @DisplayName("rejects null transactionDate")
        void rejectsNullTransactionDate() {
            PurchaseTransactionRequest request = new PurchaseTransactionRequest(
                    "Valid description", null, new BigDecimal("10.00"));

            assertThatThrownBy(() -> service.createTransaction(request))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Transaction date is required");

            verify(repository, never()).save(any());
        }

        @Test
        @DisplayName("rejects null amount")
        void rejectsNullAmount() {
            PurchaseTransactionRequest request = new PurchaseTransactionRequest(
                    "Valid description", LocalDate.now(), null);

            assertThatThrownBy(() -> service.createTransaction(request))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Purchase amount is required");

            verify(repository, never()).save(any());
        }
    }
}
