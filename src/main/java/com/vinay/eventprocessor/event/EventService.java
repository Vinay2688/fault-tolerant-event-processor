package com.vinay.eventprocessor.event;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class EventService {

    public record CreateResult(Event event, boolean created) { }

    private final EventRepository repository;
    private final EventWriter writer;

    public EventService(EventRepository repository, EventWriter writer) {
        this.repository = repository;
        this.writer = writer;
    }

    public CreateResult create(CreateEventRequest req) {
        var existing = repository.findByEventId(req.eventId());
        if (existing.isPresent()) {
            return new CreateResult(existing.get(), false);
        }
        try {
            return new CreateResult(writer.write(req), true);
        } catch (DataIntegrityViolationException e) {
            return new CreateResult(
                    repository.findByEventId(req.eventId()).orElseThrow(), false);
        }
    }

    public Optional<Event> find(String eventId) {
        return repository.findByEventId(eventId);
    }
}