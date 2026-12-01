package com.example.TicketHub.service;

import com.example.TicketHub.config.ApiException;
import com.example.TicketHub.dto.EventRequest;
import com.example.TicketHub.model.Event;
import com.example.TicketHub.repository.EventRepository;
import com.example.TicketHub.repository.ReservationRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class EventService {

    private final EventRepository eventRepository;
    private final ReservationRepository reservationRepository;

    public EventService(EventRepository eventRepository, ReservationRepository reservationRepository) {
        this.eventRepository = eventRepository;
        this.reservationRepository = reservationRepository;
    }

    public List<Event> getEvents(String keyword) {
        if (keyword == null || keyword.trim().isEmpty()) {
            return eventRepository.findAll();
        }
        String q = keyword.trim();
        return eventRepository.findByEventNameContainingIgnoreCaseOrVenueContainingIgnoreCaseOrDescriptionContainingIgnoreCase(
                q, q, q);
    }

    public Event createEvent(EventRequest req, String organizerUsername) {
        validateEventRequest(req);
        Event event = new Event(
                req.getEventName().trim(),
                req.getDescription() == null ? "" : req.getDescription().trim(),
                req.getVenue().trim(),
                req.getDateTime(),
                req.getTotalSeats(),
                req.getTotalSeats(),
                req.getTicketPrice(),
                organizerUsername
        );
        return eventRepository.save(event);
    }

    public Event updateEvent(String id, EventRequest req, String currentUsername, boolean isAdmin) {
        Event event = eventRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Event not found"));

        if (!isAdmin && !event.getOrganizerUsername().equals(currentUsername)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You can only edit your own events");
        }

        validateEventRequest(req);
        int bookedSeats = event.getTotalSeats() - event.getAvailableSeats();
        if (req.getTotalSeats() < bookedSeats) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Total seats cannot be less than already booked seats (" + bookedSeats + ")");
        }

        event.setEventName(req.getEventName().trim());
        event.setDescription(req.getDescription() == null ? "" : req.getDescription().trim());
        event.setVenue(req.getVenue().trim());
        event.setDateTime(req.getDateTime());
        event.setTotalSeats(req.getTotalSeats());
        event.setAvailableSeats(req.getTotalSeats() - bookedSeats);
        event.setTicketPrice(req.getTicketPrice());

        return eventRepository.save(event);
    }

    public void deleteEvent(String id) {
        Event event = eventRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Event not found"));

        if (reservationRepository.existsByEventIdAndStatus(id, "CONFIRMED")) {
            throw new ApiException(HttpStatus.CONFLICT, "Cannot delete event while reservations exist");
        }

        eventRepository.delete(event);
    }

    private void validateEventRequest(EventRequest req) {
        if (req.getEventName() == null || req.getEventName().trim().isEmpty()
                || req.getVenue() == null || req.getVenue().trim().isEmpty()
                || req.getDateTime() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Event name, venue, and date/time are required");
        }
        if (req.getTotalSeats() <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Total seats must be greater than zero");
        }
        if (req.getTicketPrice() < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Ticket price cannot be negative");
        }
    }
}
