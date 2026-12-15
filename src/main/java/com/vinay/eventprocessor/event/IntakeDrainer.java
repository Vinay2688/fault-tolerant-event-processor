package com.vinay.eventprocessor.event;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
public class IntakeDrainer {

    private static final Logger log = LoggerFactory.getLogger(IntakeDrainer.class);

    private final IntakeBuffer buffer;
    private final EventService service;

    public IntakeDrainer(IntakeBuffer buffer, EventService service) {
        this.buffer = buffer;
        this.service = service;
    }

    @Scheduled(fixedDelay = 1000)
    public void drain() {
        List<MapRecord<String, Object, Object>> batch = buffer.oldest(50);
        for (MapRecord<String, Object, Object> record : batch) {
            Map<Object, Object> v = record.getValue();
            CreateEventRequest req = new CreateEventRequest(
                    (String) v.get("eventId"),
                    (String) v.get("type"),
                    (String) v.get("payload"));
            try {
                service.create(req);                 // same duplicate-safe door as the front desk
                buffer.remove(record.getId());       // only after it is safely filed
                log.info("Moved buffered {} into MySQL", req.eventId());
            } catch (Exception e) {
                log.warn("Database still unavailable, {} stays in the drawer ({})",
                        req.eventId(), e.getClass().getSimpleName());
                return;                              // stop here, try again next second
            }
        }
    }
}