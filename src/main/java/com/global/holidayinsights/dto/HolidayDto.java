package com.global.holidayinsights.dto;


import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.LocalDate;

public record HolidayDto(
        @JsonProperty("date") LocalDate date,
        @JsonProperty("localName") String localName,
        @JsonProperty("name") String name,
        @JsonProperty("countryCode") String countryCode
) {}

