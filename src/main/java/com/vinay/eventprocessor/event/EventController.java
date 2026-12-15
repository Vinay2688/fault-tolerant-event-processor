package com.vinay.eventprocessor.event;

import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;

@RestController
@RequestMapping("/events")
public class EventController {

    private static final Logger log = LoggerFactory.getLogger(EventController.class);

    public record EventResponse(String eventId, String type,
                                EventStatus status, Instant createdAt) {
        static EventResponse from(Event e) {
            return new EventResponse(e.getEventId(), e.getType(),
                                     e.getStatus(), e.getCreatedAt());
        }
    }

    public record BufferedResponse(String eventId, String status) { }

    private final EventService service;
    private final IntakeBuffer buffer;

    public EventController(EventService service, IntakeBuffer buffer) {
        this.service = service;
        this.buffer = buffer;
    }

    @PostMapping
    public ResponseEntity<?> create(@Valid @RequestBody CreateEventRequest req) {
        try {
            var result = service.create(req);
            HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
            return ResponseEntity.status(status).body(EventResponse.from(result.event()));
        } catch (CannotCreateTransactionException | DataAccessResourceFailureException e) {
            // The filing cabinet (MySQL) is unreachable: use the temporary drawer instead.
            buffer.add(req);
            log.warn("Database unavailable, buffered {} in Redis", req.eventId());
            return ResponseEntity.accepted().body(new BufferedResponse(req.eventId(), "BUFFERED"));
        }
    }

    @GetMapping("/{eventId}")
    public ResponseEntity<EventResponse> get(@PathVariable String eventId) {
        return service.find(eventId)
                .map(e -> ResponseEntity.ok(EventResponse.from(e)))
                .orElse(ResponseEntity.notFound().build());
    }
}