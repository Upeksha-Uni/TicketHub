package com.example.TicketHub.service;

import com.example.TicketHub.config.ApiException;
import com.example.TicketHub.dto.AdminStatsResponse;
import com.example.TicketHub.dto.ReservationRequest;
import com.example.TicketHub.dto.ReservationResponse;
import com.example.TicketHub.dto.ReservationUpdateRequest;
import com.example.TicketHub.model.Event;
import com.example.TicketHub.model.Reservation;
import com.example.TicketHub.repository.EventRepository;
import com.example.TicketHub.repository.ReservationRepository;
import com.example.TicketHub.repository.UserRepository;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ReservationService {

    private final ReservationRepository reservationRepository;
    private final EventRepository eventRepository;
    private final UserRepository userRepository;
    private final MongoTemplate mongoTemplate;

    public ReservationService(ReservationRepository reservationRepository,
                              EventRepository eventRepository,
                              UserRepository userRepository,
                              MongoTemplate mongoTemplate) {
        this.reservationRepository = reservationRepository;
        this.eventRepository = eventRepository;
        this.userRepository = userRepository;
        this.mongoTemplate = mongoTemplate;
    }

    public ReservationResponse createReservation(ReservationRequest req, String customerUsername) {
        if (req.getEventId() == null || req.getEventId().trim().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Event ID is required");
        }
        validateSeatCount(req.getNumberOfSeats());

        Event event = takeSeatsAtomically(req.getEventId().trim(), req.getNumberOfSeats());

        Reservation reservation = new Reservation(
                customerUsername,
                event.getId(),
                req.getNumberOfSeats(),
                req.getNumberOfSeats() * event.getTicketPrice(),
                "CONFIRMED"
        );
        Reservation saved = reservationRepository.save(reservation);
        return toResponse(saved, event);
    }

    public List<ReservationResponse> getMyReservations(String customerUsername) {
        return toResponseList(reservationRepository.findByCustomerUsername(customerUsername));
    }

    public List<ReservationResponse> getReservations(String username, boolean isAdmin) {
        if (isAdmin) {
            return toResponseList(reservationRepository.findAll());
        }
        List<String> eventIds = eventRepository.findByOrganizerUsername(username).stream()
                .map(Event::getId)
                .toList();
        if (eventIds.isEmpty()) {
            return List.of();
        }
        return toResponseList(reservationRepository.findByEventIdIn(eventIds));
    }

    public ReservationResponse updateReservation(String id, ReservationUpdateRequest req,
                                                 String currentUsername, boolean isAdmin) {
        Reservation reservation = reservationRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Reservation not found"));

        if (!isAdmin && !reservation.getCustomerUsername().equals(currentUsername)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You can only modify your own reservations");
        }
        if ("CANCELLED".equals(reservation.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "Cannot modify a cancelled reservation");
        }

        validateSeatCount(req.getNumberOfSeats());
        int diff = req.getNumberOfSeats() - reservation.getNumberOfSeats();

        Event event;
        if (diff > 0) {
            event = takeSeatsAtomically(reservation.getEventId(), diff);
        } else if (diff < 0) {
            releaseSeatsAtomically(reservation.getEventId(), -diff);
            event = eventRepository.findById(reservation.getEventId()).orElse(null);
        } else {
            event = eventRepository.findById(reservation.getEventId()).orElse(null);
        }

        double unitPrice = event != null
                ? event.getTicketPrice()
                : reservation.getTotalPrice() / reservation.getNumberOfSeats();

        reservation.setNumberOfSeats(req.getNumberOfSeats());
        reservation.setTotalPrice(req.getNumberOfSeats() * unitPrice);
        Reservation saved = reservationRepository.save(reservation);
        return toResponse(saved, event);
    }

    public ReservationResponse cancelReservation(String id, String currentUsername, boolean isAdmin) {
        Reservation reservation = reservationRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Reservation not found"));

        if (!isAdmin && !reservation.getCustomerUsername().equals(currentUsername)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You can only cancel your own reservations");
        }
        if ("CANCELLED".equals(reservation.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "Reservation is already cancelled");
        }

        reservation.setStatus("CANCELLED");
        Reservation saved = reservationRepository.save(reservation);
        releaseSeatsAtomically(reservation.getEventId(), reservation.getNumberOfSeats());

        Event event = eventRepository.findById(saved.getEventId()).orElse(null);
        return toResponse(saved, event);
    }

    public AdminStatsResponse getAdminStats() {
        long totalUsers = userRepository.count();
        long totalEvents = eventRepository.count();
        List<Reservation> confirmed = reservationRepository.findByStatus("CONFIRMED");
        long ticketsSold = confirmed.stream().mapToLong(Reservation::getNumberOfSeats).sum();
        double revenue = confirmed.stream().mapToDouble(Reservation::getTotalPrice).sum();
        return new AdminStatsResponse(totalUsers, totalEvents, ticketsSold, revenue);
    }

    private Event takeSeatsAtomically(String eventId, int seatsToTake) {
        Query query = Query.query(Criteria.where("_id").is(eventId).and("availableSeats").gte(seatsToTake));
        Update update = new Update().inc("availableSeats", -seatsToTake);
        Event updated = mongoTemplate.findAndModify(
                query,
                update,
                FindAndModifyOptions.options().returnNew(true),
                Event.class
        );
        if (updated == null) {
            if (!eventRepository.existsById(eventId)) {
                throw new ApiException(HttpStatus.NOT_FOUND, "Event not found");
            }
            throw new ApiException(HttpStatus.CONFLICT, "Not enough available seats for this event");
        }
        return updated;
    }

    private void releaseSeatsAtomically(String eventId, int seatsToRelease) {
        Query query = Query.query(Criteria.where("_id").is(eventId));
        Update update = new Update().inc("availableSeats", seatsToRelease);
        mongoTemplate.findAndModify(query, update, Event.class);
    }

    private void validateSeatCount(int seats) {
        if (seats < 1 || seats > 10) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "You must book between 1 and 10 seats per reservation");
        }
    }

    private List<ReservationResponse> toResponseList(List<Reservation> reservations) {
        Map<String, Event> eventsById = eventRepository.findAllById(
                reservations.stream().map(Reservation::getEventId).distinct().toList()
        ).stream().collect(Collectors.toMap(Event::getId, Function.identity()));

        return reservations.stream()
                .map(r -> toResponse(r, eventsById.get(r.getEventId())))
                .toList();
    }

    private ReservationResponse toResponse(Reservation r, Event event) {
        return new ReservationResponse(
                r.getId(),
                r.getCustomerUsername(),
                r.getEventId(),
                event != null ? event.getEventName() : "Deleted Event",
                event != null ? event.getVenue() : "",
                event != null ? event.getDateTime() : null,
                r.getNumberOfSeats(),
                r.getTotalPrice(),
                r.getStatus()
        );
    }
}
