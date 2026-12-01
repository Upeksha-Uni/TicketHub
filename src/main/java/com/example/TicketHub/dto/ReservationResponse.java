package com.example.TicketHub.dto;

import java.time.LocalDateTime;

public class ReservationResponse {
    private String id;
    private String customerUsername;
    private String eventId;
    private String eventName;
    private String venue;
    private LocalDateTime dateTime;
    private int numberOfSeats;
    private double totalPrice;
    private String status;

    public ReservationResponse(String id, String customerUsername, String eventId, String eventName,
                               String venue, LocalDateTime dateTime, int numberOfSeats,
                               double totalPrice, String status) {
        this.id = id;
        this.customerUsername = customerUsername;
        this.eventId = eventId;
        this.eventName = eventName;
        this.venue = venue;
        this.dateTime = dateTime;
        this.numberOfSeats = numberOfSeats;
        this.totalPrice = totalPrice;
        this.status = status;
    }

    public String getId() {
        return id;
    }

    public String getCustomerUsername() {
        return customerUsername;
    }

    public String getEventId() {
        return eventId;
    }

    public String getEventName() {
        return eventName;
    }

    public String getVenue() {
        return venue;
    }

    public LocalDateTime getDateTime() {
        return dateTime;
    }

    public int getNumberOfSeats() {
        return numberOfSeats;
    }

    public double getTotalPrice() {
        return totalPrice;
    }

    public String getStatus() {
        return status;
    }
}
