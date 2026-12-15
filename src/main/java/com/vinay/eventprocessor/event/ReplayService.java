package com.vinay.eventprocessor.event;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
public class ReplayService {

    public enum Result { REPLAYED, NOT_FOUND, NOT_FAILED }

    private final EventRepository eventRepository;
    private final OutboxRepository outboxRepository;

    public ReplayService(EventRepository eventRepository, OutboxRepository outboxRepository) {
        this.eventRepository = eventRepository;
        this.outboxRepository = outboxRepository;
    }

    @Transactional
    public Result replay(String eventId) {
        Optional<Event> found = eventRepository.findByEventId(eventId);
        if (found.isEmpty()) {
            return Result.NOT_FOUND;
        }

        int changed = eventRepository.resetFailed(eventId);   // FAILED -> RECEIVED, only if it was FAILED
        if (changed == 0) {
            return Result.NOT_FAILED;                          // it wasn't failed, so nothing to replay
        }

        Event event = found.get();
        outboxRepository.save(
                new OutboxMessage(event.getEventId(), event.getType(), event.getPayload()));
        return Result.REPLAYED;
    }
}