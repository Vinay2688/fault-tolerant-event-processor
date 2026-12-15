package com.vinay.eventprocessor.event;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.data.domain.Range;
import org.springframework.data.redis.connection.stream.Consumer;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.PendingMessage;
import org.springframework.data.redis.connection.stream.PendingMessages;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.connection.stream.StreamReadOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class EventWorker {

    private static final Logger log = LoggerFactory.getLogger(EventWorker.class);
    private static final String GROUP = "event-workers";
    private static final String CONSUMER = "worker-1";
    private static final String DEAD_STREAM = "events-dead";   // the problem box
    private static final int MAX_ATTEMPTS = 3;
    private static final Duration RETRY_DELAY = Duration.ofSeconds(5);

    private final StringRedisTemplate redis;
    private final EventProcessor processor;
    private boolean groupReady = false;

    public EventWorker(StringRedisTemplate redis, EventProcessor processor) {
        this.redis = redis;
        this.processor = processor;
    }

    /** Takes NEW messages off the belt. */
    @Scheduled(fixedDelay = 200)
    public void poll() {
        ensureGroup();
        if (!groupReady) {
            return;
        }

        List<MapRecord<String, Object, Object>> records = redis.opsForStream().read(
                Consumer.from(GROUP, CONSUMER),
                StreamReadOptions.empty().count(100),
                StreamOffset.create(OutboxRelay.STREAM_KEY, ReadOffset.lastConsumed()));

        if (records == null || records.isEmpty()) {
            return;
        }
        for (MapRecord<String, Object, Object> record : records) {
            handle(record);
        }
    }

    /** The manager: retries unfinished messages, or gives up after MAX_ATTEMPTS. */
    @Scheduled(fixedDelay = 5000)
    public void retryUnfinished() {
        if (!groupReady) {
            return;
        }

        PendingMessages pending = redis.opsForStream()
                .pending(OutboxRelay.STREAM_KEY, GROUP, Range.unbounded(), 10);
        if (pending == null) {
            return;
        }

        for (PendingMessage message : pending) {
            if (message.getElapsedTimeSinceLastDelivery().compareTo(RETRY_DELAY) < 0) {
                continue;
            }
            long attemptsSoFar = message.getTotalDeliveryCount();

            List<MapRecord<String, Object, Object>> claimed = redis.opsForStream().claim(
                    OutboxRelay.STREAM_KEY, GROUP, CONSUMER, RETRY_DELAY, message.getId());

            for (MapRecord<String, Object, Object> record : claimed) {
                if (attemptsSoFar >= MAX_ATTEMPTS) {
                    deadLetter(record, attemptsSoFar);   // enough tries, give up
                } else {
                    log.info("Retrying {} (this will be attempt #{})",
                            record.getValue().get("eventId"), attemptsSoFar + 1);
                    handle(record);
                }
            }
        }
    }

    /** Does the work for one message, and calls "done!" only if it succeeded. */
    private void handle(MapRecord<String, Object, Object> record) {
        String eventId = String.valueOf(record.getValue().get("eventId"));
        try {
            boolean processedNow = processor.process(eventId);
            redis.opsForStream().acknowledge(OutboxRelay.STREAM_KEY, GROUP, record.getId());
            log.info("{} {}", processedNow ? "Processed" : "Skipped duplicate", eventId);
        } catch (Exception e) {
            log.warn("Failed to process {} ({}). Leaving it unfinished so it gets retried.",
                    eventId, e.getMessage());
        }
    }

    /** Moves a hopeless message to the problem box and marks its order FAILED. */
    private void deadLetter(MapRecord<String, Object, Object> record, long attempts) {
        String eventId = String.valueOf(record.getValue().get("eventId"));

        Map<String, String> fields = new HashMap<>();
        record.getValue().forEach((k, v) -> fields.put(String.valueOf(k), String.valueOf(v)));
        fields.put("attempts", String.valueOf(attempts));
        fields.put("reason", "gave up after " + attempts + " attempts");

        redis.opsForStream().add(DEAD_STREAM, fields);                                   // 1. into the problem box
        processor.markFailed(eventId);                                                   // 2. stamp the order FAILED
        redis.opsForStream().acknowledge(OutboxRelay.STREAM_KEY, GROUP, record.getId()); // 3. clear it from the rail
        log.error("Gave up on {} after {} attempts. Moved to {} and marked FAILED.",
                eventId, attempts, DEAD_STREAM);
    }

    private void ensureGroup() {
        if (groupReady) {
            return;
        }
        try {
            redis.opsForStream().createGroup(OutboxRelay.STREAM_KEY, ReadOffset.from("0"), GROUP);
            groupReady = true;
        } catch (Exception e) {
            Throwable root = NestedExceptionUtils.getMostSpecificCause(e);
            if (String.valueOf(root.getMessage()).contains("BUSYGROUP")) {
                groupReady = true;
            }
        }
    }
}