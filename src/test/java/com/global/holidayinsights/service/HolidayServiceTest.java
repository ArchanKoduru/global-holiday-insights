package com.global.holidayinsights.service;

import com.global.holidayinsights.client.NagerDateClient;
import com.global.holidayinsights.dto.HolidayDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.*;

class HolidayServiceTest {

    private NagerDateClient client;
    private HolidayService service;

    @BeforeEach
    void setUp() {
        client = Mockito.mock(NagerDateClient.class);
        service = new HolidayService(client);
    }

    // =========================
    // Test getNonWeekendHolidaysForYearAndCountry
    // =========================

    @Test
    void testGetNonWeekendHolidays_filtersWeekends() {
        Mockito.when(client.getPublicHolidays(2025, "US"))
                .thenReturn(Flux.just(
                        new HolidayDto(LocalDate.of(2025, 1, 1), "New Year", "New Year", "US"), // Wed
                        new HolidayDto(LocalDate.of(2025, 1, 4), "Weekend Holiday", "Weekend Holiday", "US") // Sat
                ));

        StepVerifier.create(service.getNonWeekendHolidaysForYearAndCountry(2025, "US"))
                .expectNext(1) // only the weekday
                .verifyComplete();
    }

    @Test
    void testGetNonWeekendHolidays_emptyList() {
        when(client.getPublicHolidays(2025, "US")).thenReturn(Flux.empty());

        StepVerifier.create(service.getNonWeekendHolidaysForYearAndCountry(2025, "US"))
                .expectNext(0)
                .verifyComplete();
    }

    @Test
    void testGetNonWeekendHolidays_clientError() {
        when(client.getPublicHolidays(2025, "US")).thenReturn(Flux.error(new RuntimeException("API down")));

        StepVerifier.create(service.getNonWeekendHolidaysForYearAndCountry(2025, "US"))
                .expectNext(0) // fallback due to onErrorReturn
                .verifyComplete();
    }

    // =========================
    // Test lastHolidays
    // =========================

    @Test
    void testLastHolidays_returnsLatestDescending() {
        LocalDate today = LocalDate.of(2025, 7, 5);

        when(client.getPublicHolidays(2025, "US")).thenReturn(Flux.just(
                new HolidayDto(LocalDate.of(2025, 1, 1), "New Year", "New Year", "US"),
                new HolidayDto(LocalDate.of(2025, 7, 4), "Independence Day", "Independence Day", "US"),
                new HolidayDto(LocalDate.of(2025, 12, 25), "Christmas", "Christmas", "US") // future
        ));
        when(client.getPublicHolidays(2024, "US")).thenReturn(Flux.just(
                new HolidayDto(LocalDate.of(2024, 12, 25), "Christmas", "Christmas", "US")
        ));

        StepVerifier.create(service.lastHolidays("US", 2))
                .expectNextMatches(list ->
                        list.size() == 2 &&
                                list.get(0).date().equals(LocalDate.of(2025, 7, 4)) &&
                                list.get(1).date().equals(LocalDate.of(2025, 1, 1))
                )
                .verifyComplete();
    }

    // =========================
    // Test countNonWeekendHolidays
    // =========================

    @Test
    void testCountNonWeekendHolidays_multipleCountries() {
        when(client.getPublicHolidays(2025, "US"))
                .thenReturn(Flux.just(
                        new HolidayDto(LocalDate.of(2025,1,1),"New Year","New Year","US"),
                        new HolidayDto(LocalDate.of(2025,1,4),"Weekend","Weekend","US")
                ));
        when(client.getPublicHolidays(2025, "CA"))
                .thenReturn(Flux.just(
                        new HolidayDto(LocalDate.of(2025,7,1),"Canada Day","Canada Day","CA")
                ));

        StepVerifier.create(service.countNonWeekendHolidays(2025, List.of("US","CA")))
                .expectNextMatches(map -> {
                    List<Map.Entry<String, Integer>> entries = new ArrayList<>(map.entrySet());
                    return entries.get(0).getValue() >= entries.get(1).getValue() &&
                            map.get("US") == 1 &&
                            map.get("CA") == 1;
                })
                .verifyComplete();

    }

    // =========================
    // Test commonHolidays
    // =========================

    @Test
    void testCommonHolidays_returnsIntersection() {
        when(client.getPublicHolidays(2025, "US")).thenReturn(Flux.just(
                new HolidayDto(LocalDate.of(2025,1,1),"New Year","New Year","US"),
                new HolidayDto(LocalDate.of(2025,7,4),"Independence Day","Independence Day","US")
        ));
        when(client.getPublicHolidays(2025, "CA")).thenReturn(Flux.just(
                new HolidayDto(LocalDate.of(2025,1,1),"Jour de l'An","New Year","CA"),
                new HolidayDto(LocalDate.of(2025,7,1),"Canada Day","Canada Day","CA")
        ));

        StepVerifier.create(service.commonHolidays(2025, "US","CA"))
                .expectNextMatches(list ->
                        list.size() == 1 &&
                                list.get(0).date().equals(LocalDate.of(2025,1,1)) &&
                                list.get(0).localNames().get("US").equals("New Year") &&
                                list.get(0).localNames().get("CA").equals("Jour de l'An")
                )
                .verifyComplete();
    }

    @Test
    void testCommonHolidays_noIntersection() {
        when(client.getPublicHolidays(2025, "US"))
                .thenReturn(Flux.just(new HolidayDto(LocalDate.of(2025,1,1),"New Year","New Year","US")));
        when(client.getPublicHolidays(2025, "CA"))
                .thenReturn(Flux.just(new HolidayDto(LocalDate.of(2025,7,1),"Canada Day","Canada Day","CA")));

        StepVerifier.create(service.commonHolidays(2025, "US","CA"))
                .expectNextMatches(List::isEmpty)
                .verifyComplete();
    }
}
