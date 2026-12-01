package com.example.TicketHub.repository;

import com.example.TicketHub.model.Reservation;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface ReservationRepository extends MongoRepository<Reservation, String> {
    List<Reservation> findByCustomerUsername(String customerUsername);
    List<Reservation> findByEventIdIn(List<String> eventIds);
    List<Reservation> findByStatus(String status);
    boolean existsByEventIdAndStatus(String eventId, String status);
    boolean existsByCustomerUsernameAndStatus(String customerUsername, String status);
}
