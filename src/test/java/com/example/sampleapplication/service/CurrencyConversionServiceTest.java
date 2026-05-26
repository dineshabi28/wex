package com.example.sampleapplication.service;

import com.example.sampleapplication.client.TreasuryApiClient;
import com.example.sampleapplication.dto.ConvertedTransactionResponse;
import com.example.sampleapplication.dto.ExchangeRateRecord;
import com.example.sampleapplication.entity.PurchaseTransaction;
import com.example.sampleapplication.exception.ExchangeRateNotFoundException;
import com.example.sampleapplication.exception.TransactionNotFoundException;
import com.example.sampleapplication.repository.PurchaseTransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * Unit tests for CurrencyConversionService with mocked repository and Treasury client.
 *
 * Requirements: 1.1, 1.2, 1.3, 2.3, 3.1
 */
@ExtendWith(MockitoExtension.class)
class CurrencyConversionServiceTest {

    @Mock
    private PurchaseTransactionRepository transactionRepository;

    @Mock
    private TreasuryApiClient treasuryApiClient;

    private CurrencyConversionService service;

    @BeforeEach
    void setUp() {
        service = new CurrencyConversionService(transactionRepository, treasuryApiClient);
    }

    @Test
    void convert_successfulConversion_returnsCorrectResponse() {
        UUID id = UUID.randomUUID();
        LocalDate txnDate = LocalDate.of(2024, 6, 15);
        PurchaseTransaction transaction = new PurchaseTransaction(id, "Office supplies", txnDate, new BigDecimal("100.00"));

        ExchangeRateRecord rate = new ExchangeRateRecord("Canada-Dollar", new BigDecimal("1.44"), LocalDate.of(2024, 6, 10));

        when(transactionRepository.findById(id)).thenReturn(Optional.of(transaction));
        when(treasuryApiClient.fetchExchangeRates(eq("Canada-Dollar"), any(), any()))
                .thenReturn(List.of(rate));

        ConvertedTransactionResponse response = service.convert(id, "Canada-Dollar");

        assertThat(response.id()).isEqualTo(id);
        assertThat(response.description()).isEqualTo("Office supplies");
        assertThat(response.transactionDate()).isEqualTo(txnDate);
        assertThat(response.originalCurrency()).isEqualTo("USD");
        assertThat(response.originalAmount()).isEqualByComparingTo(new BigDecimal("100.00"));
        assertThat(response.targetCurrency()).isEqualTo("Canada-Dollar");
        assertThat(response.exchangeRate()).isEqualByComparingTo(new BigDecimal("1.44"));
        assertThat(response.convertedAmount()).isEqualByComparingTo(new BigDecimal("144.00"));
    }

    @Test
    void convert_transactionNotFound_throwsTransactionNotFoundException() {
        UUID id = UUID.randomUUID();

        when(transactionRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.convert(id, "Canada-Dollar"))
                .isInstanceOf(TransactionNotFoundException.class)
                .hasMessageContaining(id.toString());
    }

    @Test
    void convert_emptyRateList_throwsExchangeRateNotFoundException() {
        UUID id = UUID.randomUUID();
        LocalDate txnDate = LocalDate.of(2024, 6, 15);
        PurchaseTransaction transaction = new PurchaseTransaction(id, "Test", txnDate, new BigDecimal("50.00"));

        when(transactionRepository.findById(id)).thenReturn(Optional.of(transaction));
        when(treasuryApiClient.fetchExchangeRates(any(), any(), any()))
                .thenReturn(Collections.emptyList());

        assertThatThrownBy(() -> service.convert(id, "Unknown-Currency"))
                .isInstanceOf(ExchangeRateNotFoundException.class)
                .hasMessage("The purchase cannot be converted to the target currency");
    }

    @Test
    void convert_nullRateList_throwsExchangeRateNotFoundException() {
        UUID id = UUID.randomUUID();
        LocalDate txnDate = LocalDate.of(2024, 6, 15);
        PurchaseTransaction transaction = new PurchaseTransaction(id, "Test", txnDate, new BigDecimal("50.00"));

        when(transactionRepository.findById(id)).thenReturn(Optional.of(transaction));
        when(treasuryApiClient.fetchExchangeRates(any(), any(), any()))
                .thenReturn(null);

        assertThatThrownBy(() -> service.convert(id, "Unknown-Currency"))
                .isInstanceOf(ExchangeRateNotFoundException.class);
    }

    @Test
    void calculateConvertedAmount_correctCalculation() {
        BigDecimal amount = new BigDecimal("100.00");
        BigDecimal rate = new BigDecimal("1.44");

        BigDecimal result = service.calculateConvertedAmount(amount, rate);

        assertThat(result).isEqualByComparingTo(new BigDecimal("144.00"));
        assertThat(result.scale()).isEqualTo(2);
    }

    @Test
    void calculateConvertedAmount_roundsHalfUp() {
        BigDecimal amount = new BigDecimal("10.00");
        BigDecimal rate = new BigDecimal("1.005");

        BigDecimal result = service.calculateConvertedAmount(amount, rate);

        // 10.00 * 1.005 = 10.05 (exact, no rounding needed)
        assertThat(result).isEqualByComparingTo(new BigDecimal("10.05"));
    }

    @Test
    void calculateConvertedAmount_roundsCorrectlyWithManyDecimals() {
        BigDecimal amount = new BigDecimal("33.33");
        BigDecimal rate = new BigDecimal("1.333");

        BigDecimal result = service.calculateConvertedAmount(amount, rate);

        // 33.33 * 1.333 = 44.42889 → rounds to 44.43
        BigDecimal expected = new BigDecimal("33.33").multiply(new BigDecimal("1.333")).setScale(2, RoundingMode.HALF_UP);
        assertThat(result).isEqualByComparingTo(expected);
    }

    @Test
    void selectRate_selectsMostRecentWithinWindow() {
        LocalDate txnDate = LocalDate.of(2024, 6, 15);
        ExchangeRateRecord older = new ExchangeRateRecord("Canada-Dollar", new BigDecimal("1.40"), LocalDate.of(2024, 3, 1));
        ExchangeRateRecord newer = new ExchangeRateRecord("Canada-Dollar", new BigDecimal("1.44"), LocalDate.of(2024, 6, 10));
        ExchangeRateRecord outsideWindow = new ExchangeRateRecord("Canada-Dollar", new BigDecimal("1.50"), LocalDate.of(2023, 12, 1));

        ExchangeRateRecord selected = service.selectRate(List.of(older, newer, outsideWindow), txnDate);

        assertThat(selected).isEqualTo(newer);
    }

    @Test
    void selectRate_noRatesInWindow_throwsExchangeRateNotFoundException() {
        LocalDate txnDate = LocalDate.of(2024, 6, 15);
        ExchangeRateRecord outsideWindow = new ExchangeRateRecord("Canada-Dollar", new BigDecimal("1.50"), LocalDate.of(2023, 11, 1));

        assertThatThrownBy(() -> service.selectRate(List.of(outsideWindow), txnDate))
                .isInstanceOf(ExchangeRateNotFoundException.class);
    }
}
