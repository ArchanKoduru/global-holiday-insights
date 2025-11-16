package com.global.holidayinsights.client;


import com.global.holidayinsights.dto.HolidayDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Component
public class NagerDateClient {

    private final WebClient webClient;

    public NagerDateClient(@Value("${nagerdate.base-url}") String baseUrl) {
        this.webClient = WebClient.builder()
                .baseUrl(baseUrl)
                .build();
    }

    /**
     * Fetches public holidays for a specific year and country code.
     */
    public Flux<HolidayDto> getPublicHolidays(int year, String countryCode) {
        return webClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/PublicHolidays/{year}/{countryCode}")
                        .build(year, countryCode))
                .retrieve()
                .onStatus(HttpStatusCode::is4xxClientError,
                        resp -> Mono.error(new RuntimeException("Client error from Nager.Date")))
                .onStatus(HttpStatusCode::is5xxServerError,
                        resp -> Mono.error(new RuntimeException("Server error from Nager.Date")))
                .bodyToFlux(HolidayDto.class);

    }
}
