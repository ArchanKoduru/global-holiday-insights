package com.global.holidayinsights.controller;

import com.global.holidayinsights.dto.CountRequest;
import com.global.holidayinsights.dto.HolidayDto;
import com.global.holidayinsights.service.HolidayService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/v1/holidays")
public class HolidayController {

    private final HolidayService service;

    public HolidayController(HolidayService service) {
        this.service = service;
    }

    @GetMapping("/{countryCode}/last-3")
    public ResponseEntity<List<HolidayDto>> last3(@PathVariable String countryCode) {
        var result = service.lastHolidays(countryCode.toUpperCase(), 3);
        return ResponseEntity.ok(result);
    }

    @PostMapping("/count-not-weekend")
    public ResponseEntity<Map<String,Integer>> countNotWeekend(@RequestBody CountRequest req) {
        Map<String,Integer> result = service.countNonWeekendHolidays(req.year(), req.countryCodes());
        return ResponseEntity.ok(result);
    }

    @GetMapping("/{year}/common")
    public ResponseEntity<List<Map<String,Object>>> common(@PathVariable int year,
                                                           @RequestParam String c1,
                                                           @RequestParam String c2) {
        var commons = service.commonHolidays(year, c1.toUpperCase(), c2.toUpperCase());
        var out = new ArrayList<Map<String,Object>>();
        for (var ch : commons) {
            Map<String,Object> m = new HashMap<>();
            m.put("date", ch.date().toString());
            m.put("localNames", ch.localNames());
            out.add(m);
        }
        return ResponseEntity.ok(out);
    }
}

