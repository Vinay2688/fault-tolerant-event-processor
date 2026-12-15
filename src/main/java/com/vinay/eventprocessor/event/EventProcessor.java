package com.vinay.eventprocessor.event;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class EventProcessor {

   
    private final EventRepository eventRepository;
    private final FailureSimulator simulator;

    public EventProcessor(EventRepository eventRepository, FailureSimulator simulator) {
        this.eventRepository = eventRepository;
        this.simulator = simulator;
    }

    /** Returns true if we processed it now, false if it was already processed. */
    @Transactional
    public boolean process(String eventId) {
                
        if (simulator.isDown() && eventId.startsWith("fail-")) {
            throw new IllegalStateException("simulated failure for " + eventId);
        }

        int changed = eventRepository.markProcessed(eventId);
        // A real system would do the actual work here.
        return changed == 1;
    }

    @Transactional
    public void markFailed(String eventId) {
        eventRepository.markFailed(eventId);
    }
}