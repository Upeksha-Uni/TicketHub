package com.example.TicketHub.repository;

import com.example.TicketHub.model.Event;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface EventRepository extends MongoRepository<Event, String> {
    List<Event> findByOrganizerUsername(String organizerUsername);
    List<Event> findByEventNameContainingIgnoreCaseOrVenueContainingIgnoreCaseOrDescriptionContainingIgnoreCase(
            String eventName, String venue, String description);
}
