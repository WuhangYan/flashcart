package com.flashcart.order;

import java.time.Duration;
import java.util.Collections;
import java.util.UUID;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import com.flashcart.common.error.ConflictException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class DistributedLockService {

    private static final DefaultRedisScript<Long> RELEASE_LUA = new DefaultRedisScript<>(
            """
            if redis.call('GET', KEYS[1]) == ARGV[1] then
                return redis.call('DEL', KEYS[1])
            else
                return 0
            end
            """,
            Long.class
    );

    private final StringRedisTemplate redisTemplate;

    public record LockHandle(String key, String token) {}

    public LockHandle acquire(String key, Duration ttl) {
        String token = UUID.randomUUID().toString();   // fencing token
        Boolean ok = redisTemplate.opsForValue().setIfAbsent(key, token, ttl);
        if (!Boolean.TRUE.equals(ok)) {
            throw new ConflictException("Could not acquire lock: " + key + " - please retry");
        }
        return new LockHandle(key, token);
    }

    public void release(LockHandle handle) {
        // Lua checks token match atomically, preventing releasing someone else's lock after TTL expiry
        redisTemplate.execute(RELEASE_LUA, Collections.singletonList(handle.key()), handle.token());
    }
}