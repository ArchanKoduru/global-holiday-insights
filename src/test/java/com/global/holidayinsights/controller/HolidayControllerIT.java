package com.global.holidayinsights.controller;

import com.global.holidayinsights.dto.CountRequest;
import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ContextConfiguration(initializers = HolidayControllerIT.PropertyOverrideContextInitializer.class)
class HolidayControllerIT {

    private static final int WIREMOCK_PORT = 9561;
    private static final WireMockServer wireMockServer;

    static {
        wireMockServer = new WireMockServer(WIREMOCK_PORT);
        wireMockServer.start();
        configureFor("localhost", WIREMOCK_PORT);
        wireMockServer.addMockServiceRequestListener((request, response) -> {
            System.out.println("WireMock received: " + request.getUrl());
        });

    }

    public static class PropertyOverrideContextInitializer implements ApplicationContextInitializer<ConfigurableApplicationContext> {
        @Override
        public void initialize(ConfigurableApplicationContext applicationContext) {
            TestPropertyValues.of(
                    "nagerdate.base-url=" + wireMockServer.baseUrl()
            ).applyTo(applicationContext.getEnvironment());
        }
    }

    @Autowired
    private WebTestClient webClient;

    @LocalServerPort
    private int port;

    @BeforeEach
    void resetWireMock() {
        wireMockServer.resetAll();
    }

    @AfterAll
    static void stopWireMock() {
        if (wireMockServer.isRunning()) {
            wireMockServer.stop();
        }
    }

    /**
     * Count non-weekend holidays test
     */
    @Test
    void testCountNotWeekend() {
        int year = 2024; // fixed year for deterministic test

        // US holidays: all weekdays
        LocalDate us1 = LocalDate.of(year, 1, 1);  // Monday
        LocalDate us2 = LocalDate.of(year, 7, 4);  // Thursday
        LocalDate us3 = LocalDate.of(year, 12, 25); // Wednesday

        // NL holidays: one weekday, one weekend
        LocalDate nl1 = LocalDate.of(year, 1, 1);  // Monday
        LocalDate nl2 = LocalDate.of(year, 4, 27); // Saturday

        // Stub US holidays
        stubFor(get(urlEqualTo("/PublicHolidays/" + year + "/US"))
                .willReturn(aResponse()
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                                [
                                  {"date":"%s","localName":"New Year's Day","name":"New Year's Day","countryCode":"US"},
                                  {"date":"%s","localName":"Independence Day","name":"Independence Day","countryCode":"US"},
                                  {"date":"%s","localName":"Christmas","name":"Christmas","countryCode":"US"}
                                ]
                                """.formatted(us1, us2, us3))));

        // Stub NL holidays
        stubFor(get(urlEqualTo("/PublicHolidays/" + year + "/NL"))
                .willReturn(aResponse()
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                                [
                                  {"date":"%s","localName":"Nieuwjaarsdag","name":"New Year","countryCode":"NL"},
                                  {"date":"%s","localName":"Koningsdag","name":"King's Day","countryCode":"NL"}
                                ]
                                """.formatted(nl1, nl2))));

        CountRequest request = new CountRequest(year, List.of("US", "NL"));

        webClient.post()
                .uri("/api/v1/holidays/count-not-weekend")
                .bodyValue(request)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.US").isEqualTo(3)  // all US weekdays
                .jsonPath("$.NL").isEqualTo(1); // only Jan 1 is weekday
    }

    /**
     * Last 3 holidays for a country
     */
    @Test
    void testLast3Holidays() {
        int currentYear = LocalDate.now().getYear();
        int previousYear = currentYear - 1;

        // Stub holidays for current and previous year
        stubFor(get(urlPathMatching("/PublicHolidays/\\d{4}/US"))
                .willReturn(aResponse()
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                            [
                              {"date":"%d-12-25","localName":"Christmas","name":"Christmas","countryCode":"US"},
                              {"date":"%d-07-04","localName":"Independence Day","name":"Independence Day","countryCode":"US"},
                              {"date":"%d-01-01","localName":"New Year's Day","name":"New Year's Day","countryCode":"US"},
                              {"date":"%d-12-25","localName":"Christmas","name":"Christmas","countryCode":"US"},
                              {"date":"%d-07-04","localName":"Independence Day","name":"Independence Day","countryCode":"US"},
                              {"date":"%d-01-01","localName":"New Year's Day","name":"New Year's Day","countryCode":"US"}
                            ]
                            """.formatted(currentYear, currentYear, currentYear, previousYear, previousYear, previousYear))));

        // Call your API
        webClient.get()
                .uri("/api/v1/holidays/US/last/3")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$").value(obj -> {
                    @SuppressWarnings("unchecked")
                    List<Map<String, Object>> holidays = (List<Map<String, Object>>) obj;

                    // Assert exactly 3 holidays returned
                    assertEquals(3, holidays.size(), "Should return exactly 3 holidays");

                    // Collect dates and names
                    List<LocalDate> dates = holidays.stream()
                            .map(h -> LocalDate.parse((String) h.get("date")))
                            .toList();

                    List<String> names = holidays.stream()
                            .map(h -> (String) h.get("localName"))
                            .toList();

                    // Check descending order
                    List<LocalDate> sortedDates = dates.stream()
                            .sorted(Comparator.reverseOrder())
                            .toList();
                    assertEquals(sortedDates, dates, "Holidays should be in descending date order");

                    // Check content
                    List<String> expectedNames = List.of("Christmas", "Independence Day", "New Year's Day");
                    assertTrue(names.stream().allMatch(expectedNames::contains),
                            "Returned holidays should be one of the expected 3");
                });
    }



    /**
     * Common holidays between two countries
     */
    @Test
    void testCommonHolidays() {
        int year = 2024;

        LocalDate commonDate = LocalDate.of(year, 1, 1);
        LocalDate nlOther = LocalDate.of(year, 4, 27);

        // Stub US holidays
        stubFor(get(urlEqualTo("/PublicHolidays/" + year + "/US"))
                .willReturn(aResponse()
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                                [
                                  {"date":"%s","localName":"New Year's Day","name":"New Year's Day","countryCode":"US"},
                                  {"date":"%s","localName":"Independence Day","name":"Independence Day","countryCode":"US"},
                                  {"date":"%s","localName":"Christmas","name":"Christmas","countryCode":"US"}
                                ]
                                """.formatted(commonDate, LocalDate.of(year, 7, 4), LocalDate.of(year, 12, 25)))));

        // Stub NL holidays
        stubFor(get(urlEqualTo("/PublicHolidays/" + year + "/NL"))
                .willReturn(aResponse()
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                                [
                                  {"date":"%s","localName":"Nieuwjaarsdag","name":"New Year","countryCode":"NL"},
                                  {"date":"%s","localName":"Koningsdag","name":"King's Day","countryCode":"NL"}
                                ]
                                """.formatted(commonDate, nlOther))));

        webClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/api/v1/holidays/" + year + "/common")
                        .queryParam("c1", "US")
                        .queryParam("c2", "NL")
                        .build())
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$[0].date").isEqualTo(commonDate.toString())
                .jsonPath("$[0].localNames.US").isEqualTo("New Year's Day")
                .jsonPath("$[0].localNames.NL").isEqualTo("Nieuwjaarsdag");
    }
}
