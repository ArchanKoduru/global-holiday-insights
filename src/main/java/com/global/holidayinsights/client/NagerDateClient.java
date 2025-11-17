package com.global.holidayinsights.client;

import com.global.holidayinsights.dto.HolidayDto;
import com.global.holidayinsights.exceptions.NagerClientException;
import io.netty.channel.ChannelOption;
import io.netty.handler.timeout.ReadTimeoutHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.netty.http.client.HttpClient;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import reactor.util.retry.Retry;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

@Component
public class NagerDateClient {

    private static final Logger log = LoggerFactory.getLogger(NagerDateClient.class);

    private final WebClient webClient;

    public NagerDateClient(@Value("${nagerdate.base-url}") String baseUrl,
                           @Value("${nagerdate.connect-timeout-ms:2000}") int connectTimeoutMs,
                           @Value("${nagerdate.read-timeout-ms:5000}") int readTimeoutMs) {

        HttpClient httpClient = HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, connectTimeoutMs)
                .doOnConnected(conn -> conn
                        .addHandlerLast(new ReadTimeoutHandler(readTimeoutMs, TimeUnit.MILLISECONDS)));

        this.webClient = WebClient.builder()
                .baseUrl(baseUrl)
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                // request/response logging (structured)
                .filter(logRequest())
                .filter(logResponse())
                .build();
    }

    public Flux<HolidayDto> getPublicHolidays(int year, String countryCode) {
        return webClient.get()
                .uri("/PublicHolidays/{year}/{countryCode}", year, countryCode)
                .retrieve()
                .onStatus(HttpStatusCode::is4xxClientError,
                        resp -> resp.bodyToMono(String.class)
                                .defaultIfEmpty("client error")
                                .flatMap(body -> Mono.error(new NagerClientException("4xx from Nager: " + body))))
                .onStatus(HttpStatusCode::is5xxServerError,
                        resp -> resp.bodyToMono(String.class)
                                .defaultIfEmpty("server error")
                                .flatMap(body -> Mono.error(new NagerClientException("5xx from Nager: " + body))))
                .bodyToFlux(HolidayDto.class)
                .timeout(Duration.ofSeconds(5))
                .retryWhen(Retry.backoff(3, Duration.ofMillis(500))
                        .filter(throwable -> !(throwable instanceof NagerClientException))
                        .onRetryExhaustedThrow((spec, signal) ->
                                new NagerClientException("Retries exhausted: " + signal.failure().getMessage())))
                .doOnError(ex -> log.warn("nager fetch failed for {}-{}: {}", countryCode, year, ex.getMessage()));
    }

    private static ExchangeFilterFunction logRequest() {
        return ExchangeFilterFunction.ofRequestProcessor(req -> {
            // do not log sensitive headers
            log.info("NAGER REQUEST: {} {}", req.method(), req.url());
            return Mono.just(req);
        });
    }

    private static ExchangeFilterFunction logResponse() {
        return ExchangeFilterFunction.ofResponseProcessor(resp -> {
            log.info("NAGER RESPONSE: {}", resp.statusCode());
            return Mono.just(resp);
        });
    }

}
