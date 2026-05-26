package com.example.sampleapplication.integration;

import com.example.sampleapplication.dto.PurchaseTransactionRequest;
import com.example.sampleapplication.entity.PurchaseTransaction;
import com.example.sampleapplication.service.PurchaseTransactionService;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Integration test using Testcontainers with a real PostgreSQL database.
 */
@SpringBootTest
@Testcontainers
@Tag("integration")
class PostgresIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    }

    @Autowired
    private PurchaseTransactionService transactionService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void flywayMigrationAppliesSuccessfully() {
        // Verify the purchase_transaction table exists by querying information_schema
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_name = 'purchase_transaction'",
                Integer.class);
        assertThat(count).isEqualTo(1);
    }

    @Test
    void transactionCanBeCreatedAndRetrieved() {
        PurchaseTransactionRequest request = new PurchaseTransactionRequest(
                "Integration test purchase",
                LocalDate.of(2024, 1, 15),
                new BigDecimal("49.99")
        );

        PurchaseTransaction created = transactionService.createTransaction(request);
        assertThat(created.getId()).isNotNull();
        assertThat(created.getDescription()).isEqualTo("Integration test purchase");
        assertThat(created.getAmount()).isEqualByComparingTo("49.99");

        Optional<PurchaseTransaction> retrieved = transactionService.getTransaction(created.getId());
        assertThat(retrieved).isPresent();
        assertThat(retrieved.get().getId()).isEqualTo(created.getId());
        assertThat(retrieved.get().getDescription()).isEqualTo("Integration test purchase");
        assertThat(retrieved.get().getTransactionDate()).isEqualTo(LocalDate.of(2024, 1, 15));
        assertThat(retrieved.get().getAmount()).isEqualByComparingTo("49.99");
    }

    @Test
    void databaseConstraintRejectsDescriptionOver50Characters() {
        String longDescription = "A".repeat(51);

        // Insert directly via JDBC to bypass service-level validation and test DB constraint
        UUID id = UUID.randomUUID();
        assertThatThrownBy(() ->
                jdbcTemplate.update(
                        "INSERT INTO purchase_transaction (id, description, transaction_date, amount) VALUES (?, ?, ?, ?)",
                        id, longDescription, LocalDate.of(2024, 1, 15), new BigDecimal("10.00"))
        ).hasMessageContaining("value too long");
    }
}
