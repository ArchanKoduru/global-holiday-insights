package com.global.holidayinsights.client;

import com.global.holidayinsights.dto.HolidayDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

import java.time.Duration;

@Component
public class NagerDateClient {

    private final WebClient webClient;

    public NagerDateClient(@Value("${nagerdate.base-url}") String baseUrl) {
        this.webClient = WebClient.builder()
                .baseUrl(baseUrl)
                .build();
    }

    public Flux<HolidayDto> getPublicHolidays(int year, String countryCode) {
        return webClient.get()
                .uri("/PublicHolidays/{year}/{countryCode}", year, countryCode)
                .retrieve()
                .onStatus(HttpStatusCode::is4xxClientError,
                        status -> Mono.error(new NagerClientException("Client error fetching " + countryCode)))
                .onStatus(HttpStatusCode::is5xxServerError,
                        status -> Mono.error(new NagerClientException("Server error fetching " + countryCode)))
                .bodyToFlux(HolidayDto.class)
                .timeout(Duration.ofSeconds(5))
                .retryWhen(Retry.backoff(3, Duration.ofSeconds(1))
                        .filter(NagerClientException.class::isInstance));
    }

    public static class NagerClientException extends RuntimeException {
        public NagerClientException(String message) { super(message); }
    }
}
