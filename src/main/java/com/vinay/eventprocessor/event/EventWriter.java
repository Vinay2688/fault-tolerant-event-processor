package com.vinay.eventprocessor.event;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class EventWriter {

    private final EventRepository eventRepository;
    private final OutboxRepository outboxRepository;

    public EventWriter(EventRepository eventRepository,
                       OutboxRepository outboxRepository) {
        this.eventRepository = eventRepository;
        this.outboxRepository = outboxRepository;
    }

    @Transactional
    public Event write(CreateEventRequest req) {
        Event event = eventRepository.saveAndFlush(
                new Event(req.eventId(), req.type(), req.payload()));

        

        outboxRepository.save(
                new OutboxMessage(event.getEventId(), event.getType(), event.getPayload()));
        return event;
    }
}