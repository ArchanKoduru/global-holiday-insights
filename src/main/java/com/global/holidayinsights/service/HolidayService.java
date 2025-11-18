package com.global.holidayinsights.service;

import com.global.holidayinsights.client.NagerDateClient;
import com.global.holidayinsights.dto.HolidayDto;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class HolidayService {

    private static final Logger log = LoggerFactory.getLogger(HolidayService.class);

    private final NagerDateClient client;

    public HolidayService(NagerDateClient client) {
        this.client = client;
    }

    /**
     * Returns the last celebrated n holidays for a country.
     * Always fetches current year, uses cached previous year only if needed.
     */
    public Mono<List<HolidayDto>> lastHolidays(String countryCode, int limit) {
        LocalDate today = LocalDate.now(ZoneId.of("UTC"));
        int currentYear = today.getYear();
        int previousYear = currentYear - 1;

        return holidaysForYear(countryCode, currentYear, today)
                .flatMap(currentYearHolidays -> {
                    if (currentYearHolidays.size() >= limit) {
                        return Mono.just(currentYearHolidays.subList(0, limit));
                    }
                    int remaining = limit - currentYearHolidays.size();
                    return holidaysForYearCached(countryCode, previousYear, today)
                            .map(prevYearHolidays -> {
                                List<HolidayDto> combined = new ArrayList<>(currentYearHolidays);
                                combined.addAll(prevYearHolidays);
                                return combined.stream().limit(limit).toList();
                            });
                })
                .doOnError(ex -> log.warn("Error fetching last holidays for {}: {}", countryCode, ex.getMessage()));
    }

    /**
     * Fetches holidays for a given year up to 'today', sorted descending.
     * Always fetches from API (no cache).
     */
    private Mono<List<HolidayDto>> holidaysForYear(String countryCode, int year, LocalDate today) {
        return client.getPublicHolidays(year, countryCode)
                .filter(h -> !h.date().isAfter(today))
                .collectList()
                .map(list -> list.stream()
                        .sorted(Comparator.comparing(HolidayDto::date).reversed())
                        .toList());
    }

    /**
     * Fetches holidays for a given year up to 'today', sorted descending.
     * Cached using countryCode + year as key.
     */
    @Cacheable(value = "holidaysByYearAndCountry", key = "#countryCode + '_' + #year")
    public Mono<List<HolidayDto>> holidaysForYearCached(String countryCode, int year, LocalDate today) {
        return holidaysForYear(countryCode, year, today);
    }

    /**
     * Returns number of public holidays not falling on weekend for each country.
     */
    public Mono<Map<String, Integer>> countNonWeekendHolidays(int year, List<String> countryCodes) {
        return Flux.fromIterable(countryCodes)
                .flatMap(code ->
                        getNonWeekendHolidaysForYearAndCountry(year, code)
                                .map(count -> Map.entry(code, count))
                )
                .collectList()
                .map(list -> list.stream()
                        .<Map.Entry<String, Integer>>sorted(Map.Entry.comparingByValue(Comparator.reverseOrder()))
                        .collect(Collectors.toMap(
                                Map.Entry::getKey,
                                Map.Entry::getValue,
                                (a, b) -> a,
                                LinkedHashMap::new
                        )));
    }

    @Cacheable(value = "holidaysByYearAndCountry", key = "#year + '_' + #countryCode")
    public Mono<Integer> getNonWeekendHolidaysForYearAndCountry(int year, String countryCode) {
        return client.getPublicHolidays(year, countryCode)
                .filter(d -> {
                    DayOfWeek dow = d.date().getDayOfWeek();
                    return dow != DayOfWeek.SATURDAY && dow != DayOfWeek.SUNDAY;
                })
                .distinct()
                .count()
                .map(Long::intValue)
                .doOnError(ex -> log.warn("Error fetching holidays for {}-{}: {}", year, countryCode, ex.getMessage()))
                .onErrorReturn(0); // return 0 if Nager API fails
    }

    /**
     * Returns list of holidays celebrated in both countries with local names.
     */
    public Mono<List<CommonHoliday>> commonHolidays(int year, String c1, String c2) {
        Mono<List<HolidayDto>> list1 = client.getPublicHolidays(year, c1).collectList();
        Mono<List<HolidayDto>> list2 = client.getPublicHolidays(year, c2).collectList();

        return Mono.zip(list1, list2)
                .map(tuple -> {
                    List<HolidayDto> l1 = tuple.getT1();
                    List<HolidayDto> l2 = tuple.getT2();

                    Map<LocalDate, HolidayDto> map1 = l1.stream()
                            .collect(Collectors.toMap(HolidayDto::date, h -> h, (a,b)->a));
                    Map<LocalDate, HolidayDto> map2 = l2.stream()
                            .collect(Collectors.toMap(HolidayDto::date, h -> h, (a,b)->a));

                    Set<LocalDate> intersection = new HashSet<>(map1.keySet());
                    intersection.retainAll(map2.keySet());

                    return intersection.stream()
                            .sorted()
                            .map(date -> new CommonHoliday(date, Map.of(
                                    c1, map1.get(date).localName(),
                                    c2, map2.get(date).localName()
                            )))
                            .collect(Collectors.toList());
                })
                .doOnError(ex -> log.warn("Error fetching common holidays for {} & {}: {}", c1, c2, ex.getMessage()));
    }

    public static record CommonHoliday(LocalDate date, Map<String, String> localNames) {}
}
