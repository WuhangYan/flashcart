package com.flashcart.common.filter;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
@RequiredArgsConstructor
public class RateLimitFilter extends OncePerRequestFilter {
    private static final int LIMIT = 5;
    private static final long WINDOW_MS = 10_000L;

    private static final DefaultRedisScript<Long> SLIDING_WINDOW_LUA;
    static {
        SLIDING_WINDOW_LUA = new DefaultRedisScript<>(
                """
                        local key = KEYS[1]
                                        local now = tonumber(ARGV[1])
                                        local window = tonumber(ARGV[2])
                                        local limit = tonumber(ARGV[3])
                                        local member = ARGV[4]
                                        redis.call('ZREMRANGEBYSCORE', key, 0, now - window)
                                        local count = redis.call('ZCARD', key)
                                        if count >= limit then
                                            return -1
                                        end
                                        redis.call('ZADD', key, now, member)
                                        redis.call('PEXPIRE', key, window)
                                        return count + 1
                """,
                Long.class
        );
    }

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain) throws ServletException, IOException {
        // Only rate-limit order creation for this demo
        if (!"POST".equalsIgnoreCase(req.getMethod())
                || !"/v1/orders".equals(req.getRequestURI())) {
            chain.doFilter(req, res);
            return;
        }

        String userId = req.getHeader("X-User-Id");
        if(userId == null || userId.isBlank()) {
            userId = req.getRemoteAddr();
        }
        String key = "ratelimit:orders:" + userId;

        Long result = redisTemplate.execute(
                SLIDING_WINDOW_LUA,
                List.of(key),
                String.valueOf(System.currentTimeMillis()),
                String.valueOf(WINDOW_MS),
                String.valueOf(LIMIT),
                UUID.randomUUID().toString()
        );

        if (result != null && result == -1L) {
            log.warn("Rate limit exceeded for user={}", userId);
            writeProblem(res, 429, "Too Many Requests",
                    "Rate limit exceeded: " + LIMIT + " requests per " + (WINDOW_MS / 1000) + "s",
                    "https://api.flashcart.com/errors/rate-limit");
            res.setHeader("Retry-After", String.valueOf(WINDOW_MS / 1000));
            return;
        }

        chain.doFilter(req, res);
    }

    private void writeProblem(HttpServletResponse res, int status, String title, String detail, String type) throws IOException {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.valueOf(status), detail);
        pd.setTitle(title);
        pd.setType(URI.create(type));
        pd.setProperty("timestamp", Instant.now().toString());
        res.setStatus(status);
        res.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        res.getOutputStream().write(objectMapper.writeValueAsString(pd).getBytes(StandardCharsets.UTF_8));

    }

}
