# Sample Application

A Spring Boot REST API for managing purchase transactions with currency conversion capabilities. The application stores purchase transactions in US dollars and can convert them to foreign currencies using exchange rates from the US Treasury Fiscal Data API.

## What This Application Does

- **Store purchase transactions** with a description, transaction date, and amount in USD
- **Retrieve transactions** by their unique identifier
- **Convert transaction amounts** to foreign currencies using official US Treasury exchange rates
- **Resilient external API calls** with retry logic and circuit breaker pattern

## Architecture

```mermaid
sequenceDiagram
    participant Client
    participant Controller
    participant Service
    participant Repository
    participant DB[(PostgreSQL)]
    participant TreasuryAPI[US Treasury API]

    Note over Client,TreasuryAPI: Create Transaction
    Client->>Controller: POST /api/transactions
    Controller->>Service: createTransaction(request)
    Service->>Service: validate & round amount
    Service->>Repository: save(transaction)
    Repository->>DB: INSERT
    DB-->>Repository: saved entity
    Repository-->>Service: PurchaseTransaction
    Service-->>Controller: PurchaseTransaction
    Controller-->>Client: 201 Created + JSON

    Note over Client,TreasuryAPI: Retrieve Transaction
    Client->>Controller: GET /api/transactions/{id}
    Controller->>Repository: findById(id)
    Repository->>DB: SELECT
    DB-->>Repository: entity
    Repository-->>Controller: PurchaseTransaction
    Controller-->>Client: 200 OK + JSON

    Note over Client,TreasuryAPI: Currency Conversion
    Client->>Controller: GET /api/transactions/{id}/conversion?currency=X
    Controller->>Repository: findById(id)
    Repository->>DB: SELECT
    DB-->>Repository: PurchaseTransaction
    Controller->>Service: convert(id, currency)
    Service->>TreasuryAPI: GET rates (with retry + circuit breaker)
    TreasuryAPI-->>Service: exchange rate data
    Service->>Service: amount × rate, round to 2dp
    Service-->>Controller: ConvertedTransactionResponse
    Controller-->>Client: 200 OK + JSON
```

## Tech Stack

- Java 21
- Spring Boot 3.4.1
- Spring Data JPA
- PostgreSQL 16 (via Docker Compose)
- Flyway (database migrations)
- Resilience4j (circuit breaker + retry)
- JaCoCo (code coverage)
- jqwik (property-based testing)

## Prerequisites

- Java 21+
- Maven 3.9+
- Docker & Docker Compose

## Running the Application

You have two options: run locally for development, or run everything in Docker containers.

### Option A: Local Development (app on host, DB in Docker)

This is the standard dev workflow — you run the app with Maven and only PostgreSQL runs in Docker.

```bash
# Start PostgreSQL only
docker compose up -d

# Start the app
mvn spring-boot:run
```

The application starts on `http://localhost:8080`.

### Option B: Fully Containerized (app + DB in Docker)

This simulates a production-like environment. Both the app and database run as Docker containers.

```bash
# Build and start everything
docker compose -f docker-compose.prod.yml up -d

# Check logs
docker compose -f docker-compose.prod.yml logs -f app
```

The application starts on `http://localhost:8080`.

To rebuild after code changes:
```bash
docker compose -f docker-compose.prod.yml up -d --build
```

### Stopping

```bash
# Option A: Stop DB only
docker compose down

# Option B: Stop everything (containerized)
docker compose -f docker-compose.prod.yml down

# Remove database data too
docker compose -f docker-compose.prod.yml down -v
```

## Monitoring and Documentation

Once the application is running (either locally or containerized), the following endpoints are available:

| Endpoint | URL | Description |
|----------|-----|-------------|
| Swagger UI | http://localhost:8080/swagger-ui.html | Interactive API documentation and testing interface |
| OpenAPI Spec | http://localhost:8080/v3/api-docs | Raw OpenAPI 3.0 JSON specification |
| Health Check | http://localhost:8080/actuator/health | Application health status (used by container orchestrators) |
| Info | http://localhost:8080/actuator/info | Application metadata |

In a production/containerized environment, replace `localhost:8080` with your deployed host and port.

The health endpoint returns `{"status":"UP"}` when the application and database are healthy. Use this for Kubernetes liveness/readiness probes or Docker health checks.

## Authentication

The API uses HTTP Basic Authentication. All `/api/**` endpoints require valid credentials. Monitoring and documentation endpoints are publicly accessible.

**Default users:**

| Username | Password | Role |
|----------|----------|------|
| admin | secret123 | ADMIN |
| user | password | USER |

**Authenticated request:**
```bash
curl -u admin:secret123 -X POST http://localhost:8080/api/transactions \
  -H "Content-Type: application/json" \
  -H "X-Correlation-Id: auth-test-001" \
  -d '{"description":"Authenticated purchase","transactionDate":"2025-01-15","amount":50.00}'
```

**Unauthenticated request (returns 401):**
```bash
curl http://localhost:8080/api/transactions
# Response: 401 Unauthorized
```

**Public endpoints (no auth required):**
- `/actuator/health` — Health check
- `/swagger-ui.html` — API documentation
- `/v3/api-docs` — OpenAPI specification

## Caching

Exchange rates from the Treasury API are cached in-memory using Caffeine to reduce external API calls and improve response times.

**Configuration:**
- Cache TTL: 1 hour (exchange rates are published quarterly, so this is conservative)
- Max entries: 100 (bounded memory usage)
- Cache key: `{currency}:{fromDate}:{toDate}`

**How to verify caching works:**

1. Make a conversion request:
```bash
curl -u admin:secret123 -H "X-Correlation-Id: first-call" \
  "http://localhost:8080/api/transactions/{id}/conversion?currency=Canada-Dollar"
```

2. Check the logs — you'll see the Treasury API call:
```
[first-call] INFO TreasuryApiClient - Cache miss for exchange rates - currency='Canada-Dollar'...
[first-call] INFO TreasuryApiClient - Fetching exchange rates from Treasury API...
[first-call] INFO TreasuryApiClient - Treasury API returned 1 rate records...
```

3. Make the same request again (same transaction, same currency):
```bash
curl -u admin:secret123 -H "X-Correlation-Id: second-call" \
  "http://localhost:8080/api/transactions/{id}/conversion?currency=Canada-Dollar"
```

4. Check the logs — NO Treasury API call this time (cache hit):
```
[second-call] INFO CurrencyConversionService - Converting transaction...
[second-call] INFO CurrencyConversionService - Conversion complete...
```
Notice there's no "Fetching exchange rates from Treasury API" log line — the cached result was used.

5. Try a different currency to see a cache miss:
```bash
curl -u admin:secret123 -H "X-Correlation-Id: third-call" \
  "http://localhost:8080/api/transactions/{id}/conversion?currency=Japan-Yen"
```
This will show the Treasury API call in logs again (different cache key).

**Cache is disabled in tests** (`spring.cache.type=none`) to ensure test isolation.

## Circuit Breaker Testing

The application uses Resilience4j circuit breaker to protect against Treasury API failures. To test it manually:

**1. Start the app with a broken Treasury API URL:**
```bash
mvn spring-boot:run -Dspring-boot.run.arguments="--treasury.api.base-url=https://api.fiscaldata.treasury.gov/nonexistent"
```

**2. Create a transaction (if you don't have one already):**
```bash
curl -u admin:secret123 -X POST http://localhost:8080/api/transactions \
  -H "Content-Type: application/json" \
  -H "X-Correlation-Id: cb-setup" \
  -d '{"description":"Circuit breaker test","transactionDate":"2025-01-15","amount":100.00}'
```

**3. Make 5+ conversion requests rapidly** (use the ID from step 2):
```bash
for i in {1..6}; do
  curl -u admin:secret123 -w "\n%{http_code}\n" -H "X-Correlation-Id: cb-test-$i" \
    "http://localhost:8080/api/transactions/{id}/conversion?currency=Canada-Dollar"
  echo "---"
done
```

**4. Observe the behavior in logs:**

- **Requests 1–5** (circuit CLOSED): Each request retries 3 times, takes ~15 seconds, returns 502:
  ```
  ERROR TreasuryApiClient - Treasury API call failed...
  ```
- **Request 6+** (circuit OPEN): Fails instantly with 502, no HTTP calls:
  ```
  ERROR TreasuryApiClient - Circuit breaker OPEN for Treasury API...
  ```
- **After 30 seconds**: Circuit goes HALF-OPEN, allows 3 test requests through

**5. Restart with correct URL to resume normal operation:**
```bash
mvn spring-boot:run
```

## API Endpoints

All API requests support an optional `X-Correlation-Id` header for distributed tracing. If provided, the same value is echoed back in the response. If omitted, the server generates a UUID automatically. The correlation ID appears in all application logs for that request.

### POST /api/transactions — Create a Transaction

**Request:**
```bash
curl -u admin:secret123 -X POST http://localhost:8080/api/transactions \
  -H "Content-Type: application/json" \
  -H "X-Correlation-Id: txn-create-001" \
  -d '{
    "description": "Office supplies",
    "transactionDate": "2025-01-15",
    "amount": 150.75
  }'
```

**Response (201 Created):**

Headers: `X-Correlation-Id: txn-create-001`
```json
{
  "id": "a1b2c3d4-e5f6-7890-abcd-ef1234567890",
  "description": "Office supplies",
  "transactionDate": "2025-01-15",
  "amount": 150.75
}
```

**More examples:**
```bash
# Business lunch
curl -u admin:secret123 -X POST http://localhost:8080/api/transactions \
  -H "Content-Type: application/json" \
  -H "X-Correlation-Id: txn-create-002" \
  -d '{"description":"Business lunch","transactionDate":"2025-02-20","amount":42.50}'

# Software subscription
curl -u admin:secret123 -X POST http://localhost:8080/api/transactions \
  -H "Content-Type: application/json" \
  -H "X-Correlation-Id: txn-create-003" \
  -d '{"description":"Software subscription","transactionDate":"2025-03-10","amount":299.99}'

# Travel expense
curl -u admin:secret123 -X POST http://localhost:8080/api/transactions \
  -H "Content-Type: application/json" \
  -H "X-Correlation-Id: txn-create-004" \
  -d '{"description":"Travel expense","transactionDate":"2024-12-01","amount":1250.00}'

# Amount with rounding (42.567 → 42.57)
curl -u admin:secret123 -X POST http://localhost:8080/api/transactions \
  -H "Content-Type: application/json" \
  -H "X-Correlation-Id: txn-create-005" \
  -d '{"description":"Rounded amount","transactionDate":"2025-01-10","amount":42.567}'
```

### GET /api/transactions/{id} — Retrieve a Transaction

```bash
curl -u admin:secret123 -H "X-Correlation-Id: txn-get-001" http://localhost:8080/api/transactions/{id}
```

**Response (200 OK):**

Headers: `X-Correlation-Id: txn-get-001`
```json
{
  "id": "a1b2c3d4-e5f6-7890-abcd-ef1234567890",
  "description": "Office supplies",
  "transactionDate": "2025-01-15",
  "amount": 150.75
}
```

### GET /api/transactions/{id}/conversion?currency={country-currency} — Convert to Foreign Currency

```bash
# Convert to Canadian Dollar
curl -u admin:secret123 -H "X-Correlation-Id: convert-001" \
  "http://localhost:8080/api/transactions/{id}/conversion?currency=Canada-Dollar"

# Convert to Euro
curl -u admin:secret123 -H "X-Correlation-Id: convert-002" \
  "http://localhost:8080/api/transactions/{id}/conversion?currency=Euro%20Zone-Euro"

# Convert to British Pound
curl -u admin:secret123 -H "X-Correlation-Id: convert-003" \
  "http://localhost:8080/api/transactions/{id}/conversion?currency=United%20Kingdom-Pound"

# Convert to Japanese Yen
curl -u admin:secret123 -H "X-Correlation-Id: convert-004" \
  "http://localhost:8080/api/transactions/{id}/conversion?currency=Japan-Yen"

# Convert to Australian Dollar
curl -u admin:secret123 -H "X-Correlation-Id: convert-005" \
  "http://localhost:8080/api/transactions/{id}/conversion?currency=Australia-Dollar"

# Convert to Swiss Franc
curl -u admin:secret123 -H "X-Correlation-Id: convert-006" \
  "http://localhost:8080/api/transactions/{id}/conversion?currency=Switzerland-Franc"

# Convert to Indian Rupee
curl -u admin:secret123 -H "X-Correlation-Id: convert-007" \
  "http://localhost:8080/api/transactions/{id}/conversion?currency=India-Rupee"

# Convert to Mexican Peso
curl -u admin:secret123 -H "X-Correlation-Id: convert-008" \
  "http://localhost:8080/api/transactions/{id}/conversion?currency=Mexico-Peso"
```

**Response (200 OK):**
```json
{
  "id": "a1b2c3d4-e5f6-7890-abcd-ef1234567890",
  "description": "Office supplies",
  "transactionDate": "2025-01-15",
  "originalCurrency": "USD",
  "originalAmount": 150.75,
  "targetCurrency": "Canada-Dollar",
  "exchangeRate": 1.44,
  "convertedAmount": 217.08
}
```

## Error Cases

### Invalid description (too long)
```bash
curl -u admin:secret123 -X POST http://localhost:8080/api/transactions \
  -H "Content-Type: application/json" \
  -H "X-Correlation-Id: error-001" \
  -d '{"description":"This description is way too long and exceeds the fifty character limit","transactionDate":"2025-01-15","amount":10.00}'
```
**Response (400):** `{"message":"Validation failed","errors":[{"field":"description","message":"Description must not exceed 50 characters"}]}`

### Missing description
```bash
curl -u admin:secret123 -X POST http://localhost:8080/api/transactions \
  -H "Content-Type: application/json" \
  -H "X-Correlation-Id: error-002" \
  -d '{"transactionDate":"2025-01-15","amount":10.00}'
```
**Response (400):** `{"message":"Validation failed","errors":[{"field":"description","message":"Description is required"}]}`

### Negative amount
```bash
curl -u admin:secret123 -X POST http://localhost:8080/api/transactions \
  -H "Content-Type: application/json" \
  -H "X-Correlation-Id: error-003" \
  -d '{"description":"Test","transactionDate":"2025-01-15","amount":-5.00}'
```
**Response (400):** `{"message":"Validation failed","errors":[{"field":"amount","message":"Amount must be a positive value"}]}`

### Future date
```bash
curl -u admin:secret123 -X POST http://localhost:8080/api/transactions \
  -H "Content-Type: application/json" \
  -H "X-Correlation-Id: error-004" \
  -d '{"description":"Future purchase","transactionDate":"2030-01-01","amount":10.00}'
```
**Response (400):** `{"message":"Transaction date must not be in the future","errors":[]}`

### Transaction not found
```bash
curl -u admin:secret123 -H "X-Correlation-Id: error-005" \
  http://localhost:8080/api/transactions/00000000-0000-0000-0000-000000000000
```
**Response (404):** `{"message":"No transaction found for identifier: 00000000-0000-0000-0000-000000000000","errors":[]}`

### Invalid UUID format
```bash
curl -u admin:secret123 -H "X-Correlation-Id: error-006" \
  http://localhost:8080/api/transactions/not-a-uuid
```
**Response (400):** `{"message":"Transaction identifier format is invalid","errors":[]}`

### Missing currency parameter
```bash
curl -u admin:secret123 -H "X-Correlation-Id: error-007" \
  "http://localhost:8080/api/transactions/{id}/conversion"
```
**Response (400):** `{"message":"Country-currency is required","errors":[]}`

### Unsupported or unavailable currency
```bash
curl -u admin:secret123 -H "X-Correlation-Id: error-008" \
  "http://localhost:8080/api/transactions/{id}/conversion?currency=Nonexistent-Currency"
```
**Response (400):** `{"message":"The purchase cannot be converted to the target currency","errors":[]}`

### No exchange rate within 6 months of transaction date
```bash
# First, create a transaction with a very old date
curl -u admin:secret123 -X POST http://localhost:8080/api/transactions \
  -H "Content-Type: application/json" \
  -H "X-Correlation-Id: error-009" \
  -d '{"description":"Old transaction","transactionDate":"1990-01-15","amount":100.00}'

# Then try to convert it — Treasury API has no data from 1989-1990
curl -u admin:secret123 -H "X-Correlation-Id: error-010" -w "\n%{http_code}\n" \
  "http://localhost:8080/api/transactions/{id}/conversion?currency=Canada-Dollar"
```
**Response (400):** `{"message":"The purchase cannot be converted to the target currency","errors":[]}`

This tests the scenario where the currency is valid (Canada-Dollar exists in the Treasury API) but no exchange rate record exists within 6 months of the transaction date.

### Treasury API unavailable
If the Treasury API is down or unreachable:

**Response (502):** `{"message":"Exchange rate service is currently unavailable","errors":[]}`

## Running Tests

```bash
# Run all tests (excludes smoke tests)
mvn test

# Run tests with code coverage report
mvn test jacoco:report
# Report at: target/site/jacoco/index.html

# Run only smoke tests (calls real Treasury API, needs internet)
mvn test -Psmoke

# Run a specific test class
mvn test -Dtest=PurchaseTransactionControllerTest

# Run a specific test method
mvn test -Dtest=PurchaseTransactionControllerTest#createTransaction_validRequest_returns201
```

## Supported Currencies

The currency parameter uses the Treasury API's country-currency format. Common values:

| Currency | Parameter Value |
|----------|----------------|
| Canadian Dollar | `Canada-Dollar` |
| Euro | `Euro Zone-Euro` |
| British Pound | `United Kingdom-Pound` |
| Japanese Yen | `Japan-Yen` |
| Australian Dollar | `Australia-Dollar` |
| Swiss Franc | `Switzerland-Franc` |
| Indian Rupee | `India-Rupee` |
| Mexican Peso | `Mexico-Peso` |
| Brazilian Real | `Brazil-Real` |
| Chinese Yuan | `China-Yuan` |
| South Korean Won | `Korea-Won` |
| Singapore Dollar | `Singapore-Dollar` |

The exchange rate used is the most recent one effective within 6 months prior to the transaction date.
