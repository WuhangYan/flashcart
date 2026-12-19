package com.flashcart.common.filter;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)   // after rate limit
@RequiredArgsConstructor
public class IdempotencyFilter extends OncePerRequestFilter {

    private static final Duration LOCK_TTL = Duration.ofSeconds(60);
    private static final Duration SNAPSHOT_TTL = Duration.ofHours(24);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public record IdemRecord(int status, String body) {}

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        if (!"POST".equalsIgnoreCase(request.getMethod())
                || !"/v1/orders".equals(request.getRequestURI())) {
            chain.doFilter(request, response);
            return;
        }

        String idemKey = request.getHeader("Idempotency-Key");
        if (idemKey == null || idemKey.isBlank()) {
            writeProblem(response, 400, "Missing Idempotency-Key",
                    "POST /v1/orders requires an Idempotency-Key header",
                    "https://api.flashcart.com/errors/missing-idempotency-key");
            return;
        }

        String userId = request.getHeader("X-User-Id");
        if (userId == null || userId.isBlank()) userId = "anonymous";
        String cacheKey = "idem:" + userId + ":" + idemKey;

        // 1. Existing entry?
        String existing = redisTemplate.opsForValue().get(cacheKey);
        if (existing != null) {
            if ("IN_PROGRESS".equals(existing)) {
                writeProblem(response, 409, "Request In Progress",
                        "Another request with the same Idempotency-Key is being processed",
                        "https://api.flashcart.com/errors/idempotency-in-progress");
                return;
            }
            // Replay the stored response
            IdemRecord record = objectMapper.readValue(existing, IdemRecord.class);
            response.setStatus(record.status());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setHeader("Idempotent-Replayed", "true");
            response.getOutputStream().write(record.body().getBytes(StandardCharsets.UTF_8));
            return;
        }

        // 2. Try to claim (SET NX PX)
        Boolean claimed = redisTemplate.opsForValue()
                .setIfAbsent(cacheKey, "IN_PROGRESS", LOCK_TTL);
        if (!Boolean.TRUE.equals(claimed)) {
            writeProblem(response, 409, "Request In Progress",
                    "Duplicate request in flight",
                    "https://api.flashcart.com/errors/idempotency-in-progress");
            return;
        }

        // 3. Proceed, capturing the response body
        ContentCachingResponseWrapper wrapped = new ContentCachingResponseWrapper(response);
        try {
            chain.doFilter(request, wrapped);
            byte[] body = wrapped.getContentAsByteArray();
            int status = wrapped.getStatus();
            if (status >= 200 && status < 300) {
                String snapshot = objectMapper.writeValueAsString(
                        new IdemRecord(status, new String(body, StandardCharsets.UTF_8)));
                redisTemplate.opsForValue().set(cacheKey, snapshot, SNAPSHOT_TTL);
            } else {
                // 4xx/5xx: allow retry with same key
                redisTemplate.delete(cacheKey);
            }
        } catch (Exception e) {
            redisTemplate.delete(cacheKey);
            throw e;
        } finally {
            wrapped.copyBodyToResponse();   // IMPORTANT: flush body to real response
        }
    }

    private void writeProblem(HttpServletResponse response, int status, String title,
                              String detail, String type) throws IOException {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.valueOf(status), detail);
        pd.setTitle(title);
        pd.setType(URI.create(type));
        pd.setProperty("timestamp", Instant.now().toString());
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getOutputStream().write(objectMapper.writeValueAsString(pd).getBytes(StandardCharsets.UTF_8));
    }
}