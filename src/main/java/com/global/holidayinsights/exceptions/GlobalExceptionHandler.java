package com.global.holidayinsights.exceptions;

import com.global.holidayinsights.client.NagerDateClient.NagerClientException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(NagerClientException.class)
    public ResponseEntity<Map<String,String>> handleNagerClient(NagerClientException ex) {
        return ResponseEntity.status(503).body(Map.of("error", ex.getMessage()));
    }

    @ExceptionHandler(WebClientResponseException.class)
    public ResponseEntity<Map<String,String>> handleWebClient(WebClientResponseException ex) {
        return ResponseEntity.status(ex.getRawStatusCode())
                .body(Map.of("error", ex.getResponseBodyAsString()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String,String>> handleGeneric(Exception ex) {
        return ResponseEntity.status(500)
                .body(Map.of("error", ex.getMessage()));
    }
}
