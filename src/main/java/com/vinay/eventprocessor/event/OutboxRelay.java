package com.vinay.eventprocessor.event;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Component
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);
    public static final String STREAM_KEY = "events-stream";

    private final OutboxRepository outboxRepository;
    private final StringRedisTemplate redis;

    public OutboxRelay(OutboxRepository outboxRepository, StringRedisTemplate redis) {
        this.outboxRepository = outboxRepository;
        this.redis = redis;
    }

    @Scheduled(fixedDelay = 1000)   // run, wait 1 second after finishing, run again
    @Transactional
    public void publishPending() {
        List<OutboxMessage> pending =
                outboxRepository.findTop100ByStatusOrderByIdAsc(OutboxStatus.PENDING);

        for (OutboxMessage message : pending) {
            Map<String, String> fields = Map.of(
                    "eventId", message.getEventId(),
                    "type", message.getEventType(),
                    "payload", message.getPayload());

            redis.opsForStream().add(STREAM_KEY, fields);   // put it on the belt
            message.markSent();                              // mark the note SENT
            log.info("Published {} to {}", message.getEventId(), STREAM_KEY);
        }
    }
}