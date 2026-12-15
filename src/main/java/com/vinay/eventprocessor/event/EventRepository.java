package com.vinay.eventprocessor.event;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface EventRepository extends JpaRepository<Event, Long> {

    Optional<Event> findByEventId(String eventId);
        List<Event> findByStatusOrderByIdAsc(EventStatus status);

    @Modifying
    @Query("update Event e set e.status = com.vinay.eventprocessor.event.EventStatus.RECEIVED "
         + "where e.eventId = :eventId "
         + "and e.status = com.vinay.eventprocessor.event.EventStatus.FAILED")
    int resetFailed(@Param("eventId") String eventId);

    @Modifying
    @Query("update Event e set e.status = com.vinay.eventprocessor.event.EventStatus.PROCESSED "
         + "where e.eventId = :eventId "
         + "and e.status = com.vinay.eventprocessor.event.EventStatus.RECEIVED")
    int markProcessed(@Param("eventId") String eventId);

        @Modifying
    @Query("update Event e set e.status = com.vinay.eventprocessor.event.EventStatus.FAILED "
         + "where e.eventId = :eventId "
         + "and e.status = com.vinay.eventprocessor.event.EventStatus.RECEIVED")
    int markFailed(@Param("eventId") String eventId);
}