package com.global.holidayinsights.controller;

import com.global.holidayinsights.dto.CountRequest;
import com.global.holidayinsights.dto.HolidayDto;
import com.global.holidayinsights.service.HolidayService;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;
import jakarta.validation.constraints.Min;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/holidays")
@Validated
public class HolidayController {

    private final HolidayService service;

    public HolidayController(HolidayService service) {
        this.service = service;
    }

    @GetMapping("/{countryCode}/last/{limit}")
    public Mono<ResponseEntity<List<HolidayDto>>> lastHolidays(
            @PathVariable @Pattern(regexp="^[A-Za-z]{2}$", message="countryCode must be 2 letters") String countryCode,
            @PathVariable @Min(1) int limit) {
        return service.lastHolidays(countryCode.toUpperCase(), limit).map(ResponseEntity::ok);
    }

    @PostMapping("/count-not-weekend")
    public Mono<ResponseEntity<Map<String,Integer>>> countNotWeekend(@RequestBody CountRequest req) {
        return service.countNonWeekendHolidays(req.year(), req.countryCodes()).map(ResponseEntity::ok);
    }

    @GetMapping("/{year}/common")
    public Mono<ResponseEntity<List<Map<String,Object>>>> common(@PathVariable int year,
                                                                 @RequestParam String c1,
                                                                 @RequestParam String c2) {
        return service.commonHolidays(year, c1.toUpperCase(), c2.toUpperCase())
                .map(list -> list.stream()
                        .map(ch -> Map.of(
                                "date", ch.date().toString(),
                                "localNames", ch.localNames()))
                        .toList())
                .map(ResponseEntity::ok);
    }
}
