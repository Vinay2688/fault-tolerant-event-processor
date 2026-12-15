package com.vinay.eventprocessor;

import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class HealthController {

    private final JdbcTemplate jdbc;
    private final StringRedisTemplate redis;

    public HealthController(JdbcTemplate jdbc, StringRedisTemplate redis) {
        this.jdbc = jdbc;
        this.redis = redis;
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        Integer one = jdbc.queryForObject("SELECT 1", Integer.class);
        String pong = redis.execute((RedisCallback<String>) c -> c.ping());
        return Map.of(
            "mysql", (one != null && one == 1) ? "UP" : "DOWN",
            "redis", String.valueOf(pong));
    }
}