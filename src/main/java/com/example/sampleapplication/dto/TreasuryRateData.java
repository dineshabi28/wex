package com.example.sampleapplication.dto;

public record TreasuryRateData(
        String country_currency_desc,
        String exchange_rate,
        String effective_date
) {
}
