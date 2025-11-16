package com.global.holidayinsights.dto;


import java.util.List;

public record CountRequest(int year, List<String> countryCodes) {}
