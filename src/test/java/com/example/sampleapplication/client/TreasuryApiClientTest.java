package com.example.sampleapplication.client;

import com.example.sampleapplication.dto.ExchangeRateRecord;
import com.example.sampleapplication.exception.ExchangeRateServiceException;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests for TreasuryApiClient testing query param construction,
 * response parsing, and error handling.
 *
 * Requirements: 2.1, 5.3
 */
class TreasuryApiClientTest {

    private MockWebServer mockWebServer;
    private TreasuryApiClient client;

    @BeforeEach
    void setUp() throws IOException {
        mockWebServer = new MockWebServer();
        mockWebServer.start();

        String baseUrl = mockWebServer.url("/").toString();
        client = new TreasuryApiClient(baseUrl, 5);
    }

    @AfterEach
    void tearDown() throws IOException {
        mockWebServer.shutdown();
    }

    @Test
    void fetchExchangeRates_constructsCorrectQueryParameters() throws Exception {
        String responseBody = """
                {
                  "data": [
                    {
                      "country_currency_desc": "Canada-Dollar",
                      "exchange_rate": "1.44",
                      "effective_date": "2024-06-10"
                    }
                  ]
                }
                """;

        mockWebServer.enqueue(new MockResponse()
                .setBody(responseBody)
                .setHeader("Content-Type", "application/json"));

        LocalDate fromDate = LocalDate.of(2023, 12, 15);
        LocalDate toDate = LocalDate.of(2024, 6, 15);

        client.fetchExchangeRates("Canada-Dollar", fromDate, toDate);

        RecordedRequest request = mockWebServer.takeRequest();
        String requestUrl = request.getPath();

        // Verify filter parameter contains the correct filter expression
        assertThat(requestUrl).contains("filter=");
        assertThat(requestUrl).contains("country_currency_desc");
        assertThat(requestUrl).contains("Canada-Dollar");
        assertThat(requestUrl).contains("effective_date");
        assertThat(requestUrl).contains("2023-12-15");
        assertThat(requestUrl).contains("2024-06-15");
        // Verify sort parameter
        assertThat(requestUrl).contains("sort=-effective_date");
        // Verify page size parameter (may be encoded as page%5Bsize%5D or page[size])
        assertThat(requestUrl.contains("page%5Bsize%5D=1") || requestUrl.contains("page[size]=1")).isTrue();
    }

    @Test
    void fetchExchangeRates_parsesResponseCorrectly() {
        String responseBody = """
                {
                  "data": [
                    {
                      "country_currency_desc": "Canada-Dollar",
                      "exchange_rate": "1.44",
                      "effective_date": "2024-06-10"
                    }
                  ]
                }
                """;

        mockWebServer.enqueue(new MockResponse()
                .setBody(responseBody)
                .setHeader("Content-Type", "application/json"));

        List<ExchangeRateRecord> records = client.fetchExchangeRates(
                "Canada-Dollar",
                LocalDate.of(2023, 12, 15),
                LocalDate.of(2024, 6, 15));

        assertThat(records).hasSize(1);
        ExchangeRateRecord record = records.get(0);
        assertThat(record.countryCurrencyDesc()).isEqualTo("Canada-Dollar");
        assertThat(record.exchangeRate()).isEqualByComparingTo(new BigDecimal("1.44"));
        assertThat(record.effectiveDate()).isEqualTo(LocalDate.of(2024, 6, 10));
    }

    @Test
    void fetchExchangeRates_emptyDataArray_returnsEmptyList() {
        String responseBody = """
                {
                  "data": []
                }
                """;

        mockWebServer.enqueue(new MockResponse()
                .setBody(responseBody)
                .setHeader("Content-Type", "application/json"));

        List<ExchangeRateRecord> records = client.fetchExchangeRates(
                "Unknown-Currency",
                LocalDate.of(2023, 12, 15),
                LocalDate.of(2024, 6, 15));

        assertThat(records).isEmpty();
    }

    @Test
    void fetchExchangeRates_nullResponse_returnsEmptyList() {
        mockWebServer.enqueue(new MockResponse()
                .setBody("null")
                .setHeader("Content-Type", "application/json"));

        List<ExchangeRateRecord> records = client.fetchExchangeRates(
                "Canada-Dollar",
                LocalDate.of(2023, 12, 15),
                LocalDate.of(2024, 6, 15));

        assertThat(records).isEmpty();
    }

    @Test
    void fetchExchangeRates_malformedJson_throwsExchangeRateServiceException() {
        String malformedBody = """
                {
                  "data": [
                    {
                      "country_currency_desc": "Canada-Dollar",
                      "exchange_rate": "not-a-number",
                      "effective_date": "2024-06-10"
                    }
                  ]
                }
                """;

        mockWebServer.enqueue(new MockResponse()
                .setBody(malformedBody)
                .setHeader("Content-Type", "application/json"));

        assertThatThrownBy(() -> client.fetchExchangeRates(
                "Canada-Dollar",
                LocalDate.of(2023, 12, 15),
                LocalDate.of(2024, 6, 15)))
                .isInstanceOf(ExchangeRateServiceException.class)
                .hasMessage("Failed to process exchange rate data");
    }

    @Test
    void fetchExchangeRates_invalidDateFormat_throwsExchangeRateServiceException() {
        String responseBody = """
                {
                  "data": [
                    {
                      "country_currency_desc": "Canada-Dollar",
                      "exchange_rate": "1.44",
                      "effective_date": "invalid-date"
                    }
                  ]
                }
                """;

        mockWebServer.enqueue(new MockResponse()
                .setBody(responseBody)
                .setHeader("Content-Type", "application/json"));

        assertThatThrownBy(() -> client.fetchExchangeRates(
                "Canada-Dollar",
                LocalDate.of(2023, 12, 15),
                LocalDate.of(2024, 6, 15)))
                .isInstanceOf(ExchangeRateServiceException.class)
                .hasMessage("Failed to process exchange rate data");
    }
}
