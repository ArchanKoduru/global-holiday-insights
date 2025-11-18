# Global Holiday Insights

`global-holiday-insights` is a reactive Spring Boot application that fetches public holiday information from [Nager.Date API](https://date.nager.at) and exposes endpoints to:

- Retrieve the last N holidays for a country.
- Count holidays that do not fall on weekends.
- Identify common holidays between two countries.

The application uses **WebFlux**, **Caffeine caching**, and **reactive programming** for efficient API calls.

---

## Table of Contents

- [Features](#features)
- [Requirements](#requirements)
- [Configuration](#configuration)
    - [Production](#production)
    - [Test](#test)
- [Running the Application](#running-the-application)
- [API Endpoints](#api-endpoints)
- [Caching](#caching)
- [Error Handling](#error-handling)
- [Testing](#testing)

---

## Features

- Reactive calls to Nager.Date API via `WebClient`.
- Retry and timeout handling for external API failures.
- Caffeine caching for frequent requests.
- Integration tests with **WireMock** for reliable offline testing.
- Spring Boot WebFlux and Springdoc OpenAPI integration.

---

## Requirements

- Java 21+
- Gradle 8+
- Internet connection (for production API calls)
- Optional: Docker (for containerized testing, if needed)

---

## Configuration

The application supports **profile-specific configuration** via YAML files.

### Production Configuration (`application.yml` or `application-prod.yml`)

```yaml
server:
  port: 8080

nagerdate:
  base-url: "https://date.nager.at/api/v1"
  connect-timeout-ms: 2000
  read-timeout-ms: 5000

holiday:
  paths:
    last-holidays: "/api/v1/holidays/{countryCode}/last/{limit}"
    count-not-weekend: "/api/v1/holidays/count-not-weekend"
    common-holidays: "/api/v1/holidays/{year}/common"
  cache:
    name: "holidaysByYearAndCountry"
    ttl-minutes: 60
    max-size: 500

spring:
  cache:
    type: caffeine

springdoc:
  api-docs:
    enabled: true
    cache:
      disabled: false
```


### Test Configuration (`application-test.yml`)
```yaml
server:
  port: 0   # random port to avoid collisions

nagerdate:
  base-url: "http://localhost:0"  # placeholder, will be overridden by WireMock
  connect-timeout-ms: 500
  read-timeout-ms: 1000

holiday:
  cache:
    name: "holidaysByYearAndCountry"
    ttl-minutes: 1
    max-size: 10

spring:
  cache:
    type: caffeine

springdoc:
  api-docs.enabled: false
```
---

### Running the Application
Local
./gradlew bootRun


The app will start on port 8080 by default (or random port if test profile).

Build
./gradlew clean build

---
---


## API Endpoints

| Method | Endpoint | Description | Request Body / Params |
|--------|---------|------------|----------------------|
| GET    | `/api/v1/holidays/{countryCode}/last/{limit}` | Last N holidays for a country | Path: `countryCode`, `limit` |
| POST   | `/api/v1/holidays/count-not-weekend` | Count holidays not on weekends | JSON: `{"year":2024,"countryCodes":["US","NL"]}` |
| GET    | `/api/v1/holidays/{year}/common?c1=US&c2=NL` | Common holidays between two countries | Query: `c1`, `c2` |

---

## Caching

Configured via `CacheConfig`:

- **Cache name:** `holidaysByYearAndCountry`
- **Default TTL:** 1 hour in production, 1 minute in tests
- Null values are **not cached**

---

## Error Handling

Handled globally via `GlobalExceptionHandler`:

- `NagerClientException` → HTTP 503
- `WebClientResponseException` → HTTP status returned by Nager API
- Generic exceptions → HTTP 500

---

## Testing

- Uses **JUnit 5** with **WebTestClient** for reactive API tests
- **WireMock** simulates Nager.Date API responses
- Test YAML (`application-test.yml`) overrides `nagerdate.base-url` and sets `server.port=0` for isolation
- Caching is minimal to speed up tests

```bash
./gradlew clean test
```

All tests pass with the test configuration.

---

## Notes

- Use **profile-specific YAML** (`application-prod.yml`, `application-test.yml`) to separate production and testing concerns
- Avoid putting `spring.profiles` inside the `spring:` block. Instead, use:

```bash
-Dspring.profiles.active=test
```

- WebClient is **reactive** and supports retries, timeouts, and structured logging

---

