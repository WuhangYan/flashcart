package com.flashcart.common;

import java.time.Instant;
import java.util.Map;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.flashcart.common.error.ConflictException;
import com.flashcart.common.error.RateLimitExceededException;
import com.flashcart.common.error.ResourceNotFoundException;
import com.flashcart.common.error.ValidationException;

@Tag(name = "Ping API", description = "system probing and error testing")
@RestController
@RequestMapping("/v1/ping")
public class PingController {

    @Operation(summary = "test if system is running", description = "return timestamp and status")
    @GetMapping
    public Map<String, Object> ping() {
        return Map.of(
                "status", "ok",
                "time", Instant.now().toString()
        );
    }

    @Operation(summary = "throwing exception", description = "testing error handler for all types of exception")
    @GetMapping("/fail")
    public void fail(@RequestParam String kind) {
        switch (kind) {
            case "notfound" -> throw new ResourceNotFoundException("Product with id 123 not found");
            case "conflict" -> throw new ConflictException("Stock already reserved by another user");
            case "ratelimit" -> throw new RateLimitExceededException("Too many requests");
            case "validation" -> throw new ValidationException("Order quantity cannot be negative");
            default -> throw new IllegalArgumentException("Unknown kind");
        }
    }
}