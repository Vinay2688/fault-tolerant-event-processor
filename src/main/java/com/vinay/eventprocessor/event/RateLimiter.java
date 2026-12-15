package com.vinay.eventprocessor.event;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
public class RateLimiter {

    private static final Logger log = LoggerFactory.getLogger(RateLimiter.class);

    static final int LIMIT = 5;                              // max requests...
    static final Duration WINDOW = Duration.ofSeconds(10);   // ...per this window

    private final StringRedisTemplate redis;

    public RateLimiter(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /** Returns true if this client may proceed, false if they are over the limit. */
    public boolean allow(String clientId) {
        try {
            long window = System.currentTimeMillis() / WINDOW.toMillis();
            String key = "ratelimit:" + clientId + ":" + window;

            Long count = redis.opsForValue().increment(key);   // add one tally mark (atomic)
            if (count != null && count == 1) {
                redis.expire(key, WINDOW.plusSeconds(5));       // throw the card away later
            }
            return count != null && count <= LIMIT;
        } catch (Exception e) {
            // If Redis is down, don't block customers because our counter broke.
            log.warn("Rate limiter unavailable, allowing request: {}", e.getMessage());
            return true;
        }
    }
}