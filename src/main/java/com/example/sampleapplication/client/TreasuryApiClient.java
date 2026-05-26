package com.example.sampleapplication.client;

import com.example.sampleapplication.dto.ExchangeRateRecord;
import com.example.sampleapplication.dto.TreasuryApiResponse;
import com.example.sampleapplication.exception.ExchangeRateServiceException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;

@Component
public class TreasuryApiClient {

    private static final Logger log = LoggerFactory.getLogger(TreasuryApiClient.class);

    private final RestClient restClient;

    public TreasuryApiClient(
            @Value("${treasury.api.base-url}") String baseUrl,
            @Value("${treasury.api.timeout-seconds}") int timeoutSeconds) {

        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(timeoutSeconds * 1000);
        requestFactory.setReadTimeout(timeoutSeconds * 1000);

        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
    }

    @Cacheable(value = "exchangeRates", key = "#countryCurrency + ':' + #fromDate + ':' + #toDate")
    @CircuitBreaker(name = "treasuryApi", fallbackMethod = "handleCircuitBreakerOpen")
    @Retry(name = "treasuryApi")
    public List<ExchangeRateRecord> fetchExchangeRates(String countryCurrency, LocalDate fromDate, LocalDate toDate) {
        log.info("Cache miss for exchange rates - currency='{}', from={}, to={}", countryCurrency, fromDate, toDate);
        log.info("Fetching exchange rates from Treasury API - currency='{}', from={}, to={}", countryCurrency, fromDate, toDate);

        String filter = String.format("country_currency_desc:eq:%s,effective_date:gte:%s,effective_date:lte:%s",
                countryCurrency,
                fromDate.format(DateTimeFormatter.ISO_LOCAL_DATE),
                toDate.format(DateTimeFormatter.ISO_LOCAL_DATE));

        TreasuryApiResponse response;
        try {
            response = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .queryParam("filter", filter)
                            .queryParam("sort", "-effective_date")
                            .queryParam("page[size]", "1")
                            .build())
                    .retrieve()
                    .body(TreasuryApiResponse.class);
        } catch (ExchangeRateServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error("Treasury API call failed - currency='{}', error: {}", countryCurrency, e.getMessage());
            throw e;
        }

        if (response == null || response.data() == null) {
            log.info("Treasury API returned no data for '{}'", countryCurrency);
            return Collections.emptyList();
        }

        try {
            List<ExchangeRateRecord> records = response.data().stream()
                    .map(data -> new ExchangeRateRecord(
                            data.country_currency_desc(),
                            new BigDecimal(data.exchange_rate()),
                            LocalDate.parse(data.effective_date())))
                    .toList();

            log.info("Treasury API returned {} rate records for '{}'", records.size(), countryCurrency);
            return records;
        } catch (Exception e) {
            log.error("Failed to parse Treasury API response - currency='{}', error: {}", countryCurrency, e.getMessage());
            throw new ExchangeRateServiceException("Failed to process exchange rate data");
        }
    }

    private List<ExchangeRateRecord> handleCircuitBreakerOpen(String countryCurrency, LocalDate fromDate, LocalDate toDate, Throwable t) {
        log.error("Circuit breaker OPEN for Treasury API - currency='{}', cause: {}", countryCurrency, t.getMessage());
        throw new ExchangeRateServiceException("Exchange rate service is currently unavailable");
    }
}
