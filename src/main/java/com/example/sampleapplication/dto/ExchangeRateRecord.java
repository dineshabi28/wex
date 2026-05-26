package com.example.sampleapplication.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ExchangeRateRecord(
        String countryCurrencyDesc,
        BigDecimal exchangeRate,
        LocalDate effectiveDate
) {
}
