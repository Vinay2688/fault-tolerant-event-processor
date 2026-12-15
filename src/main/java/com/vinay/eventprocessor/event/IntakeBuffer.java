package com.vinay.eventprocessor.event;

import org.springframework.data.domain.Range;
import org.springframework.data.redis.connection.Limit;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
public class IntakeBuffer {

    static final String KEY = "events-intake";

    private final StringRedisTemplate redis;

    public IntakeBuffer(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /** Drop an order into the drawer. */
    public void add(CreateEventRequest req) {
        redis.opsForStream().add(KEY, Map.of(
                "eventId", req.eventId(),
                "type", req.type(),
                "payload", req.payload()));
    }

    /** Look at the oldest orders in the drawer (without removing them). */
    public List<MapRecord<String, Object, Object>> oldest(int count) {
        List<MapRecord<String, Object, Object>> found =
                redis.opsForStream().range(KEY, Range.unbounded(), Limit.limit().count(count));
        return found == null ? List.of() : found;
    }

    /** Take one order out, once it has been filed safely. */
    public void remove(RecordId id) {
        redis.opsForStream().delete(KEY, id);
    }
}