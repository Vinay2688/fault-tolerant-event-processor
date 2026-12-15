package com.vinay.eventprocessor.event;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/admin/events")
public class AdminController {

    public record ReplayResponse(String eventId, String result) { }

    private final EventRepository eventRepository;
    private final ReplayService replayService;

    public AdminController(EventRepository eventRepository, ReplayService replayService) {
        this.eventRepository = eventRepository;
        this.replayService = replayService;
    }

    /** Button 1: show me everything that failed. */
    @GetMapping("/failed")
    public List<EventController.EventResponse> failed() {
        return eventRepository.findByStatusOrderByIdAsc(EventStatus.FAILED).stream()
                .map(EventController.EventResponse::from)
                .toList();
    }

    /** Button 2: try this one again. */
    @PostMapping("/{eventId}/replay")
    public ResponseEntity<ReplayResponse> replay(@PathVariable String eventId) {
        ReplayService.Result result = replayService.replay(eventId);
        HttpStatus status = switch (result) {
            case REPLAYED -> HttpStatus.ACCEPTED;      // 202: queued to be processed again
            case NOT_FOUND -> HttpStatus.NOT_FOUND;    // 404
            case NOT_FAILED -> HttpStatus.CONFLICT;    // 409: it isn't in a failed state
        };
        return ResponseEntity.status(status).body(new ReplayResponse(eventId, result.name()));
    }
}