package com.global.holidayinsights.service;

import com.global.holidayinsights.client.NagerDateClient;
import com.global.holidayinsights.dto.HolidayDto;
import org.springframework.cache.annotation.*;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.scheduler.Schedulers;

import java.time.*;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class HolidayService {

    private final NagerDateClient client;

    public HolidayService(NagerDateClient client) {
        this.client = client;
    }

    /**
     * Returns the last celebrated n holidays for a country (searching current year and previous if needed).
     */
    public List<HolidayDto> lastHolidays(String countryCode, int limit) {
        LocalDate today = LocalDate.now(ZoneId.of("UTC"));
        int currentYear = today.getYear();

        // fetch current year and previous year (if needed)
        List<HolidayDto> combined = new ArrayList<>();
        // fetch synchronously (block small calls) — using toStream but off main thread to avoid blocking UI threads.
        Flux.concat(client.getPublicHolidays(currentYear, countryCode),
                        client.getPublicHolidays(currentYear - 1, countryCode))
                .publishOn(Schedulers.boundedElastic())
                .toStream()
                .forEach(combined::add);

        // filter <= today and sort desc by date
        return combined.stream()
                .filter(h -> !h.date().isAfter(today))
                .sorted(Comparator.comparing(HolidayDto::date).reversed())
                .limit(limit)
                .collect(Collectors.toList());
    }

    /**
     * Returns number of public holidays not falling on weekend for each country.
     * Uses cache for each (year,country) pair.
     */
    public Map<String, Integer> countNonWeekendHolidays(int year, List<String> countryCodes) {
        var result = new HashMap<String, Integer>();
        for (String code : countryCodes) {
            int count = getNonWeekendHolidaysForYearAndCountry(year, code);
            result.put(code, count);
        }
        // sort descending by count
        return result.entrySet().stream()
                .sorted(Map.Entry.<String,Integer>comparingByValue(Comparator.reverseOrder()))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue,
                        (a,b)->a, LinkedHashMap::new));
    }

    @Cacheable(value = "holidaysByYearAndCountry", key = "#year + '_' + #countryCode")
    public Integer getNonWeekendHolidaysForYearAndCountry(int year, String countryCode) {
        List<HolidayDto> holidays = client.getPublicHolidays(year, countryCode)
                .collectList()
                .block(); // blocking inside cache-warmed method; acceptable for small calls and caches result
        if (holidays == null) return 0;
        return (int) holidays.stream()
                .map(HolidayDto::date)
                .filter(d -> {
                    DayOfWeek dow = d.getDayOfWeek();
                    return dow != DayOfWeek.SATURDAY && dow != DayOfWeek.SUNDAY;
                })
                .distinct()
                .count();
    }

    /**
     * Return deduplicated list of dates celebrated in both countries for given year.
     * For each matching date include local names (map country->localName).
     */
    public List<CommonHoliday> commonHolidays(int year, String c1, String c2) {
        List<HolidayDto> list1 = client.getPublicHolidays(year, c1).collectList().block();
        List<HolidayDto> list2 = client.getPublicHolidays(year, c2).collectList().block();

        if (list1 == null) list1 = Collections.emptyList();
        if (list2 == null) list2 = Collections.emptyList();

        Map<LocalDate, HolidayDto> map1 = list1.stream().collect(Collectors.toMap(HolidayDto::date, h -> h, (a,b)->a));
        Map<LocalDate, HolidayDto> map2 = list2.stream().collect(Collectors.toMap(HolidayDto::date, h -> h, (a,b)->a));

        Set<LocalDate> intersection = new HashSet<>(map1.keySet());
        intersection.retainAll(map2.keySet());

        return intersection.stream()
                .sorted()
                .map(date -> new CommonHoliday(date, Map.of(c1, map1.get(date).localName(), c2, map2.get(date).localName())))
                .collect(Collectors.toList());
    }

    public static record CommonHoliday(LocalDate date, Map<String, String> localNames) {}
}

